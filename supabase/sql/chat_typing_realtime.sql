-- AfiliShop: transient chat typing signal. Run in the existing Lovable database.
-- No message contents, no history of keystrokes, no new database.
begin;
create table if not exists public.chat_typing_state (
  conversation_id uuid not null references public.conversations(id) on delete cascade,
  user_id uuid not null references auth.users(id) on delete cascade,
  typing_until timestamptz not null default now(),
  primary key (conversation_id, user_id)
);
alter table public.chat_typing_state enable row level security;
revoke all on public.chat_typing_state from public, anon, authenticated;
grant select, insert, update on public.chat_typing_state to authenticated;

-- Reuse the deployed social-access and blocking checks. Fail closed if unavailable.
create or replace function public.chat_typing_allowed(_conversation_id uuid)
returns boolean language sql stable security invoker set search_path = ''
as $$
  select coalesce(public.social_features_allowed(auth.uid()),false)
    and exists (
      select 1 from public.conversations c
      where c.id = _conversation_id
        and auth.uid() in (c.user_a,c.user_b)
        and c.status = 'accepted'
        and not coalesce((to_jsonb(c)->>'moderation_locked')::boolean,false)
        and not coalesce(public.is_blocked_between(c.user_a,c.user_b),true)
    );
$$;
revoke all on function public.chat_typing_allowed(uuid) from public, anon;
grant execute on function public.chat_typing_allowed(uuid) to authenticated;

drop policy if exists typing_read on public.chat_typing_state;
create policy typing_read on public.chat_typing_state for select to authenticated
using (public.chat_typing_allowed(conversation_id));
drop policy if exists typing_insert on public.chat_typing_state;
create policy typing_insert on public.chat_typing_state for insert to authenticated
with check (user_id = (select auth.uid()) and public.chat_typing_allowed(conversation_id)
  and typing_until <= now() + interval '6 seconds');
drop policy if exists typing_update on public.chat_typing_state;
create policy typing_update on public.chat_typing_state for update to authenticated
using (user_id = (select auth.uid()) and public.chat_typing_allowed(conversation_id))
with check (user_id = (select auth.uid()) and public.chat_typing_allowed(conversation_id)
  and typing_until <= now() + interval '6 seconds');

create or replace function public.set_chat_typing(_conversation_id uuid, _typing boolean)
returns boolean language plpgsql security invoker set search_path = ''
as $$
begin
  if auth.uid() is null or not public.chat_typing_allowed(_conversation_id) then
    return false;
  end if;
  insert into public.chat_typing_state(conversation_id,user_id,typing_until)
    values (_conversation_id,auth.uid(),now()+case when _typing then interval '5 seconds' else interval '0 seconds' end)
  on conflict (conversation_id,user_id) do update
    set typing_until = excluded.typing_until
    where not _typing or chat_typing_state.typing_until < now() + interval '4 seconds';
  return true;
end;
$$;
revoke all on function public.set_chat_typing(uuid,boolean) from public, anon;
grant execute on function public.set_chat_typing(uuid,boolean) to authenticated;
do $$
begin
  if not exists (select 1 from pg_publication_tables where pubname='supabase_realtime' and schemaname='public' and tablename='chat_typing_state') then
    alter publication supabase_realtime add table public.chat_typing_state;
  end if;
end $$;
commit;
