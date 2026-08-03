CREATE TABLE IF NOT EXISTS public.video_moderation_logs (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  video_id uuid NOT NULL,
  owner_id uuid NOT NULL,
  admin_id uuid NOT NULL,
  admin_name text,
  reason text NOT NULL,
  ip_address text,
  created_at timestamptz NOT NULL DEFAULT now()
);

GRANT SELECT ON public.video_moderation_logs TO authenticated;
GRANT ALL ON public.video_moderation_logs TO service_role;

ALTER TABLE public.video_moderation_logs ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "Admins read moderation logs" ON public.video_moderation_logs;
CREATE POLICY "Admins read moderation logs"
ON public.video_moderation_logs FOR SELECT TO authenticated
USING (public.has_role(auth.uid(), 'admin'::public.app_role));

CREATE INDEX IF NOT EXISTS idx_video_moderation_logs_created_at ON public.video_moderation_logs(created_at DESC);

DROP FUNCTION IF EXISTS public.admin_delete_video(uuid, text);

CREATE OR REPLACE FUNCTION public.admin_delete_video(_video_id uuid, _reason text DEFAULT NULL::text, _ip text DEFAULT NULL::text)
RETURNS void
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path TO 'public'
AS $function$
DECLARE
  me uuid := auth.uid();
  v public.social_videos;
  admin_name text;
BEGIN
  IF me IS NULL THEN
    RAISE EXCEPTION 'Not authenticated';
  END IF;

  SELECT * INTO v FROM public.social_videos WHERE id = _video_id;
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

    SELECT COALESCE(display_name, 'Administrador') INTO admin_name
      FROM public.profiles WHERE id = me;

    INSERT INTO public.video_moderation_logs (video_id, owner_id, admin_id, admin_name, reason, ip_address)
    VALUES (_video_id, v.user_id, me, admin_name, btrim(_reason), NULLIF(btrim(COALESCE(_ip, '')), ''));

    INSERT INTO public.notifications (user_id, title, body, type, is_system_protected)
    VALUES (
      v.user_id,
      'Seu vídeo foi removido',
      'Seu vídeo foi removido pela equipe de moderação da AfiliShop por violar nossas diretrizes. Motivo: ' || btrim(_reason) || '. Se você acredita que foi um engano, entre em contato com o suporte.',
      'admin'::public.notification_type,
      true
    );
  END IF;

  DELETE FROM public.video_shares WHERE video_id = _video_id;
  DELETE FROM public.video_view_events WHERE video_id = _video_id;
  DELETE FROM public.video_likes WHERE video_id = _video_id;
  DELETE FROM public.video_comments WHERE video_id = _video_id;
  DELETE FROM public.social_videos WHERE id = _video_id;
END;
$function$;
