CREATE OR REPLACE FUNCTION public.invalidate_social_video_search()
RETURNS trigger
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = public, pg_temp
AS $$
BEGIN
  IF NEW.description IS DISTINCT FROM OLD.description
    OR NEW.product_title IS DISTINCT FROM OLD.product_title THEN
    NEW.search_embedding := NULL;
    NEW.search_indexed_at := NULL;
  END IF;
  RETURN NEW;
END;
$$;

CREATE TRIGGER social_videos_search_refresh
BEFORE UPDATE OF description, product_title ON public.social_videos
FOR EACH ROW
EXECUTE FUNCTION public.invalidate_social_video_search();