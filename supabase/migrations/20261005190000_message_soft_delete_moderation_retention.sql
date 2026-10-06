begin;

-- Deleted chat messages disappear from participant-facing clients, while a
-- service-role-only archive keeps the original payload for safety/moderation.
-- The public row is scrubbed before Realtime distributes the UPDATE.
-- Deleting one's own existing data remains available even if the account later
-- becomes age-restricted. This exception permits only the exact soft-delete
-- transition; it does not permit sending, editing or other social writes.
create or replace function public.enforce_verified_adult_write()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare actor uuid := auth.uid();
begin
  if auth.role() = 'service_role' then
    if tg_op='DELETE' then return old; else return new; end if;
  end if;

  if actor is not null and public.has_role(actor,'admin'::public.app_role) then
    if tg_op='DELETE' then return old; else return new; end if;
  end if;

  if tg_table_name='messages'
     and tg_op='UPDATE'
     and actor is not null
     and old.sender_id=actor
     and old.deleted_at is null
     and new.deleted_at is not null
     and (to_jsonb(new) - array[
       'content','attachment_type','attachment_url','deleted_at','edited_at'
     ]) is not distinct from
     (to_jsonb(old) - array[
       'content','attachment_type','attachment_url','deleted_at','edited_at'
     ]) then
    return new;
  end if;

  if tg_table_name='social_videos' and tg_op='UPDATE' and
     (to_jsonb(new) - array[
       'likes_count','comments_count','saves_count','shares_count','views_count',
       'updated_at','last_updated'
     ]) is not distinct from
     (to_jsonb(old) - array[
       'likes_count','comments_count','saves_count','shares_count','views_count',
       'updated_at','last_updated'
     ]) then
    return new;
  end if;

  if actor is null or not public.social_features_allowed(actor) then
    raise exception 'age_verification_required' using errcode='42501';
  end if;

  if tg_op='DELETE' then return old; else return new; end if;
end;
$$;

revoke all on function public.enforce_verified_adult_write()
  from public, anon, authenticated;

create table if not exists public.message_moderation_archive (
  message_id uuid primary key,
  conversation_id uuid not null,
  sender_id uuid not null,
  content text,
  attachment_type text,
  attachment_url text,
  was_flagged boolean not null default false,
  flag_reason text,
  flag_severity text,
  original_created_at timestamptz,
  archived_at timestamptz not null default now(),
  archive_reason text not null default 'user_delete'
);

alter table public.message_moderation_archive enable row level security;
revoke all on public.message_moderation_archive from public, anon, authenticated;
grant all on public.message_moderation_archive to service_role;

create or replace function public.delete_own_message(_message_id uuid)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare
  me uuid := auth.uid();
  target public.messages%rowtype;
  conv public.conversations%rowtype;
  latest public.messages%rowtype;
  next_preview text;
  next_unread_a integer := 0;
  next_unread_b integer := 0;
begin
  if me is null or _message_id is null then
    return false;
  end if;

  select * into target
    from public.messages
   where id = _message_id
   for update;

  if not found or target.sender_id <> me or target.deleted_at is not null then
    return false;
  end if;

  select * into conv
    from public.conversations
   where id = target.conversation_id
   for update;

  if not found or (conv.user_a <> me and conv.user_b <> me) then
    return false;
  end if;

  insert into public.message_moderation_archive(
    message_id,
    conversation_id,
    sender_id,
    content,
    attachment_type,
    attachment_url,
    was_flagged,
    flag_reason,
    flag_severity,
    original_created_at,
    archived_at,
    archive_reason
  )
  values(
    target.id,
    target.conversation_id,
    target.sender_id,
    target.content,
    target.attachment_type,
    target.attachment_url,
    coalesce(target.is_flagged,false),
    target.flag_reason,
    target.flag_severity,
    target.created_at,
    now(),
    'user_delete'
  )
  on conflict(message_id) do nothing;

  update public.messages
     set content = 'Mensagem excluída',
         attachment_type = null,
         attachment_url = null,
         deleted_at = now(),
         edited_at = coalesce(edited_at, now())
   where id = target.id;

  select * into latest
    from public.messages
   where conversation_id = target.conversation_id
     and deleted_at is null
   order by created_at desc, id desc
   limit 1;

  if found then
    next_preview := case
      when latest.attachment_url is not null and latest.attachment_type = 'image' then '📷 Imagem'
      when latest.attachment_url is not null and latest.attachment_type = 'audio' then '🎤 Áudio'
      when latest.attachment_url is not null then '📎 Anexo'
      else left(coalesce(latest.content,''),120)
    end;
  else
    next_preview := null;
  end if;

  select count(*)::integer into next_unread_a
    from public.messages
   where conversation_id = target.conversation_id
     and deleted_at is null
     and sender_id <> conv.user_a
     and read_at is null;

  select count(*)::integer into next_unread_b
    from public.messages
   where conversation_id = target.conversation_id
     and deleted_at is null
     and sender_id <> conv.user_b
     and read_at is null;

  update public.conversations
     set last_message_at = latest.created_at,
         last_message_preview = next_preview,
         last_message_sender = latest.sender_id,
         unread_a = next_unread_a,
         unread_b = next_unread_b,
         updated_at = now()
   where id = target.conversation_id;

  return true;
end;
$$;

revoke all on function public.delete_own_message(uuid) from public, anon;
grant execute on function public.delete_own_message(uuid) to authenticated, service_role;

comment on table public.message_moderation_archive is
  'Restricted retention of original chat payloads after user deletion; not readable by normal authenticated clients.';

notify pgrst,'reload schema';
commit;
