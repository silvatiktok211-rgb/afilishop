begin;

-- Message persistence cannot depend on the optional notification side effect.
create or replace function public.after_message_insert()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  c public.conversations;
  preview text;
  recipient uuid;
  sender_name text;
begin
  select * into c
  from public.conversations
  where id = new.conversation_id;

  if c.id is null then
    return new;
  end if;

  preview := case
    when new.attachment_url is not null and new.attachment_type = 'image' then '📷 Imagem'
    when new.attachment_url is not null and new.attachment_type = 'audio' then '🎤 Áudio'
    when new.attachment_url is not null then '📎 Anexo'
    else left(coalesce(new.content, ''), 120)
  end;

  begin
    update public.conversations
    set last_message_at = new.created_at,
        last_message_preview = preview,
        last_message_sender = new.sender_id,
        unread_a = case when new.sender_id = c.user_a then unread_a else unread_a + 1 end,
        unread_b = case when new.sender_id = c.user_b then unread_b else unread_b + 1 end
    where id = new.conversation_id;
  exception when others then
    raise warning 'message % persisted but inbox metadata failed: %', new.id, sqlerrm;
  end;

  recipient := case when new.sender_id = c.user_a then c.user_b else c.user_a end;

  select coalesce(nullif(trim(display_name), ''), 'Visitante')
  into sender_name
  from public.profiles
  where id = new.sender_id;
  sender_name := coalesce(sender_name, 'Visitante');

  begin
    perform public.upsert_social_notification(
      recipient,
      'msg:conv:' || new.conversation_id::text,
      'new_message'::public.notification_type,
      new.sender_id,
      sender_name || ' enviou uma mensagem',
      sender_name || ' enviou {count} mensagens',
      preview,
      '/mensagens/' || new.conversation_id::text
    );
  exception when others then
    raise warning 'message % persisted but notification failed: %', new.id, sqlerrm;
  end;

  return new;
end;
$$;

drop trigger if exists trg_after_message_insert on public.messages;
create trigger trg_after_message_insert
after insert on public.messages
for each row execute function public.after_message_insert();

-- Anonymous Supabase users use authenticated RLS for likes, comments and saves.
-- Creating a follow relationship still requires a permanent account.
drop policy if exists "Permanent accounts create follows" on public.user_follows;
create policy "Permanent accounts create follows"
on public.user_follows
as restrictive
for insert
to authenticated
with check (
  coalesce((auth.jwt() ->> 'is_anonymous')::boolean, false) = false
);

notify pgrst, 'reload schema';

commit;
