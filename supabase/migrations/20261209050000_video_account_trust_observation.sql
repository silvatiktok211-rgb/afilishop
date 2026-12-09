BEGIN;

-- Phase 1: private observation, not an automatic fraud verdict.
-- Keep existing qualified-view RPCs, counts, and viral refresh unchanged.
CREATE TABLE IF NOT EXISTS private.video_account_trust (
    user_id uuid PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    viewer_number bigint GENERATED ALWAYS AS IDENTITY UNIQUE NOT NULL,
    first_observed_at timestamptz NOT NULL DEFAULT now(),
    last_observed_at timestamptz NOT NULL,
    qualified_views_24h integer NOT NULL DEFAULT 0 CHECK (qualified_views_24h >= 0),
    distinct_videos_24h integer NOT NULL DEFAULT 0 CHECK (distinct_videos_24h >= 0),
    estimated_overlaps_24h integer NOT NULL DEFAULT 0 CHECK (estimated_overlaps_24h >= 0),
    peak_views_minute integer NOT NULL DEFAULT 0 CHECK (peak_views_minute >= 0),
    coordinated_peers_24h integer NOT NULL DEFAULT 0 CHECK (coordinated_peers_24h >= 0),
    risk_score integer CHECK (risk_score BETWEEN 0 AND 100),
    computed_at timestamptz NOT NULL DEFAULT now()
);
ALTER TABLE private.video_account_trust ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON private.video_account_trust FROM PUBLIC, anon, authenticated;
REVOKE ALL ON SEQUENCE private.video_account_trust_viewer_number_seq FROM PUBLIC, anon, authenticated;
GRANT SELECT ON private.video_account_trust TO service_role;
CREATE INDEX IF NOT EXISTS af_trust_qualified_time_idx
ON public.video_view_events (qualified_at DESC, user_id, video_id)
WHERE qualified_at IS NOT NULL AND user_id IS NOT NULL;

