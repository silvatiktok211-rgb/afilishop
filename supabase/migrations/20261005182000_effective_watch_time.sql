begin;

-- Keep raw watch time for diagnostics, but cap the effective quality time so an
-- automatic loop cannot inflate retention milestones or creator analytics.
alter table public.video_engagement_sessions
  add column if not exists effective_watch_time_ms bigint not null default 0
  check (effective_watch_time_ms >= 0);

update public.video_engagement_sessions
   set effective_watch_time_ms = case
     when video_duration_ms > 0 then least(
       watch_time_ms,
       video_duration_ms * (1 + least(replay_count,2))
     )
     else watch_time_ms
   end
 where effective_watch_time_ms = 0 and watch_time_ms > 0;

create or replace function public.record_video_engagement(
  _video_id uuid,
  _impression_id uuid,
  _watch_time_ms bigint,
  _video_duration_ms bigint,
  _completed boolean default false,
  _replay_count integer default 0,
  _quick_skip boolean default false
)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare
  me uuid := auth.uid();
  ratio double precision;
  effective_watch bigint;
  row_id uuid;
  already_applied boolean;
  strength double precision;
begin
  if me is null then return false; end if;
  if _video_id is null or _impression_id is null then return false; end if;

  _watch_time_ms := greatest(coalesce(_watch_time_ms,0),0);
  _video_duration_ms := greatest(coalesce(_video_duration_ms,0),0);
  _replay_count := greatest(coalesce(_replay_count,0),0);
  effective_watch := case
    when _video_duration_ms > 0 then least(
      _watch_time_ms,
      _video_duration_ms * (1 + least(_replay_count,2))
    )
    else _watch_time_ms
  end;
  ratio := case when _video_duration_ms > 0
    then least(effective_watch::double precision / _video_duration_ms::double precision,1)
    else 0 end;

  insert into public.video_engagement_sessions(
    video_id,user_id,impression_id,watch_time_ms,effective_watch_time_ms,video_duration_ms,completion_rate,
    completed,replay_count,quick_skip,watched_2s,watched_5s,watched_10s
  ) values (
    _video_id,me,_impression_id,_watch_time_ms,effective_watch,_video_duration_ms,ratio,
    coalesce(_completed,false) or ratio >= 0.98,_replay_count,coalesce(_quick_skip,false),
    effective_watch >= 2000,effective_watch >= 5000,effective_watch >= 10000
  )
  on conflict(video_id,impression_id) do update set
    watch_time_ms = greatest(public.video_engagement_sessions.watch_time_ms,excluded.watch_time_ms),
    effective_watch_time_ms = greatest(public.video_engagement_sessions.effective_watch_time_ms,excluded.effective_watch_time_ms),
    video_duration_ms = greatest(public.video_engagement_sessions.video_duration_ms,excluded.video_duration_ms),
    completion_rate = greatest(public.video_engagement_sessions.completion_rate,excluded.completion_rate),
    completed = public.video_engagement_sessions.completed or excluded.completed,
    replay_count = greatest(public.video_engagement_sessions.replay_count,excluded.replay_count),
    quick_skip = public.video_engagement_sessions.quick_skip or excluded.quick_skip,
    watched_2s = public.video_engagement_sessions.watched_2s or excluded.watched_2s,
    watched_5s = public.video_engagement_sessions.watched_5s or excluded.watched_5s,
    watched_10s = public.video_engagement_sessions.watched_10s or excluded.watched_10s,
    updated_at = now()
  returning id, affinity_applied into row_id, already_applied;

  if not already_applied then
    strength :=
      ratio * public.recommendation_value('watch_completion_weight',0.70)
      + case when coalesce(_completed,false) or ratio >= 0.98
          then public.recommendation_value('completed_bonus',0.35) else 0 end
      + least(_replay_count,2) * public.recommendation_value('replay_bonus',0.16)
      - case when coalesce(_quick_skip,false)
          then public.recommendation_value('quick_skip_penalty',0.60) else 0 end;

    perform public.apply_video_interest_signal(me,_video_id,strength);
    update public.video_engagement_sessions
       set affinity_applied = true, updated_at = now()
     where id = row_id;
  end if;
  return true;
end;
$$;

revoke all on function public.record_video_engagement(uuid,uuid,bigint,bigint,boolean,integer,boolean)
  from public, anon;
grant execute on function public.record_video_engagement(uuid,uuid,bigint,bigint,boolean,integer,boolean)
  to authenticated, service_role;

-- Preserve the Android RPC shape while using effective watch time for quality analytics.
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
    coalesce(sum(s.effective_watch_time_ms),0)::bigint as watch_time_ms,
    coalesce(avg(s.effective_watch_time_ms)::double precision,0) as average_watch_time_ms,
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
grant execute on function public.get_creator_video_quality_analytics()
  to authenticated, service_role;

comment on column public.video_engagement_sessions.effective_watch_time_ms is
  'Quality watch time capped against duration/explicit replay so automatic loops do not inflate retention.';

notify pgrst,'reload schema';
commit;
