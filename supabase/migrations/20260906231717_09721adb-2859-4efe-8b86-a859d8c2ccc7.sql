CREATE OR REPLACE FUNCTION public.notify_on_video_save()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE owner_id uuid; saver_name text;
BEGIN
  IF NEW.user_id IS NULL THEN RETURN NEW; END IF;
  SELECT user_id INTO owner_id FROM public.social_videos WHERE id = NEW.video_id;
  IF owner_id IS NULL OR owner_id = NEW.user_id THEN RETURN NEW; END IF;
  SELECT COALESCE(NULLIF(trim(display_name), ''), 'Alguém') INTO saver_name FROM public.profiles WHERE id = NEW.user_id;
  saver_name := COALESCE(saver_name, 'Alguém');
  PERFORM public.upsert_social_notification(
    owner_id,
    'video_save:actor:' || NEW.user_id::text,
    'video_save'::public.notification_type,
    NEW.user_id,
    saver_name || ' salvou seu vídeo',
    saver_name || ' salvou {count} dos seus vídeos',
    'Toque para ver o vídeo salvo.',
    '/videos?v=' || NEW.video_id::text
  );
  RETURN NEW;
END;
$$;

REVOKE EXECUTE ON FUNCTION public.notify_on_video_save() FROM PUBLIC, anon, authenticated;

DROP TRIGGER IF EXISTS trg_notify_on_video_save ON public.video_saves;
CREATE TRIGGER trg_notify_on_video_save
AFTER INSERT ON public.video_saves
FOR EACH ROW EXECUTE FUNCTION public.notify_on_video_save();

CREATE OR REPLACE FUNCTION public.update_video_saves_count()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
  IF TG_OP = 'INSERT' THEN
    UPDATE public.social_videos
       SET saves_count = GREATEST(COALESCE(saves_count, 0) + 1, 0)
     WHERE id = NEW.video_id;
    RETURN NEW;
  ELSIF TG_OP = 'DELETE' THEN
    UPDATE public.social_videos
       SET saves_count = GREATEST(COALESCE(saves_count, 0) - 1, 0)
     WHERE id = OLD.video_id;
    RETURN OLD;
  END IF;
  RETURN NULL;
END;
$$;

REVOKE EXECUTE ON FUNCTION public.update_video_saves_count() FROM PUBLIC, anon, authenticated;

DROP TRIGGER IF EXISTS trg_video_saves_count ON public.video_saves;
CREATE TRIGGER trg_video_saves_count
AFTER INSERT OR DELETE ON public.video_saves
FOR EACH ROW EXECUTE FUNCTION public.update_video_saves_count();