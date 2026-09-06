CREATE OR REPLACE FUNCTION public.notify_on_video_share()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE owner_id uuid; sharer_name text;
BEGIN
  IF NEW.user_id IS NULL THEN RETURN NEW; END IF;
  SELECT user_id INTO owner_id FROM public.social_videos WHERE id = NEW.video_id;
  IF owner_id IS NULL OR owner_id = NEW.user_id THEN RETURN NEW; END IF;
  SELECT COALESCE(NULLIF(trim(display_name), ''), 'Alguém') INTO sharer_name FROM public.profiles WHERE id = NEW.user_id;
  sharer_name := COALESCE(sharer_name, 'Alguém');
  PERFORM public.upsert_social_notification(
    owner_id,
    'video_share:actor:' || NEW.user_id::text,
    'video_share'::public.notification_type,
    NEW.user_id,
    sharer_name || ' compartilhou seu vídeo',
    sharer_name || ' compartilhou {count} dos seus vídeos',
    'Toque para ver o vídeo compartilhado.',
    '/videos?v=' || NEW.video_id::text
  );
  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_notify_on_video_share ON public.video_shares;
CREATE TRIGGER trg_notify_on_video_share
AFTER INSERT ON public.video_shares
FOR EACH ROW EXECUTE FUNCTION public.notify_on_video_share();