ALTER TABLE public.social_videos ADD COLUMN IF NOT EXISTS shares_count integer NOT NULL DEFAULT 0;

CREATE OR REPLACE FUNCTION public.admin_set_video_metrics(
  _video_id uuid,
  _views integer,
  _likes integer,
  _shares integer
)
RETURNS void
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path TO 'public'
AS $$
DECLARE
  me uuid := auth.uid();
  owner uuid;
BEGIN
  IF me IS NULL THEN RAISE EXCEPTION 'Não autenticado'; END IF;
  IF NOT public.has_role(me, 'admin'::public.app_role) THEN
    RAISE EXCEPTION 'Somente administradores podem ajustar métricas';
  END IF;

  SELECT user_id INTO owner FROM public.social_videos WHERE id = _video_id;
  IF owner IS NULL THEN RAISE EXCEPTION 'Vídeo não encontrado'; END IF;
  IF owner <> me THEN
    RAISE EXCEPTION 'Você só pode ajustar métricas dos seus próprios vídeos';
  END IF;

  UPDATE public.social_videos
     SET views_count = GREATEST(COALESCE(_views, 0), 0),
         likes_count = GREATEST(COALESCE(_likes, 0), 0),
         shares_count = GREATEST(COALESCE(_shares, 0), 0),
         updated_at = now()
   WHERE id = _video_id;
END;
$$;

GRANT EXECUTE ON FUNCTION public.admin_set_video_metrics(uuid, integer, integer, integer) TO authenticated;