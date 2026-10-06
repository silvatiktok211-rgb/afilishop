begin;

-- A block is an explicit, durable negative preference. Blocked creators must be
-- absent from personalized candidates, not merely receive a lower score.
create or replace function public.get_personalized_video_feed(
  _limit integer default 40,
  _offset integer default 0
)
returns table(video_id uuid, relevance double precision)
language sql
stable
security definer
set search_path = public
as $$
with
me as (select auth.uid() as id),
limits as (
  select least(greatest(coalesce(_limit,40),1),100) as lim,
         greatest(coalesce(_offset,0),0) as off
),
affinity as (
  select a.entity_type,a.entity_key,
         (
           (a.positive_evidence - a.negative_evidence) /
           greatest(1 + a.positive_evidence + a.negative_evidence,1)
         ) *
         power(
           0.5,
           greatest(extract(epoch from (now()-a.last_signal_at))/86400.0,0) /
           greatest(public.recommendation_value('affinity_half_life_days',30),1)
         ) as score
    from public.user_interest_affinity a, me
   where a.user_id = me.id
),
entity_scores as (
  select e.video_id, coalesce(sum(a.score),0) as affinity_score
    from public.video_content_entities e
    join affinity a using(entity_type,entity_key)
   group by e.video_id
),
quality as (
  select s.video_id,
         avg(s.completion_rate) as completion,
         avg(case when s.replay_count > 0 then 1.0 else 0.0 end) as replay_rate,
         avg(case when s.quick_skip then 1.0 else 0.0 end) as skip_rate
    from public.video_engagement_sessions s
   where s.created_at > now() - interval '45 days'
   group by s.video_id
),
followed as (
  select uf.following_id as creator_id
    from public.user_follows uf, me
   where uf.follower_id = me.id
),
blocked as (
  select b.blocked_id as creator_id
    from public.blocked_users b, me
   where b.blocker_id = me.id
),
creator_exposure as (
  select v.user_id as creator_id,
         sum(greatest(coalesce(v.views_count,0),0))::double precision as total_views
    from public.social_videos v
   where v.is_active=true and v.user_id is not null
   group by v.user_id
),
recent_exposure as (
  select e.video_id,
         count(*)::double precision as exposure_count,
         max(e.created_at) as last_seen_at
    from public.video_view_events e, me
   where me.id is not null
     and e.user_id = me.id
     and e.created_at > now() - make_interval(
       hours => greatest(public.recommendation_value('rank_recent_exposure_hours',24),1)::integer
     )
   group by e.video_id
),
candidate_ids as (
  (select v.id
     from public.social_videos v
     join entity_scores e on e.video_id=v.id
    where v.is_active=true
    order by e.affinity_score desc, v.created_at desc
    limit 160)
  union
  (select v.id
     from public.social_videos v
     join followed f on f.creator_id=v.user_id
    where v.is_active=true
    order by v.created_at desc
    limit 100)
  union
  (select v.id
     from public.social_videos v
    where v.is_active=true
    order by v.created_at desc
    limit 180)
  union
  (select v.id
     from public.social_videos v
     join quality q on q.video_id=v.id
    where v.is_active=true
    order by (coalesce(q.completion,0) + coalesce(q.replay_rate,0) - coalesce(q.skip_rate,0)) desc
    limit 120)
  union
  -- Low-exposure creators get a discovery pool without follower-count privilege.
  -- Final ranking still depends on viewer affinity/quality rather than creator size.
  (select v.id
     from public.social_videos v
     join creator_exposure x on x.creator_id=v.user_id
    where v.is_active=true
      and x.total_views <= public.recommendation_value('creator_exposure_pool_max_views',5000)
    order by v.created_at desc
    limit 80)
  union
  (select v.id
     from public.social_videos v, me
    where v.is_active=true
    order by md5(v.id::text || coalesce(me.id::text,'guest'))
    limit 80)
),
scored as (
  select v.id,
    coalesce(e.affinity_score,0) * public.recommendation_value('rank_affinity_weight',2.40)
    + coalesce(q.completion,0) * public.recommendation_value('rank_completion_weight',1.30)
    + coalesce(q.replay_rate,0) * public.recommendation_value('rank_replay_weight',0.45)
    - coalesce(q.skip_rate,0) * public.recommendation_value('rank_skip_penalty',1.20)
    + least(
        case when greatest(v.views_count,0) > 0 then
          (
            greatest(coalesce(v.likes_count,0),0)
              * public.recommendation_value('rank_like_subweight',1.00)
            + greatest(coalesce(v.comments_count,0),0)
              * public.recommendation_value('rank_comment_subweight',1.20)
            + greatest(coalesce(v.shares_count,0),0)
              * public.recommendation_value('rank_share_subweight',1.40)
            + greatest(coalesce(v.saves_count,0),0)
              * public.recommendation_value('rank_save_subweight',1.30)
          ) / greatest(v.views_count,1)::double precision
          else 0 end,
        public.recommendation_value('rank_engagement_rate_cap',2.00)
      ) * public.recommendation_value('rank_engagement_weight',0.85)
    + (1.0 / (
        1.0 + greatest(extract(epoch from (now()-v.created_at))/3600.0,0)
          / greatest(public.recommendation_value('rank_freshness_hours',48.00),1.0)
      )) * public.recommendation_value('rank_freshness_weight',0.70)
    + case when f.creator_id is not null
        then public.recommendation_value('rank_following_weight',0.35) else 0 end
    + (
        (('x' || substr(md5(v.id::text || coalesce(me.id::text,'guest')),1,8))::bit(32)::bigint % 1000)::double precision / 1000.0
      ) * public.recommendation_value('rank_exploration_weight',0.30)
    - least(
        coalesce(rx.exposure_count,0),
        greatest(public.recommendation_value('rank_repeat_exposure_cap',3),1)
      ) * public.recommendation_value('rank_recent_exposure_penalty',0.45)
    as relevance
  from candidate_ids c
  join public.social_videos v on v.id=c.id
  cross join me
  left join entity_scores e on e.video_id=v.id
  left join quality q on q.video_id=v.id
  left join followed f on f.creator_id=v.user_id
  left join blocked b on b.creator_id=v.user_id
  left join public.user_video_feedback feedback
    on feedback.user_id=me.id and feedback.video_id=v.id and feedback.not_interested=true
  left join recent_exposure rx on rx.video_id=v.id
  where v.is_active=true
    and b.creator_id is null
    and feedback.video_id is null
    and (
      rx.last_seen_at is null
      or rx.last_seen_at < now() - make_interval(
        mins => greatest(public.recommendation_value('rank_video_cooldown_minutes',45),0)::integer
      )
    )
)
select id,relevance
from scored,limits
order by relevance desc,id
offset (select off from limits)
limit (select lim from limits);
$$;

revoke all on function public.get_personalized_video_feed(integer,integer) from public, anon;
grant execute on function public.get_personalized_video_feed(integer,integer)
  to authenticated, service_role;

notify pgrst,'reload schema';
commit;
