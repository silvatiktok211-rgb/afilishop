-- Apply only this additive script to the existing AfiliShop/Lovable database.
-- Existing analytics, videos, profiles and messaging RPCs are not changed.
begin;
create schema if not exists afilishop_profile_social;
revoke all on schema afilishop_profile_social from public, anon;
grant usage on schema afilishop_profile_social to authenticated, service_role;

create table if not exists afilishop_profile_social.preferences (
  user_id uuid primary key references public.profiles(id) on delete cascade,
  enabled boolean not null default false,
  enabled_since timestamptz not null default clock_timestamp()
);
create table if not exists afilishop_profile_social.visits (
  profile_user_id uuid not null references public.profiles(id) on delete cascade,
  viewer_user_id uuid not null references public.profiles(id) on delete cascade,
  last_visited_at timestamptz not null default clock_timestamp(),
  primary key (profile_user_id, viewer_user_id),
  check (profile_user_id <> viewer_user_id)
);
create index if not exists profile_social_visits_recent
  on afilishop_profile_social.visits(profile_user_id, last_visited_at desc, viewer_user_id);
create table if not exists afilishop_profile_social.likes (
  profile_user_id uuid not null references public.profiles(id) on delete cascade,
  user_id uuid not null references public.profiles(id) on delete cascade,
  created_at timestamptz not null default clock_timestamp(),
  primary key (profile_user_id, user_id),
  check (profile_user_id <> user_id)
);
alter table afilishop_profile_social.preferences enable row level security;
alter table afilishop_profile_social.visits enable row level security;
alter table afilishop_profile_social.likes enable row level security;
revoke all on all tables in schema afilishop_profile_social from public, anon, authenticated;
grant all on all tables in schema afilishop_profile_social to service_role;

-- Definer functions are kept outside the exposed schema. Public wrappers below
-- are invokers; private functions derive the actor exclusively from auth.uid().
create or replace function afilishop_profile_social.state(_profile_user_id uuid)
returns jsonb language plpgsql stable security definer set search_path = '' as $$
declare me uuid := auth.uid(); blocked boolean; n bigint;
begin
  if me is null then raise exception 'Authentication required' using errcode='42501'; end if;
  if not exists(select 1 from public.profiles where id=_profile_user_id) then
    raise exception 'Profile not found' using errcode='22023';
  end if;
  blocked := me <> _profile_user_id and public.is_blocked_between(me,_profile_user_id);
  select count(*) into n from afilishop_profile_social.likes l
    where l.profile_user_id=_profile_user_id
      and not public.is_blocked_between(l.user_id,_profile_user_id);
  return jsonb_build_object(
    'likes_count', case when blocked then 0 else n end,
    'liked_by_me', not blocked and exists(select 1 from afilishop_profile_social.likes
      where profile_user_id=_profile_user_id and user_id=me),
    'history_enabled', coalesce((select enabled from afilishop_profile_social.preferences where user_id=me),false),
    'can_like', not blocked and me<>_profile_user_id
      and public.social_features_allowed(me) and public.social_features_allowed(_profile_user_id));
end $$;

create or replace function afilishop_profile_social.set_history(_enabled boolean)
returns jsonb language plpgsql security definer set search_path = '' as $$
declare me uuid := auth.uid();
begin
  if me is null then raise exception 'Authentication required' using errcode='42501'; end if;
  if _enabled is null then raise exception 'Missing preference' using errcode='22023'; end if;
  insert into afilishop_profile_social.preferences(user_id,enabled) values(me,_enabled)
  on conflict(user_id) do update set enabled=excluded.enabled,
    enabled_since=case when not afilishop_profile_social.preferences.enabled and excluded.enabled
      then clock_timestamp() else afilishop_profile_social.preferences.enabled_since end;
  if not _enabled then
    -- Disabling deletes identifying history in both directions. Re-enabling
    -- never reveals visits made while either person had the option disabled.
    delete from afilishop_profile_social.visits where profile_user_id=me or viewer_user_id=me;
  end if;
  return afilishop_profile_social.state(me);
end $$;

create or replace function afilishop_profile_social.record_visit(_profile_user_id uuid)
returns boolean language plpgsql security definer set search_path = '' as $$
declare me uuid := auth.uid();
begin
  if me is null then raise exception 'Authentication required' using errcode='42501'; end if;
  if _profile_user_id is null or me=_profile_user_id then return false; end if;
  if not exists(select 1 from public.profiles where id=_profile_user_id)
    or public.is_blocked_between(me,_profile_user_id) then return false; end if;
  -- Lock both settings in a fixed order, serializing against disabling history.
  perform user_id from afilishop_profile_social.preferences
    where user_id in(me,_profile_user_id) order by user_id for share;
  if (select count(*) from afilishop_profile_social.preferences
      where user_id in(me,_profile_user_id) and enabled) <> 2 then return false; end if;
  insert into afilishop_profile_social.visits(profile_user_id,viewer_user_id,last_visited_at)
    values(_profile_user_id,me,clock_timestamp())
  on conflict(profile_user_id,viewer_user_id) do update
    set last_visited_at=excluded.last_visited_at;
  return true;
