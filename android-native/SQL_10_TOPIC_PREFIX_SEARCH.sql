-- Manual rollout; review and run only with owner approval.
-- No new table, no data deletion, no change to existing RLS or moderation.
BEGIN;
CREATE OR REPLACE FUNCTION public.af_topic_search_vector(_topics text[])
RETURNS tsvector LANGUAGE sql IMMUTABLE SECURITY INVOKER
SET search_path = pg_catalog
AS $$
  SELECT to_tsvector('simple'::regconfig,
    translate(lower(coalesce(array_to_string(_topics, ' '), '')),
      'áàâãäéèêëíìîïóòôõöúùûüç','aaaaaeeeeiiiiooooouuuuc'));
$$;
REVOKE ALL ON FUNCTION public.af_topic_search_vector(text[]) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.af_topic_search_vector(text[]) TO authenticated, service_role;
CREATE INDEX IF NOT EXISTS af_video_topic_prefix_gin
ON public.social_videos USING gin (public.af_topic_search_vector(ai_topics))
WHERE is_active = true AND moderation_disabled = false;
CREATE OR REPLACE FUNCTION public.search_video_topic_prefix(_query text, _limit integer DEFAULT 30)
RETURNS TABLE(video_id uuid)
LANGUAGE sql STABLE SECURITY INVOKER
SET search_path = pg_catalog, public
AS $$
  WITH words AS (
    SELECT DISTINCT word FROM regexp_split_to_table(
      translate(lower(left(coalesce(_query,''),120)),
        'áàâãäéèêëíìîïóòôõöúùûüç','aaaaaeeeeiiiiooooouuuuc'),
      '[^[:alnum:]]+') AS parts(word)
    WHERE length(word) BETWEEN 2 AND 40
      AND word NOT IN ('de','da','do','das','dos','em','um','uma','com','para')
    ORDER BY word LIMIT 6
  ), q AS (
    SELECT CASE WHEN count(*) > 0
      THEN to_tsquery('simple'::regconfig, string_agg(quote_literal(word)||':*',' & ' ORDER BY word))
      ELSE NULL END AS tsq FROM words
  )
  SELECT v.id FROM public.social_videos v CROSS JOIN q
  WHERE (SELECT auth.uid()) IS NOT NULL
    AND v.is_active = true AND v.moderation_disabled = false
    AND q.tsq IS NOT NULL AND public.af_topic_search_vector(v.ai_topics) @@ q.tsq
  ORDER BY v.created_at DESC, v.id
  LIMIT least(greatest(coalesce(_limit,30),1),30);
$$;
REVOKE ALL ON FUNCTION public.search_video_topic_prefix(text,integer) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.search_video_topic_prefix(text,integer) TO authenticated;
COMMIT;
-- Validate under authenticated viewer JWT and RLS, not as service_role.
-- SELECT public.af_topic_search_vector(ARRAY['dança','dancinha','robôs']) @@ to_tsquery('simple','danc:* & robo:*');
