begin;

create or replace function public.enforce_conversation_status_transition()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  actor uuid := auth.uid();
begin
  if new.status is not distinct from old.status then
    return new;
  end if;

  if auth.role() = 'service_role' then
    return new;
  end if;

  if actor is not null and public.has_role(actor,'admin'::public.app_role) then
    return new;
  end if;

  if old.status = 'pending'
     and new.status = 'accepted'
     and actor is not null
     and (old.user_a = actor or old.user_b = actor)
     and old.requested_by <> actor then
    return new;
  end if;

  raise exception 'Conversation acceptance unavailable' using errcode='42501';
end;
$$;

revoke all on function public.enforce_conversation_status_transition()
  from public, anon, authenticated;

drop trigger if exists trg_conversation_status_transition on public.conversations;
create trigger trg_conversation_status_transition
before update of status on public.conversations
for each row execute function public.enforce_conversation_status_transition();

create or replace function public.accept_conversation(conv_id uuid)
returns void
language plpgsql
security definer
set search_path = public
as $$
declare
  me uuid := auth.uid();
  c public.conversations%rowtype;
begin
  if me is null then
    raise exception 'Not authenticated' using errcode='42501';
  end if;
  if not public.social_features_allowed(me) then
    raise exception 'Age verification required' using errcode='42501';
  end if;

  select * into c
    from public.conversations
   where id = conv_id
   for update;

  if not found
     or (c.user_a <> me and c.user_b <> me)
     or c.requested_by = me then
    raise exception 'Conversation acceptance unavailable' using errcode='42501';
  end if;

  if c.status = 'accepted' then
    return;
  end if;
  if c.status <> 'pending' then
    raise exception 'Conversation acceptance unavailable' using errcode='42501';
  end if;

  update public.conversations
     set status = 'accepted',
         updated_at = now()
   where id = conv_id;

  return;
end;
$$;

revoke all on function public.accept_conversation(uuid) from public, anon;
grant execute on function public.accept_conversation(uuid)
  to authenticated, service_role;

notify pgrst, 'reload schema';

commit;
