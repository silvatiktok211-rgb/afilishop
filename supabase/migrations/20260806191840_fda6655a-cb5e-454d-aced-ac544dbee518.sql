CREATE OR REPLACE FUNCTION public.admin_delete_video(
  _video_id uuid,
  _reason text DEFAULT NULL::text,
  _ip text DEFAULT NULL::text
)
RETURNS void
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $function$
DECLARE
  me uuid := auth.uid();
  v public.social_videos%ROWTYPE;
  moderator_name text;
  may_moderate boolean := false;
BEGIN
  IF me IS NULL THEN
    RAISE EXCEPTION 'Usuário não autenticado';
  END IF;

  SELECT * INTO v
  FROM public.social_videos
  WHERE id = _video_id
  FOR UPDATE;

  IF NOT FOUND THEN
    RAISE EXCEPTION 'Vídeo não encontrado';
  END IF;

  may_moderate := public.has_any_role(
    me,
    ARRAY['admin'::public.app_role, 'editor'::public.app_role]
  );

  IF v.user_id <> me AND NOT may_moderate THEN
    RAISE EXCEPTION 'Somente o dono, um administrador ou a moderação pode excluir este vídeo';
  END IF;

  IF v.user_id <> me THEN
    IF _reason IS NULL OR btrim(_reason) = '' THEN
      RAISE EXCEPTION 'Informe o motivo da remoção';
    END IF;

    SELECT COALESCE(display_name, 'Equipe de moderação')
      INTO moderator_name
    FROM public.profiles
    WHERE id = me;

    INSERT INTO public.video_moderation_logs
      (video_id, owner_id, admin_id, admin_name, reason, ip_address)
    VALUES
      (_video_id, v.user_id, me, COALESCE(moderator_name, 'Equipe de moderação'), btrim(_reason), NULLIF(btrim(COALESCE(_ip, '')), ''));

    INSERT INTO public.notifications
      (user_id, title, body, type, is_system_protected)
    VALUES (
      v.user_id,
      'Seu vídeo foi removido',
      'Seu vídeo foi removido pela equipe de moderação da AfiliShop. Motivo: ' || btrim(_reason),
      'admin'::public.notification_type,
      true
    );
  END IF;

  DELETE FROM public.social_videos WHERE id = _video_id;

  IF NOT FOUND THEN
    RAISE EXCEPTION 'Não foi possível excluir o vídeo';
  END IF;
END;
$function$;

REVOKE ALL ON FUNCTION public.admin_delete_video(uuid, text, text) FROM PUBLIC;
REVOKE ALL ON FUNCTION public.admin_delete_video(uuid, text, text) FROM anon;
GRANT EXECUTE ON FUNCTION public.admin_delete_video(uuid, text, text) TO authenticated;
GRANT EXECUTE ON FUNCTION public.admin_delete_video(uuid, text, text) TO service_role;

DROP POLICY IF EXISTS "Admins read moderation logs" ON public.video_moderation_logs;
CREATE POLICY "Moderators read moderation logs"
ON public.video_moderation_logs
FOR SELECT
TO authenticated
USING (
  public.has_any_role(
    auth.uid(),
    ARRAY['admin'::public.app_role, 'editor'::public.app_role]
  )
);