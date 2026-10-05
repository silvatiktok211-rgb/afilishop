begin;

-- Private creator audience analytics. A profile visit is deduplicated per
-- authenticated viewer/profile/source/day so refresh/recomposition cannot inflate it.
create table if not exists public.profile_view_events (
  profile_user_id uuid not null references public.profiles(id) on delete cascade,
  viewer_user_id uuid not null,
  visit_day date not null default current_date,
  source text not null default 'profile' check (char_length(source) between 1 and 40),
  created_at timestamptz not null default now(),
  primary key(profile_user_id, viewer_user_id, visit_day, source)
);

create index if not exists idx_profile_view_events_creator_created
  on public.profile_view_events(profile_user_id, created_at desc);

alter table public.profile_view_events enable row level security;
revoke all on public.profile_view_events from public, anon, authenticated;
grant all on public.profile_view_events to service_role;

create or replace function public.record_profile_visit(
  _profile_user_id uuid,
  _source text default 'profile'
)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare
  me uuid := auth.uid();
  safe_source text := left(lower(btrim(coalesce(_source,'profile'))),40);
begin
  if me is null or _profile_user_id is null or me=_profile_user_id then return false; end if;
  if safe_source='' then safe_source := 'profile'; end if;
  if not exists(select 1 from public.profiles where id=_profile_user_id) then return false; end if;

  insert into public.profile_view_events(
    profile_user_id,viewer_user_id,visit_day,source,created_at
  ) values(_profile_user_id,me,current_date,safe_source,now())
  on conflict(profile_user_id,viewer_user_id,visit_day,source)
  do update set created_at=greatest(public.profile_view_events.created_at,excluded.created_at);
  return true;
end;
$$;
revoke all on function public.record_profile_visit(uuid,text) from public, anon;
grant execute on function public.record_profile_visit(uuid,text) to authenticated, service_role;

create or replace function public.get_creator_audience_analytics(
  _since timestamptz default (now() - interval '30 days')
)
returns table(
  profile_visits bigint,
  unique_profile_visitors bigint,
  followers_gained bigint
)
language plpgsql
stable
security definer
set search_path = public
as $$
declare
  me uuid := auth.uid();
  safe_since timestamptz;
begin
  if me is null then
    raise exception 'Authentication required' using errcode='42501';
  end if;
  if not public.social_features_allowed(me) then
    raise exception 'age_verification_required' using errcode='42501';
  end if;

  safe_since := greatest(
    coalesce(_since, now() - interval '30 days'),
    now() - interval '366 days'
  );

  return query
  select
    (select count(*)::bigint
       from public.profile_view_events p
      where p.profile_user_id=me and p.created_at>=safe_since),
    (select count(distinct p.viewer_user_id)::bigint
       from public.profile_view_events p
      where p.profile_user_id=me and p.created_at>=safe_since),
    (select count(*)::bigint
       from public.user_follows f
      where f.following_id=me and f.created_at>=safe_since);
end;
$$;
revoke all on function public.get_creator_audience_analytics(timestamptz) from public, anon;
grant execute on function public.get_creator_audience_analytics(timestamptz)
  to authenticated, service_role;

notify pgrst,'reload schema';
commit;
