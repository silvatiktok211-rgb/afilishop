begin;

-- Hot recommendation actions (watch/like/save/share/comment) must not rebuild a
-- video's observable metadata on every event. The insert/update trigger keeps
-- these rows current; this fallback only repairs an old/missing entity snapshot.
create or replace function public.apply_video_interest_signal(
  _user_id uuid,
  _video_id uuid,
  _strength double precision
)
returns void
language plpgsql
security definer
set search_path = public
as $$
declare
  entity record;
  owner_id uuid;
begin
  if _user_id is null or _video_id is null or _strength = 0 then return; end if;

  select user_id into owner_id
    from public.social_videos
   where id = _video_id;

  if not found then return; end if;
  if owner_id = _user_id then return; end if;

  if not exists (
    select 1
      from public.video_content_entities
     where video_id = _video_id
     limit 1
  ) then
    perform public.refresh_video_content_entities(_video_id);
  end if;

  for entity in
    select entity_type, entity_key
      from public.video_content_entities
     where video_id = _video_id
  loop
    perform public.apply_entity_interest_signal(
      _user_id,
      entity.entity_type,
      entity.entity_key,
      _strength
    );
  end loop;
end;
$$;

revoke all on function public.apply_video_interest_signal(uuid,uuid,double precision)
  from public, anon, authenticated;

-- Personalized ranking aggregates quality only from a recent window. This range
-- index avoids walking old engagement history on every candidate request.
create index if not exists idx_video_engagement_sessions_recent_quality
  on public.video_engagement_sessions(created_at desc, video_id);

-- Explicit feedback and blocks are hard filters in the personalized candidate
-- query; keep those lookups cheap as the social graph grows.
create index if not exists idx_user_video_feedback_owner_video
  on public.user_video_feedback(user_id, video_id, not_interested);

create index if not exists idx_blocked_users_blocker_blocked
  on public.blocked_users(blocker_id, blocked_id);

notify pgrst,'reload schema';
commit;
