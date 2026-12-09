BEGIN;

-- Additive, optional organic momentum layer. No historical public counters change.
-- Must be installed only after the existing engagement, qualified-view,
-- negative-feedback, promotion and repost migrations are present.
CREATE TABLE IF NOT EXISTS public.video_viral_scores (
    video_id uuid PRIMARY KEY REFERENCES public.social_videos(id) ON DELETE CASCADE,
    score double precision NOT NULL CHECK (score BETWEEN 0 AND 1),
    stage integer NOT NULL CHECK (stage BETWEEN 1 AND 5),
    sample_size integer NOT NULL CHECK (sample_size >= 0),
    viewers_15m integer NOT NULL DEFAULT 0,
    viewers_1h integer NOT NULL DEFAULT 0,
    viewers_6h integer NOT NULL DEFAULT 0,
    computed_at timestamptz NOT NULL DEFAULT now()
);
ALTER TABLE public.video_viral_scores ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.video_viral_scores FROM PUBLIC, anon, authenticated;
GRANT SELECT ON public.video_viral_scores TO authenticated;
GRANT ALL ON public.video_viral_scores TO service_role;
CREATE INDEX IF NOT EXISTS af_viral_rank_idx ON public.video_viral_scores(stage,score DESC);
CREATE INDEX IF NOT EXISTS af_viral_attempt_time_idx ON private.video_view_attempts(started_at DESC,video_id,user_id);
CREATE INDEX IF NOT EXISTS af_viral_reposts_time_idx ON public.video_reposts(video_id,created_at);

-- Restricted boolean only; never returns private behavioral data.
CREATE OR REPLACE FUNCTION public.af_viral_candidate_allowed(_video_id uuid)
RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER SET search_path='' AS $$
    SELECT auth.uid() IS NOT NULL
      AND public.account_is_active(auth.uid())
      AND public.social_features_allowed(auth.uid())
      AND EXISTS (
        SELECT 1 FROM public.social_videos v
        WHERE v.id=_video_id AND v.is_active AND NOT v.moderation_disabled
          AND v.user_id IS NOT NULL AND v.user_id<>auth.uid()
          AND NOT EXISTS (
            SELECT 1 FROM public.blocked_users b
            WHERE (b.blocker_id=auth.uid() AND b.blocked_id=v.user_id)
               OR (b.blocker_id=v.user_id AND b.blocked_id=auth.uid())
          )
          AND NOT EXISTS (
            SELECT 1 FROM public.user_video_feedback f
            WHERE f.user_id=auth.uid() AND f.video_id=v.id AND f.not_interested
          )
          AND NOT EXISTS (
            SELECT 1 FROM private.video_view_cooldowns d
            WHERE d.video_id=v.id AND d.viewer_key IN ('u:'||auth.uid()::text,'user:'||auth.uid()::text)
              AND d.counted_at>now()-interval '45 minutes'
          )
          AND NOT EXISTS (
            SELECT 1 FROM public.video_point_promotion_campaigns p
            WHERE p.video_id=v.id AND p.status<>'cancelled'
              AND p.starts_at<now() AND p.ends_at>now()-interval '48 hours'
          )
      )
$$;
REVOKE ALL ON FUNCTION public.af_viral_candidate_allowed(uuid) FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.af_viral_candidate_allowed(uuid) TO authenticated;
DROP POLICY IF EXISTS af_viral_read ON public.video_viral_scores;
CREATE POLICY af_viral_read ON public.video_viral_scores FOR SELECT TO authenticated
USING (
    computed_at>now()-interval '30 minutes'
    AND EXISTS (SELECT 1 FROM public.social_videos v WHERE v.id=video_id AND v.is_active AND NOT v.moderation_disabled)
    AND public.af_viral_candidate_allowed(video_id)
);