-- Signals are intentionally conservative and advisory.
-- The time interval is estimated from confirmation, not proof of continuous playback.
CREATE OR REPLACE FUNCTION private.refresh_video_account_trust()
RETURNS integer LANGUAGE plpgsql SECURITY INVOKER SET search_path = '' AS $$
DECLARE changed integer;
BEGIN
  IF NOT pg_try_advisory_xact_lock(763104525::bigint) THEN RETURN 0; END IF;
  WITH observed AS MATERIALIZED (
    SELECT q.user_id, q.video_id, q.impression_id, q.qualified_at AS finished,
      greatest(a.started_at, q.qualified_at - least(q.watch_time_ms,600000) * interval '1 millisecond') AS started
    FROM public.video_view_events q
    JOIN private.video_view_attempts a
      ON a.video_id=q.video_id AND a.impression_id=q.impression_id
      AND a.user_id=q.user_id AND a.viewer_key='u:'||q.user_id::text
    JOIN auth.users u ON u.id=q.user_id
    WHERE q.qualified_at>now()-interval '24 hours'
      AND q.qualified_at<=now()
      AND a.started_at>=now()-interval '25 hours'
      AND q.viewer_key='u:'||q.user_id::text
      AND a.counted AND q.watch_time_ms>=3000
      AND q.qualified_at>=a.started_at
      AND q.watch_time_ms<=extract(epoch FROM (q.qualified_at-a.started_at))*1000+500
  ), ordered AS (
    SELECT o.*,
      max(finished) OVER (PARTITION BY user_id ORDER BY started,finished,video_id,impression_id
          ROWS BETWEEN UNBOUNDED PRECEDING AND 1 PRECEDING) AS prior_end
    FROM observed o
  ), activity AS (
    SELECT user_id, count(*)::integer AS views,
      count(DISTINCT video_id)::integer AS videos,
      count(*) FILTER (WHERE prior_end>started+interval '1500 milliseconds')::integer AS overlap_count,
      max(finished) AS last_seen
    FROM ordered GROUP BY user_id
  ), minute_counts AS (
    SELECT user_id,date_trunc('minute',finished) AS minute,count(*)::integer AS views
    FROM observed GROUP BY user_id,date_trunc('minute',finished)
  ), peaks AS (
    SELECT user_id,max(views)::integer AS peak FROM minute_counts GROUP BY user_id
  ), first_views AS (
    SELECT DISTINCT ON (user_id,video_id) user_id,video_id,finished
    FROM observed ORDER BY user_id,video_id,finished,impression_id
  ), small_groups AS (
    SELECT video_id,date_trunc('minute',finished) AS minute
    FROM first_views
    GROUP BY video_id,date_trunc('minute',finished)
    HAVING count(*) BETWEEN 2 AND 16
  ), pair_hits AS (
    SELECT a.user_id AS left_id,b.user_id AS right_id,count(DISTINCT a.video_id) AS shared_videos
    FROM small_groups g
    JOIN first_views a ON a.video_id=g.video_id AND date_trunc('minute',a.finished)=g.minute
    JOIN first_views b ON b.video_id=g.video_id AND date_trunc('minute',b.finished)=g.minute
      AND a.user_id<b.user_id
    GROUP BY a.user_id,b.user_id
    HAVING count(DISTINCT a.video_id)>=3
  ), links AS (
    SELECT left_id AS user_id,right_id AS peer FROM pair_hits
    UNION ALL SELECT right_id,left_id FROM pair_hits
  ), peers AS (
    SELECT user_id,count(DISTINCT peer)::integer AS count FROM links GROUP BY user_id
  ), snapshot AS (
    SELECT a.*,coalesce(p.peak,0) AS peak,coalesce(c.count,0) AS peers,
      CASE WHEN a.views<8 THEN NULL
        ELSE least(100,
          (CASE WHEN a.overlap_count>=3 THEN 40 WHEN a.overlap_count>=1 THEN 15 ELSE 0 END)
          +(CASE WHEN p.peak>=15 THEN 20 WHEN p.peak>=10 THEN 10 ELSE 0 END)
          +(CASE WHEN coalesce(c.count,0)>=3 THEN 40 WHEN coalesce(c.count,0)>=1 THEN 15 ELSE 0 END))
      END AS risk
    FROM activity a LEFT JOIN peaks p USING(user_id) LEFT JOIN peers c USING(user_id)
  ), updated AS (
    INSERT INTO private.video_account_trust
      (user_id,last_observed_at,qualified_views_24h,distinct_videos_24h,estimated_overlaps_24h,
       peak_views_minute,coordinated_peers_24h,risk_score,computed_at)
    SELECT user_id,last_seen,views,videos,overlap_count,peak,peers,risk,now() FROM snapshot
    ON CONFLICT(user_id) DO UPDATE SET
      last_observed_at=excluded.last_observed_at,
      qualified_views_24h=excluded.qualified_views_24h,
      distinct_videos_24h=excluded.distinct_videos_24h,
      estimated_overlaps_24h=excluded.estimated_overlaps_24h,
      peak_views_minute=excluded.peak_views_minute,
      coordinated_peers_24h=excluded.coordinated_peers_24h,
      risk_score=excluded.risk_score,computed_at=excluded.computed_at
    RETURNING 1
  ) SELECT count(*)::integer INTO changed FROM updated;
  -- Preserve the internal number; clear obsolete risk indicators for inactive viewers.
  UPDATE private.video_account_trust SET qualified_views_24h=0,distinct_videos_24h=0,
      estimated_overlaps_24h=0,peak_views_minute=0,coordinated_peers_24h=0,risk_score=NULL,computed_at=now()
    WHERE last_observed_at<=now()-interval '24 hours' AND qualified_views_24h<>0;
  RETURN changed;
END;
$$;
REVOKE ALL ON FUNCTION private.refresh_video_account_trust() FROM PUBLIC, anon, authenticated, service_role;

-- Run first, in this transaction. If compatibility fails, nothing is installed.
SELECT private.refresh_video_account_trust() AS accounts_observed;
SELECT cron.schedule('afilishop-trust-observe','7,22,37,52 * * * *',
    'SELECT private.refresh_video_account_trust()');
COMMIT;
