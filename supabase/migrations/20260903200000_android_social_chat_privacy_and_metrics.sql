begin;

-- ---------------------------------------------------------------------
-- Privacidade e envio confiável do chat nativo
-- ---------------------------------------------------------------------

create or replace function public.chat_privacy_for(_user_id uuid)
returns text
language sql
stable
security definer
set search_path = public
as $$
  select case lower(coalesce(
    (select (p.social_links::jsonb)->>'chat_privacy'
       from public.profiles p
      where p.id = _user_id),
    'everyone'
  ))
    when 'mutuals' then 'mutuals'
    when 'nobody' then 'nobody'
    else 'everyone'
  end;
$$;

create or replace function public.can_message_user(_sender_id uuid, _recipient_id uuid)
returns boolean
language plpgsql
stable
security definer
set search_path = public
as $$
declare
  privacy_mode text;
begin
  if _sender_id is null or _recipient_id is null or _sender_id = _recipient_id then
    return false;
  end if;

  privacy_mode := public.chat_privacy_for(_recipient_id);
  if privacy_mode = 'nobody' then
    return false;
  end if;
  if privacy_mode = 'mutuals' then
    return exists (
      select 1 from public.user_follows
       where follower_id = _sender_id and following_id = _recipient_id
    ) and exists (
      select 1 from public.user_follows
       where follower_id = _recipient_id and following_id = _sender_id
    );
  end if;
  return true;
end;
$$;

revoke all on function public.chat_privacy_for(uuid) from public;
revoke all on function public.can_message_user(uuid, uuid) from public;
grant execute on function public.chat_privacy_for(uuid) to authenticated, service_role;
grant execute on function public.can_message_user(uuid, uuid) to authenticated, service_role;

create or replace function public.start_conversation(target_user_id uuid)
returns uuid
language plpgsql
security definer
set search_path = public
as $$
declare
  me uuid := auth.uid();
  a uuid;
  b uuid;
  conv_id uuid;
  mutual boolean;
begin
  if me is null then raise exception 'Usuário não autenticado'; end if;
  if target_user_id is null or target_user_id = me then
    raise exception 'Não é possível enviar mensagem para esta conta';
  end if;
  if public.is_blocked_between(me, target_user_id) then
    raise exception 'Conversa indisponível: usuário bloqueado';
  end if;
  if not public.can_message_user(me, target_user_id) then
    raise exception 'A privacidade desta conta não permite receber mensagens';
  end if;

  if me < target_user_id then a := me; b := target_user_id;
  else a := target_user_id; b := me; end if;

  select id into conv_id
    from public.conversations
   where user_a = a and user_b = b;
  if conv_id is not null then return conv_id; end if;

  mutual := exists (
    select 1 from public.user_follows
     where follower_id = me and following_id = target_user_id
  ) and exists (
    select 1 from public.user_follows
     where follower_id = target_user_id and following_id = me
  );

  insert into public.conversations (user_a, user_b, status, requested_by)
  values (a, b, case when mutual then 'accepted' else 'pending' end, me)
  returning id into conv_id;
  return conv_id;
end;
$$;

revoke all on function public.start_conversation(uuid) from public;
grant execute on function public.start_conversation(uuid) to authenticated, service_role;

create or replace function public.before_message_insert()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  c public.conversations;
  me uuid := auth.uid();
  recipient uuid;
begin
  select * into c from public.conversations where id = new.conversation_id;
  if c.id is null then raise exception 'Conversa inexistente'; end if;
  if me is null or new.sender_id <> me then raise exception 'Sessão inválida'; end if;
  if c.user_a <> me and c.user_b <> me then raise exception 'Conversa indisponível'; end if;
  if c.status <> 'accepted' then raise exception 'A solicitação precisa ser aceita antes do envio'; end if;
  if public.is_blocked_between(c.user_a, c.user_b) then
    raise exception 'Conversa indisponível: usuário bloqueado';
  end if;

  recipient := case when me = c.user_a then c.user_b else c.user_a end;
  if not public.can_message_user(me, recipient) then
    raise exception 'A privacidade desta conta não permite receber mensagens';
  end if;
  return new;
end;
$$;

drop trigger if exists trg_before_message_insert on public.messages;
create trigger trg_before_message_insert
before insert on public.messages
for each row execute function public.before_message_insert();