-- Refresh only from a trusted worker. Deduplicate by viewer/video, use server
-- challenges and qualified view timestamps, cap watch time by server elapsed time.
CREATE OR REPLACE FUNCTION public.refresh_video_viral_scores()
RETURNS integer LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE changed integer;
BEGIN
    IF NOT pg_try_advisory_xact_lock(763104524::bigint) THEN RETURN 0; END IF;
    WITH eligible AS MATERIALIZED (
      SELECT v.id,v.user_id
      FROM public.social_videos v
      WHERE v.is_active AND NOT v.moderation_disabled AND v.user_id IS NOT NULL
      AND public.account_is_active(v.user_id)
      AND NOT EXISTS (
        SELECT 1 FROM public.video_point_promotion_campaigns p
        WHERE p.video_id=v.id AND p.status<>'cancelled'
          AND p.starts_at<now() AND p.ends_at>now()-interval '48 hours'
      )
    ), observed AS MATERIALIZED (
      SELECT DISTINCT ON (e.video_id,e.user_id)
        e.video_id,e.user_id,e.created_at AS at,
        CASE WHEN e.video_duration_ms<=15000 THEN 1 WHEN e.video_duration_ms<=30000 THEN 2
             WHEN e.video_duration_ms<=60000 THEN 3 ELSE 4 END AS bucket,
        least(1.0,greatest(0.0,
          least(e.watch_time_ms::double precision,
                greatest(0.0,extract(epoch FROM (e.updated_at-a.started_at))*1000+500))
          / greatest(e.video_duration_ms,1))) AS retention,
        CASE WHEN e.quick_skip AND e.watch_time_ms<1500 THEN 1.0 ELSE 0.0 END AS skipped,
        CASE WHEN a.counted AND EXISTS (
           SELECT 1 FROM public.video_view_events q WHERE q.video_id=e.video_id
             AND q.user_id=e.user_id AND q.impression_id=e.impression_id AND q.qualified_at IS NOT NULL
        ) THEN 1 ELSE 0 END AS qualified
      FROM public.video_engagement_sessions e
      JOIN eligible v ON v.id=e.video_id
      JOIN private.video_view_attempts a ON a.video_id=e.video_id AND a.impression_id=e.impression_id AND a.user_id=e.user_id
      WHERE e.created_at>now()-interval '48 hours' AND a.started_at>now()-interval '48 hours'
        AND e.user_id IS NOT NULL AND e.user_id<>v.user_id
        AND public.account_is_active(e.user_id)
        AND e.video_duration_ms BETWEEN 1000 AND 3600000
        AND e.updated_at>=a.started_at
      ORDER BY e.video_id,e.user_id,e.created_at DESC,e.id DESC
    ), recent AS MATERIALIZED (
      SELECT * FROM observed WHERE at>now()-interval '24 hours'
    ), baseline AS (
      SELECT bucket,avg(retention) AS r,avg(CASE WHEN retention>=.98 THEN 1.0 ELSE 0.0 END) AS c
      FROM recent GROUP BY bucket
    ), population AS (
      SELECT greatest(8,least(30,ceil(count(DISTINCT user_id)*.10)::integer)) AS minimum
      FROM recent
    ), metrics AS (
      SELECT r.video_id,count(*)::integer AS n,
        count(*) FILTER (WHERE r.qualified=1)::integer AS q,
        avg(r.retention) AS retention,
        avg(CASE WHEN r.retention>=.98 THEN 1.0 ELSE 0.0 END) AS completion,
        avg(r.skipped) AS skips,
        avg(b.r) AS baseline_r,avg(b.c) AS baseline_c,
        avg(CASE WHEN EXISTS (SELECT 1 FROM public.video_reposts x WHERE x.video_id=r.video_id AND x.user_id=r.user_id AND x.created_at>now()-interval '24 hours') THEN 1.0 ELSE 0.0 END) AS repost_rate,
        avg(CASE WHEN EXISTS (SELECT 1 FROM public.video_shares x WHERE x.video_id=r.video_id AND x.user_id=r.user_id AND x.created_at>now()-interval '24 hours') THEN 1.0 ELSE 0.0 END) AS share_rate,
        avg(CASE WHEN EXISTS (SELECT 1 FROM public.video_saves x WHERE x.video_id=r.video_id AND x.user_id=r.user_id AND x.created_at>now()-interval '24 hours') THEN 1.0 ELSE 0.0 END) AS save_rate,
        avg(CASE WHEN EXISTS (SELECT 1 FROM public.video_likes x WHERE x.video_id=r.video_id AND x.user_id=r.user_id AND x.created_at>now()-interval '24 hours') THEN 1.0 ELSE 0.0 END) AS like_rate,
        avg(CASE WHEN EXISTS (SELECT 1 FROM public.video_comments x WHERE x.video_id=r.video_id AND x.user_id=r.user_id AND x.created_at>now()-interval '24 hours') THEN 1.0 ELSE 0.0 END) AS comment_rate,
        avg(CASE WHEN EXISTS (SELECT 1 FROM public.user_video_feedback x WHERE x.video_id=r.video_id AND x.user_id=r.user_id AND x.not_interested) THEN 1.0 ELSE 0.0 END) AS rejection,
        count(*) FILTER (WHERE r.qualified=1 AND r.at>now()-interval '15 minutes')::integer AS n15,
        count(*) FILTER (WHERE r.qualified=1 AND r.at>now()-interval '1 hour')::integer AS n1,
        count(*) FILTER (WHERE r.qualified=1 AND r.at>now()-interval '6 hours')::integer AS n6,
        count(*) FILTER (WHERE r.qualified=1 AND r.at<=now()-interval '1 hour' AND r.at>now()-interval '6 hours')::integer AS prev5
      FROM recent r JOIN baseline b USING(bucket) GROUP BY r.video_id
    ), scored AS (
      SELECT m.*,p.minimum,
        greatest(0.0,least(1.0,
          (m.n*(.28*least(1.0,m.retention/greatest(.35,m.baseline_r))
             +.20*least(1.0,m.completion/greatest(.25,m.baseline_c))
             +.10*least(1.0,m.share_rate/.08)
             +.10*least(1.0,m.repost_rate/.06)
             +.06*least(1.0,m.save_rate/.08)
             +.05*least(1.0,m.like_rate/.15)
             +.03*least(1.0,m.comment_rate/.08)
             +.18*least(1.0,m.n1::double precision/greatest(2.0,m.prev5/5.0))
             -.35*m.skips-.5*m.rejection)+8*.35)/(m.n+8)
        )) AS rank_score
      FROM metrics m CROSS JOIN population p
    ), updated AS (
      INSERT INTO public.video_viral_scores(video_id,score,stage,sample_size,viewers_15m,viewers_1h,viewers_6h,computed_at)
      SELECT video_id,rank_score,
        CASE WHEN n<minimum OR q<greatest(4,minimum/2) OR n1<2 OR skips>.50 OR rejection>.15 OR rank_score<.60 THEN 1
             WHEN n>=minimum*20 AND rank_score>=.78 THEN 5
             WHEN n>=minimum*8 AND rank_score>=.72 THEN 4
             WHEN n>=minimum*3 AND rank_score>=.66 THEN 3 ELSE 2 END,
        n,n15,n1,n6,now()
      FROM scored
      ON CONFLICT(video_id) DO UPDATE SET score=excluded.score,stage=excluded.stage,
        sample_size=excluded.sample_size,viewers_15m=excluded.viewers_15m,
        viewers_1h=excluded.viewers_1h,viewers_6h=excluded.viewers_6h,computed_at=excluded.computed_at
      RETURNING 1
    ) SELECT count(*)::integer INTO changed FROM updated;
    -- Remove only derived stale hints, never videos, engagement or user data.
    DELETE FROM public.video_viral_scores WHERE computed_at<now()-interval '30 minutes';
    RETURN changed;
END;
$$;
REVOKE ALL ON FUNCTION public.refresh_video_viral_scores() FROM PUBLIC,anon,authenticated;
GRANT EXECUTE ON FUNCTION public.refresh_video_viral_scores() TO service_role;

-- Validate dependencies by executing the calculation before enabling the job.
SELECT public.refresh_video_viral_scores() AS initial_scores;
DO $$
BEGIN
  IF EXISTS (SELECT 1 FROM pg_extension WHERE extname='pg_cron') THEN
    EXECUTE 'SELECT cron.schedule(''afilishop-viral-refresh'', ''*/15 * * * *'', ''SELECT public.refresh_video_viral_scores()'')';
  ELSE
    RAISE NOTICE 'Enable Supabase Cron and schedule refresh_video_viral_scores() every 15 minutes before rollout.';
  END IF;
END;
$$;
NOTIFY pgrst,'reload schema';
COMMIT;
