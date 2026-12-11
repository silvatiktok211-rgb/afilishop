-- Manual rollout: review and run only with owner approval.
-- One automatic lexical index for descriptions (including hashtags), product
-- titles and visual AI topics. No model calls, category writes or data deletion.
BEGIN;
CREATE OR REPLACE FUNCTION public.af_video_lexical_vector(_description text, _product text, _topics text[])
RETURNS tsvector LANGUAGE sql IMMUTABLE SECURITY INVOKER
SET search_path = pg_catalog
AS $$
  WITH source AS (
    SELECT left(coalesce(_description,''),6000) AS caption,
           left(coalesce(_product,''),500) AS product,
           left(coalesce(array_to_string(_topics,' '),''),1000) AS topics
  ), normalized AS (
    SELECT translate(lower(caption),'áàâãäéèêëíìîïóòôõöúùûüç','aaaaaeeeeiiiiooooouuuuc') AS caption,
           translate(lower(product),'áàâãäéèêëíìîïóòôõöúùûüç','aaaaaeeeeiiiiooooouuuuc') AS product,
           translate(lower(topics),'áàâãäéèêëíìîïóòôõöúùûüç','aaaaaeeeeiiiiooooouuuuc') AS topics,
           translate(lower(regexp_replace(regexp_replace(caption,'([[:lower:][:digit:]])([[:upper:]])','\1 \2','g'),'_',' ','g')),
             'áàâãäéèêëíìîïóòôõöúùûüç','aaaaaeeeeiiiiooooouuuuc') AS expanded
    FROM source
  )
  SELECT setweight(to_tsvector('simple'::regconfig,topics),'A') ||
         setweight(to_tsvector('simple'::regconfig,product),'B') ||
         setweight(to_tsvector('simple'::regconfig,caption || ' ' || expanded),'C')
  FROM normalized;
$$;
REVOKE ALL ON FUNCTION public.af_video_lexical_vector(text,text,text[]) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.af_video_lexical_vector(text,text,text[]) TO authenticated, service_role;
CREATE INDEX IF NOT EXISTS af_video_lexical_prefix_gin
ON public.social_videos USING gin (public.af_video_lexical_vector(description,product_title,ai_topics))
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
    AND q.tsq IS NOT NULL
    AND public.af_video_lexical_vector(v.description,v.product_title,v.ai_topics) @@ q.tsq
  ORDER BY ts_rank(public.af_video_lexical_vector(v.description,v.product_title,v.ai_topics),q.tsq) DESC,
    v.created_at DESC, v.id
  LIMIT least(greatest(coalesce(_limit,30),1),30);
$$;
REVOKE ALL ON FUNCTION public.search_video_topic_prefix(text,integer) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.search_video_topic_prefix(text,integer) TO authenticated;
COMMIT;
-- Verify authenticated viewer RLS before rollout, and EXPLAIN ANALYZE at scale.
-- Existing rows are indexed automatically; updates/deletes update the index.
-- User-supplied text is not an AI verdict, a commercial category or safety authorization.