create or replace function public.send_community_message(
  _conversation_id uuid,
  _content text
)
returns uuid
language plpgsql
security definer
set search_path = public
as $$
declare
  me uuid := auth.uid();
  c public.conversations;
  message_id uuid;
  clean_content text := btrim(coalesce(_content, ''));
begin
  if me is null then raise exception 'Usuário não autenticado'; end if;
  if clean_content = '' or char_length(clean_content) > 4000 then
    raise exception 'Mensagem inválida';
  end if;

  select * into c
    from public.conversations
   where id = _conversation_id;
  if c.id is null or (c.user_a <> me and c.user_b <> me) then
    raise exception 'Conversa indisponível';
  end if;
  if c.status <> 'accepted' then
    raise exception 'A solicitação precisa ser aceita antes do envio';
  end if;

  insert into public.messages (conversation_id, sender_id, content)
  values (_conversation_id, me, clean_content)
  returning id into message_id;
  return message_id;
end;
$$;

revoke all on function public.send_community_message(uuid, text) from public;
grant execute on function public.send_community_message(uuid, text) to authenticated, service_role;

-- ---------------------------------------------------------------------
-- Contadores sociais derivados dos eventos reais
-- ---------------------------------------------------------------------

create or replace function public.sync_video_likes_count()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare target_video uuid;
begin
  target_video := case when tg_op = 'DELETE' then old.video_id else new.video_id end;
  update public.social_videos
     set likes_count = (select count(*)::integer from public.video_likes where video_id = target_video)
   where id = target_video;
  if tg_op = 'DELETE' then return old; end if;
  return new;
end;
$$;

create or replace function public.sync_video_comments_count()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare target_video uuid;
begin
  target_video := case when tg_op = 'DELETE' then old.video_id else new.video_id end;
  update public.social_videos
     set comments_count = (select count(*)::integer from public.video_comments where video_id = target_video)
   where id = target_video;
  if tg_op = 'DELETE' then return old; end if;
  return new;
end;
$$;

create or replace function public.sync_video_views_count()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare target_video uuid;
begin
  target_video := case when tg_op = 'DELETE' then old.video_id else new.video_id end;
  update public.social_videos
     set views_count = (select count(*)::integer from public.video_view_events where video_id = target_video)
   where id = target_video;
  if tg_op = 'DELETE' then return old; end if;
  return new;
end;
$$;

create or replace function public.sync_video_shares_count()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare target_video uuid;
begin
  target_video := case when tg_op = 'DELETE' then old.video_id else new.video_id end;
  update public.social_videos
     set shares_count = (select count(*)::integer from public.video_shares where video_id = target_video)
   where id = target_video;
  if tg_op = 'DELETE' then return old; end if;
  return new;
end;
$$;

drop trigger if exists trg_video_likes_count on public.video_likes;
drop trigger if exists trg_sync_video_likes_count on public.video_likes;
create trigger trg_sync_video_likes_count
after insert or delete on public.video_likes
for each row execute function public.sync_video_likes_count();

drop trigger if exists trg_video_comments_count on public.video_comments;
drop trigger if exists trg_sync_video_comments_count on public.video_comments;
create trigger trg_sync_video_comments_count
after insert or delete on public.video_comments
for each row execute function public.sync_video_comments_count();

drop trigger if exists trg_sync_video_views_count on public.video_view_events;
create trigger trg_sync_video_views_count
after insert or delete on public.video_view_events
for each row execute function public.sync_video_views_count();

drop trigger if exists trg_sync_video_shares_count on public.video_shares;
create trigger trg_sync_video_shares_count
after insert or delete on public.video_shares
for each row execute function public.sync_video_shares_count();

update public.social_videos video
set likes_count = (select count(*)::integer from public.video_likes where video_id = video.id),
    comments_count = (select count(*)::integer from public.video_comments where video_id = video.id),
    views_count = (select count(*)::integer from public.video_view_events where video_id = video.id),
    shares_count = (select count(*)::integer from public.video_shares where video_id = video.id);

-- Reafirma os gatilhos sociais já existentes para que inserts do Android e
-- da web compartilhem a mesma notificação interna + push FCM.
drop trigger if exists trg_notify_on_video_like on public.video_likes;
create trigger trg_notify_on_video_like
after insert on public.video_likes
for each row execute function public.notify_on_video_like();

