begin;

-- A non-mutual conversation is a request. The requester may send exactly one
-- initial message so the recipient has context, then must wait for acceptance.
-- Once accepted, both participants can send normally.

drop policy if exists "Participants send messages on accepted convs" on public.messages;
drop policy if exists participants_send_messages_with_request_intro on public.messages;

create policy participants_send_messages_with_request_intro
on public.messages
for insert to authenticated
with check (
  sender_id = auth.uid()
  and exists (
    select 1
    from public.conversations c
    where c.id = messages.conversation_id
      and (c.user_a = auth.uid() or c.user_b = auth.uid())
      and (
        c.status = 'accepted'
        or (
          c.status = 'pending'
          and c.requested_by = auth.uid()
          and not exists (
            select 1
            from public.messages prior
            where prior.conversation_id = c.id
              and prior.sender_id = auth.uid()
              and prior.deleted_at is null
          )
        )
      )
  )
);

create or replace function public.before_message_insert()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  c public.conversations;
begin
  if auth.uid() is null or new.sender_id <> auth.uid() then
    raise exception 'Message sender unavailable' using errcode='42501';
  end if;

  -- Serialize request-intro inserts for one conversation. This prevents two
  -- rapid taps/retries from both observing "zero previous messages".
  select * into c
    from public.conversations
   where id = new.conversation_id
   for update;

  if not found or (c.user_a <> auth.uid() and c.user_b <> auth.uid()) then
    raise exception 'Conversation unavailable' using errcode='42501';
  end if;

  if public.is_blocked_between(c.user_a, c.user_b) then
    raise exception 'Conversation unavailable' using errcode='42501';
  end if;

  if c.status = 'accepted' then
    return new;
  end if;

  if c.status = 'pending'
     and c.requested_by = auth.uid()
     and not exists (
       select 1
         from public.messages m
        where m.conversation_id = c.id
          and m.sender_id = auth.uid()
          and m.deleted_at is null
     ) then
    return new;
  end if;

  raise exception 'Conversation request awaiting acceptance' using errcode='42501';
end;
$$;

revoke all on function public.before_message_insert() from public, anon, authenticated;

drop trigger if exists trg_before_message_insert on public.messages;
create trigger trg_before_message_insert
before insert on public.messages
for each row execute function public.before_message_insert();

notify pgrst, 'reload schema';

commit;
