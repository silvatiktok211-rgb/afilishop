begin;

-- Private creator retention analytics derived only from real playback sessions.
-- This is additive and does not change public counters or recommendation ranking.
create or replace function public.get_creator_video_quality_analytics()
returns table(
  video_id uuid,
  sessions bigint,
  watch_time_ms bigint,
  average_watch_time_ms double precision,
  average_completion_rate double precision,
  completions bigint,
  replay_sessions bigint,
  replay_count bigint,
  quick_skips bigint
)
language sql
stable
security definer
set search_path = public
as $$
  select
    v.id as video_id,
    count(s.id)::bigint as sessions,
    coalesce(sum(s.watch_time_ms),0)::bigint as watch_time_ms,
    coalesce(avg(s.watch_time_ms)::double precision,0) as average_watch_time_ms,
    coalesce(avg(s.completion_rate)::double precision,0) as average_completion_rate,
    count(*) filter (where s.completed)::bigint as completions,
    count(*) filter (where s.replay_count > 0)::bigint as replay_sessions,
    coalesce(sum(s.replay_count),0)::bigint as replay_count,
    count(*) filter (where s.quick_skip)::bigint as quick_skips
  from public.social_videos v
  left join public.video_engagement_sessions s on s.video_id = v.id
  where v.user_id = auth.uid()
    and public.social_features_allowed(auth.uid())
  group by v.id
  order by v.created_at desc;
$$;

revoke all on function public.get_creator_video_quality_analytics() from public, anon;
grant execute on function public.get_creator_video_quality_analytics() to authenticated, service_role;

comment on function public.get_creator_video_quality_analytics() is
  'Private per-video creator retention analytics: real watch time, completion, replay and quick-skip sessions.';

notify pgrst,'reload schema';
commit;
