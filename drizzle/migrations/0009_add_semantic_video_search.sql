CREATE EXTENSION IF NOT EXISTS vector WITH SCHEMA extensions;

ALTER TABLE public.social_videos
  ADD COLUMN search_embedding extensions.vector(3072),
  ADD COLUMN search_indexed_at timestamp with time zone;

COMMENT ON COLUMN public.social_videos.search_embedding IS 'Vetor semântico gerado com google/gemini-embedding-2 para busca por assunto.';
COMMENT ON COLUMN public.social_videos.search_indexed_at IS 'Data da última indexação semântica do vídeo.';

CREATE OR REPLACE FUNCTION public.search_social_videos(
  query_embedding extensions.vector(3072),
  match_count integer DEFAULT 30
)
RETURNS TABLE (video_id uuid, similarity double precision)
LANGUAGE sql
STABLE
SECURITY INVOKER
SET search_path = public, extensions, pg_temp
AS $$
  SELECT
    videos.id AS video_id,
    1 - (videos.search_embedding <=> query_embedding) AS similarity
  FROM public.social_videos AS videos
  WHERE videos.is_active = true
    AND videos.moderation_disabled = false
    AND videos.search_embedding IS NOT NULL
    AND 1 - (videos.search_embedding <=> query_embedding) >= 0.40
  ORDER BY videos.search_embedding <=> query_embedding
  LIMIT LEAST(GREATEST(match_count, 1), 50);
$$;

REVOKE ALL ON FUNCTION public.search_social_videos(extensions.vector(3072), integer) FROM public, anon;
GRANT EXECUTE ON FUNCTION public.search_social_videos(extensions.vector(3072), integer) TO authenticated, service_role;