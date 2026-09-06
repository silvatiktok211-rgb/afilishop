ALTER TABLE public.social_videos ADD COLUMN IF NOT EXISTS saves_count integer NOT NULL DEFAULT 0;

CREATE OR REPLACE FUNCTION public.admin_set_video_metrics_full(
  _video_id uuid,
  _views integer,
  _likes integer,
  _comments integer,
  _shares integer,
  _saves integer
) RETURNS void
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  me uuid := auth.uid();
BEGIN
  IF me IS NULL THEN RAISE EXCEPTION 'Não autenticado'; END IF;
  IF NOT public.has_role(me, 'admin'::public.app_role) THEN
    RAISE EXCEPTION 'Somente administradores podem ajustar métricas';
  END IF;

  UPDATE public.social_videos
     SET views_count = GREATEST(COALESCE(_views, 0), 0),
         likes_count = GREATEST(COALESCE(_likes, 0), 0),
         comments_count = GREATEST(COALESCE(_comments, 0), 0),
         shares_count = GREATEST(COALESCE(_shares, 0), 0),
         saves_count = GREATEST(COALESCE(_saves, 0), 0),
         updated_at = now()
   WHERE id = _video_id;

  IF NOT FOUND THEN RAISE EXCEPTION 'Vídeo não encontrado'; END IF;
END;
$$;

REVOKE ALL ON FUNCTION public.admin_set_video_metrics_full(uuid,integer,integer,integer,integer,integer) FROM public, anon;
GRANT EXECUTE ON FUNCTION public.admin_set_video_metrics_full(uuid,integer,integer,integer,integer,integer) TO authenticated;