begin;

-- Per-user inbox deletion. The shared conversation and messages stay intact for
-- the other participant and for legitimate safety/moderation retention.
create table if not exists public.conversation_user_states (
  conversation_id uuid not null references public.conversations(id) on delete cascade,
  user_id uuid not null references public.profiles(id) on delete cascade,
  hidden_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  primary key(conversation_id, user_id)
);

create index if not exists idx_conversation_user_states_user_hidden
  on public.conversation_user_states(user_id, hidden_at desc)
  where hidden_at is not null;

alter table public.conversation_user_states enable row level security;
revoke all on public.conversation_user_states from anon;
grant select, insert, update, delete on public.conversation_user_states to authenticated;
grant all on public.conversation_user_states to service_role;

drop policy if exists conversation_user_states_own_select on public.conversation_user_states;
create policy conversation_user_states_own_select
on public.conversation_user_states
for select to authenticated
using (
  user_id = auth.uid()
  and exists (
    select 1 from public.conversations c
    where c.id = conversation_id
      and (c.user_a = auth.uid() or c.user_b = auth.uid())
  )
);

drop policy if exists conversation_user_states_own_insert on public.conversation_user_states;
create policy conversation_user_states_own_insert
on public.conversation_user_states
for insert to authenticated
with check (
  user_id = auth.uid()
  and exists (
    select 1 from public.conversations c
    where c.id = conversation_id
      and (c.user_a = auth.uid() or c.user_b = auth.uid())
  )
);

drop policy if exists conversation_user_states_own_update on public.conversation_user_states;
create policy conversation_user_states_own_update
on public.conversation_user_states
for update to authenticated
using (user_id = auth.uid())
with check (
  user_id = auth.uid()
  and exists (
    select 1 from public.conversations c
    where c.id = conversation_id
      and (c.user_a = auth.uid() or c.user_b = auth.uid())
  )
);

drop policy if exists conversation_user_states_own_delete on public.conversation_user_states;
create policy conversation_user_states_own_delete
on public.conversation_user_states
for delete to authenticated
using (user_id = auth.uid());

create or replace function public.set_conversation_hidden(
  _conversation_id uuid,
  _hidden boolean default true
)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare
  me uuid := auth.uid();
  c public.conversations%rowtype;
begin
  if me is null or _conversation_id is null then return false; end if;

  select * into c
  from public.conversations
  where id = _conversation_id;

  if not found or (c.user_a <> me and c.user_b <> me) then
    raise exception 'Conversation unavailable' using errcode='42501';
  end if;

  if coalesce(_hidden, true) then
    insert into public.conversation_user_states(
      conversation_id, user_id, hidden_at, updated_at
    ) values (
      _conversation_id, me, now(), now()
    )
    on conflict(conversation_id, user_id) do update
      set hidden_at = excluded.hidden_at,
          updated_at = now();

    -- Inbox deletion also clears personal notification noise, without deleting
    -- the shared conversation or any message evidence.
    update public.notifications
       set read_at = coalesce(read_at, now())
     where user_id = me
       and link in (
         '/mensagens/' || _conversation_id::text,
         '/mensagem/' || _conversation_id::text,
         '/conversation/' || _conversation_id::text
       );
  else
    delete from public.conversation_user_states
     where conversation_id = _conversation_id
       and user_id = me;
  end if;

  return true;
end;
$$;

revoke all on function public.set_conversation_hidden(uuid,boolean) from public, anon;
grant execute on function public.set_conversation_hidden(uuid,boolean)
  to authenticated, service_role;

notify pgrst, 'reload schema';

commit;
