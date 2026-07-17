CREATE OR REPLACE FUNCTION public.admin_delete_video(_video_id uuid, _reason text DEFAULT NULL)
RETURNS void
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  me uuid := auth.uid();
  v public.social_videos;
BEGIN
  IF me IS NULL THEN
    RAISE EXCEPTION 'Not authenticated';
  END IF;

  SELECT * INTO v
  FROM public.social_videos
  WHERE id = _video_id;

  IF v.id IS NULL THEN
    RAISE EXCEPTION 'Vídeo não encontrado';
  END IF;

  IF v.user_id <> me THEN
    IF NOT public.has_role(me, 'admin'::public.app_role) THEN
      RAISE EXCEPTION 'Somente o dono ou um administrador pode excluir este vídeo';
    END IF;

    IF _reason IS NULL OR btrim(_reason) = '' THEN
      RAISE EXCEPTION 'Informe o motivo da remoção';
    END IF;

    INSERT INTO public.notifications (user_id, title, body, type, is_system_protected)
    VALUES (
      v.user_id,
      'Seu vídeo foi removido',
      'Motivo: ' || btrim(_reason),
      'admin'::public.notification_type,
      true
    );
  END IF;

  -- Remove dependências conhecidas antes do vídeo para evitar bloqueios por vínculos futuros/antigos.
  DELETE FROM public.video_shares WHERE video_id = _video_id;
  DELETE FROM public.video_view_events WHERE video_id = _video_id;
  DELETE FROM public.video_likes WHERE video_id = _video_id;
  DELETE FROM public.video_comments WHERE video_id = _video_id;
  DELETE FROM public.social_videos WHERE id = _video_id;
END;
$$;

GRANT EXECUTE ON FUNCTION public.admin_delete_video(uuid, text) TO authenticated;

DO $$
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM pg_constraint WHERE conname = 'video_shares_video_id_fkey'
  ) THEN
    ALTER TABLE public.video_shares
      ADD CONSTRAINT video_shares_video_id_fkey
      FOREIGN KEY (video_id) REFERENCES public.social_videos(id)
      ON DELETE CASCADE NOT VALID;
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM pg_constraint WHERE conname = 'video_view_events_video_id_fkey'
  ) THEN
    ALTER TABLE public.video_view_events
      ADD CONSTRAINT video_view_events_video_id_fkey
      FOREIGN KEY (video_id) REFERENCES public.social_videos(id)
      ON DELETE CASCADE NOT VALID;
  END IF;
END;
$$;