drop trigger if exists trg_notify_on_video_comment on public.video_comments;
create trigger trg_notify_on_video_comment
after insert on public.video_comments
for each row execute function public.notify_on_video_comment();

drop trigger if exists trg_after_message_insert on public.messages;
create trigger trg_after_message_insert
after insert on public.messages
for each row execute function public.after_message_insert();

-- ---------------------------------------------------------------------
-- Interações de produtos também avisam o criador e autores de respostas.
-- Tipos sociais existentes são reutilizados para manter compatibilidade.
-- ---------------------------------------------------------------------

create or replace function public.notify_on_product_comment()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  owner_id uuid;
  parent_author uuid;
  actor_name text;
  preview text := left(coalesce(new.content, ''), 80);
begin
  select created_by into owner_id from public.products where id = new.product_id;
  select coalesce(nullif(btrim(display_name), ''), 'Alguém')
    into actor_name from public.profiles where id = new.user_id;
  actor_name := coalesce(actor_name, 'Alguém');

  if new.parent_id is not null then
    select user_id into parent_author from public.product_comments where id = new.parent_id;
    if parent_author is not null and parent_author <> new.user_id then
      perform public.upsert_social_notification(
        parent_author,
        'product_reply:actor:' || new.user_id::text || ':parent:' || new.parent_id::text,
        'video_reply'::public.notification_type,
        new.user_id,
        actor_name || ' respondeu ao seu comentário',
        actor_name || ' respondeu {count} vezes ao seu comentário',
        preview,
        '/produto/' || new.product_id::text
      );
    end if;
  end if;

  if owner_id is not null and owner_id <> new.user_id
     and owner_id is distinct from parent_author then
    perform public.upsert_social_notification(
      owner_id,
      'product_comment:actor:' || new.user_id::text || ':product:' || new.product_id::text,
      'video_comment'::public.notification_type,
      new.user_id,
      actor_name || ' comentou no seu produto',
      actor_name || ' comentou {count} vezes no seu produto',
      preview,
      '/produto/' || new.product_id::text
    );
  end if;
  return new;
end;
$$;

create or replace function public.notify_on_product_favorite()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare owner_id uuid; actor_name text;
begin
  select created_by into owner_id from public.products where id = new.product_id;
  if owner_id is null or owner_id = new.user_id then return new; end if;
  select coalesce(nullif(btrim(display_name), ''), 'Alguém')
    into actor_name from public.profiles where id = new.user_id;
  actor_name := coalesce(actor_name, 'Alguém');
  perform public.upsert_social_notification(
    owner_id,
    'product_favorite:actor:' || new.user_id::text || ':product:' || new.product_id::text,
    'video_like'::public.notification_type,
    new.user_id,
    actor_name || ' salvou seu produto',
    actor_name || ' salvou seu produto {count} vezes',
    'Toque para abrir o produto.',
    '/produto/' || new.product_id::text
  );
  return new;
end;
$$;

create or replace function public.notify_on_product_comment_like()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare comment_author uuid; target_product uuid; actor_name text;
begin
  select user_id, product_id into comment_author, target_product
    from public.product_comments where id = new.comment_id;
  if comment_author is null or comment_author = new.user_id then return new; end if;
  select coalesce(nullif(btrim(display_name), ''), 'Alguém')
    into actor_name from public.profiles where id = new.user_id;
  actor_name := coalesce(actor_name, 'Alguém');
  perform public.upsert_social_notification(
    comment_author,
    'product_comment_like:actor:' || new.user_id::text || ':comment:' || new.comment_id::text,
    'video_like'::public.notification_type,
    new.user_id,
    actor_name || ' curtiu seu comentário',
    actor_name || ' curtiu seu comentário {count} vezes',
    'Toque para abrir a conversa do produto.',
    '/produto/' || target_product::text
  );
  return new;
end;
$$;

drop trigger if exists trg_notify_on_product_comment on public.product_comments;
create trigger trg_notify_on_product_comment
after insert on public.product_comments
for each row execute function public.notify_on_product_comment();

drop trigger if exists trg_notify_on_product_favorite on public.favorites;
create trigger trg_notify_on_product_favorite
after insert on public.favorites
for each row execute function public.notify_on_product_favorite();

drop trigger if exists trg_notify_on_product_comment_like on public.product_comment_likes;
create trigger trg_notify_on_product_comment_like
after insert on public.product_comment_likes
for each row execute function public.notify_on_product_comment_like();

commit;
