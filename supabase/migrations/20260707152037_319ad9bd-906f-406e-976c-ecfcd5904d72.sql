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

  SELECT * INTO v FROM public.social_videos WHERE id = _video_id;
  IF v.id IS NULL THEN
    RAISE EXCEPTION 'Vídeo não encontrado';
  END IF;

  -- Owner can delete without reason; otherwise must be admin with reason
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

  DELETE FROM public.social_videos WHERE id = _video_id;
END;
$$;

GRANT EXECUTE ON FUNCTION public.admin_delete_video(uuid, text) TO authenticated;