end $$;

create or replace function afilishop_profile_social.visitors(
  _before timestamptz default null, _before_user_id uuid default null, _limit integer default 30)
returns table(user_id uuid, display_name text, avatar_url text, last_visited_at timestamptz)
language plpgsql stable security definer set search_path = '' as $$
declare me uuid := auth.uid();
begin
  if me is null then raise exception 'Authentication required' using errcode='42501'; end if;
  if not coalesce((select pref.enabled from afilishop_profile_social.preferences pref where pref.user_id=me),false)
    then return; end if;
  return query select p.id,p.display_name::text,p.avatar_url::text,v.last_visited_at
    from afilishop_profile_social.visits v
    join public.profiles p on p.id=v.viewer_user_id
    join afilishop_profile_social.preferences a on a.user_id=me and a.enabled
    join afilishop_profile_social.preferences b on b.user_id=v.viewer_user_id and b.enabled
    where v.profile_user_id=me and v.last_visited_at>=now()-interval '30 days'
      and v.last_visited_at>=a.enabled_since and v.last_visited_at>=b.enabled_since
      and not public.is_blocked_between(me,v.viewer_user_id)
      and (_before is null or v.last_visited_at<_before
        or (v.last_visited_at=_before and _before_user_id is not null and v.viewer_user_id>_before_user_id))
    order by v.last_visited_at desc,v.viewer_user_id
    limit greatest(1,least(coalesce(_limit,30),50));
end $$;

create or replace function afilishop_profile_social.set_like(_profile_user_id uuid,_liked boolean)
returns jsonb language plpgsql security definer set search_path = '' as $$
declare me uuid := auth.uid();
begin
  if me is null then raise exception 'Authentication required' using errcode='42501'; end if;
  if _profile_user_id is null or me=_profile_user_id or _liked is null then
    raise exception 'Invalid profile like' using errcode='22023'; end if;
  -- Serialize explicit set/unset requests and their returned aggregate.
  perform id from public.profiles where id=_profile_user_id for update;
  if not found then raise exception 'Profile not found' using errcode='22023'; end if;
  if _liked then
    if public.is_blocked_between(me,_profile_user_id) then
      raise exception 'Interaction unavailable' using errcode='42501'; end if;
    if not public.social_features_allowed(me) or not public.social_features_allowed(_profile_user_id) then
      raise exception 'age_verification_required' using errcode='42501'; end if;
    insert into afilishop_profile_social.likes(profile_user_id,user_id) values(_profile_user_id,me)
      on conflict(profile_user_id,user_id) do nothing;
  else
    -- The actor can always remove their own like, even after a block or permission change.
    delete from afilishop_profile_social.likes where profile_user_id=_profile_user_id and user_id=me;
  end if;
  return afilishop_profile_social.state(_profile_user_id);
end $$;

create or replace function public.native_profile_social_get(_profile_user_id uuid)
returns jsonb language sql stable security invoker set search_path='' as $$
  select afilishop_profile_social.state(_profile_user_id) $$;
create or replace function public.native_profile_history_set(_enabled boolean)
returns jsonb language sql security invoker set search_path='' as $$
  select afilishop_profile_social.set_history(_enabled) $$;
create or replace function public.native_profile_visit_record(_profile_user_id uuid)
returns boolean language sql security invoker set search_path='' as $$
  select afilishop_profile_social.record_visit(_profile_user_id) $$;
create or replace function public.native_profile_visitors_get(
  _before timestamptz default null,_before_user_id uuid default null,_limit integer default 30)
returns table(user_id uuid,display_name text,avatar_url text,last_visited_at timestamptz)
language sql stable security invoker set search_path='' as $$
  select * from afilishop_profile_social.visitors(_before,_before_user_id,_limit) $$;
create or replace function public.native_profile_like_set(_profile_user_id uuid,_liked boolean)
returns jsonb language sql security invoker set search_path='' as $$
  select afilishop_profile_social.set_like(_profile_user_id,_liked) $$;

revoke all on all functions in schema afilishop_profile_social from public,anon;
grant execute on all functions in schema afilishop_profile_social to authenticated,service_role;
revoke all on function public.native_profile_social_get(uuid), public.native_profile_history_set(boolean),
  public.native_profile_visit_record(uuid), public.native_profile_visitors_get(timestamptz,uuid,integer),
  public.native_profile_like_set(uuid,boolean) from public,anon;
grant execute on function public.native_profile_social_get(uuid), public.native_profile_history_set(boolean),
  public.native_profile_visit_record(uuid), public.native_profile_visitors_get(timestamptz,uuid,integer),
  public.native_profile_like_set(uuid,boolean) to authenticated,service_role;
notify pgrst,'reload schema';
commit;
