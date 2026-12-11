ALTER TABLE public.social_videos ADD COLUMN IF NOT EXISTS ai_topics text[] NOT NULL DEFAULT '{}';
COMMENT ON COLUMN public.social_videos.ai_topics IS 'Assuntos visuais identificados pela IA na checagem de publicação; alimentam busca e feed.';

CREATE OR REPLACE FUNCTION public.invalidate_social_video_search()
RETURNS trigger LANGUAGE plpgsql SECURITY INVOKER SET search_path = public, pg_temp AS $$
BEGIN
  IF NEW.description IS DISTINCT FROM OLD.description
    OR NEW.product_title IS DISTINCT FROM OLD.product_title
    OR NEW.ai_topics IS DISTINCT FROM OLD.ai_topics THEN
    NEW.search_embedding := NULL;
    NEW.search_indexed_at := NULL;
  END IF;
  RETURN NEW;
END;
$$;
DROP TRIGGER IF EXISTS social_videos_search_refresh ON public.social_videos;
CREATE TRIGGER social_videos_search_refresh
BEFORE UPDATE OF description, product_title, ai_topics ON public.social_videos
FOR EACH ROW EXECUTE FUNCTION public.invalidate_social_video_search();

CREATE OR REPLACE FUNCTION public.personalized_video_feed(_limit integer DEFAULT 12, _offset integer DEFAULT 0)
RETURNS TABLE (video_id uuid, score double precision)
LANGUAGE sql STABLE SECURITY DEFINER
SET search_path = public, extensions, pg_temp
AS $$
  WITH me AS (SELECT auth.uid() AS uid),
  signals AS (
    SELECT l.video_id, 2.0::float8 AS w FROM public.video_likes l, me WHERE l.user_id = me.uid
    UNION ALL
    SELECT e.video_id, CASE WHEN e.completed THEN 1.5 ELSE 1.0 END
    FROM public.video_view_events e, me
    WHERE e.user_id = me.uid AND (e.completed OR e.progress_pct >= 50)
      AND e.created_at > now() - interval '60 days'
  ),
  liked AS (
    SELECT s.video_id, sum(s.w) AS w FROM signals s GROUP BY s.video_id ORDER BY sum(s.w) DESC LIMIT 60
  ),
  interest AS (
    SELECT avg(v.search_embedding) AS vec
    FROM liked JOIN public.social_videos v ON v.id = liked.video_id
    WHERE v.search_embedding IS NOT NULL
  ),
  seen AS (
    SELECT DISTINCT e.video_id FROM public.video_view_events e, me
    WHERE e.user_id = me.uid AND e.completed
  )
  SELECT v.id,
    (CASE WHEN i.vec IS NOT NULL AND v.search_embedding IS NOT NULL
          THEN 0.65 * (1 - (v.search_embedding <=> i.vec)) ELSE 0.30 END)
    + 0.20 * exp(-extract(epoch FROM now() - v.created_at) / 604800.0)
    + 0.15 * least(1.0, ln(1 + coalesce(v.likes_count,0) + coalesce(v.views_count,0) / 10.0) / 8.0)
    - CASE WHEN v.id IN (SELECT video_id FROM seen) THEN 0.25 ELSE 0 END
    AS score
  FROM public.social_videos v CROSS JOIN interest i
  WHERE v.is_active = true AND v.moderation_disabled = false
  ORDER BY score DESC, v.created_at DESC
  LIMIT least(greatest(_limit, 1), 50) OFFSET greatest(_offset, 0);
$$;
REVOKE ALL ON FUNCTION public.personalized_video_feed(integer, integer) FROM public, anon;
GRANT EXECUTE ON FUNCTION public.personalized_video_feed(integer, integer) TO authenticated, service_role;