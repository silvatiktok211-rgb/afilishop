-- Add short MP4 covers and first-visit audio only for the verified Castiel administrator.
-- Apply to the existing shared AfiliShop database AFTER 20261003223000_profile_image_and_gif_covers.sql.
BEGIN;

ALTER TABLE public.profile_covers ADD COLUMN IF NOT EXISTS duration_ms integer;
ALTER TABLE public.profile_covers ADD COLUMN IF NOT EXISTS audio_enabled boolean NOT NULL DEFAULT false;
ALTER TABLE public.profile_covers DROP CONSTRAINT IF EXISTS profile_cover_owned_path;
ALTER TABLE public.profile_covers ADD CONSTRAINT profile_cover_owned_path CHECK (
  split_part(object_path, '/', 1) = user_id::text
  AND object_path ~ '^[0-9a-f-]{36}/[0-9a-f-]{36}[.](jpg|png|gif|webp|mp4)$'
);
ALTER TABLE public.profile_covers DROP CONSTRAINT IF EXISTS profile_cover_video_duration;
ALTER TABLE public.profile_covers ADD CONSTRAINT profile_cover_video_duration CHECK (
  (object_path LIKE '%.mp4' AND duration_ms IS NOT NULL AND duration_ms BETWEEN 1 AND 6000)
  OR (object_path NOT LIKE '%.mp4' AND duration_ms IS NULL AND audio_enabled = false)
);

CREATE OR REPLACE FUNCTION public.profile_cover_audio_allowed(_user_id uuid)
RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER SET search_path = '' AS $$
  SELECT coalesce(
    _user_id = '48883d13-bb16-4682-a38c-59f3fb75642e'::uuid
    AND public.has_role(_user_id, 'admin'::public.app_role)
    AND public.account_is_active(_user_id), false
  );
$$;
REVOKE ALL ON FUNCTION public.profile_cover_audio_allowed(uuid) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.profile_cover_audio_allowed(uuid) TO anon, authenticated;

-- This is a deletion outbox, not cover history. Only obsolete objects are queued.
CREATE TABLE IF NOT EXISTS public.profile_cover_object_cleanup (
  object_path text PRIMARY KEY,
  user_id uuid NOT NULL,
  queued_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT profile_cover_cleanup_owned_path CHECK(split_part(object_path,'/',1) = user_id::text)
);
ALTER TABLE public.profile_cover_object_cleanup ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.profile_cover_object_cleanup FROM PUBLIC, anon, authenticated;
GRANT SELECT, DELETE ON public.profile_cover_object_cleanup TO authenticated;
GRANT ALL ON public.profile_cover_object_cleanup TO service_role;
DROP POLICY IF EXISTS profile_cover_cleanup_owner ON public.profile_cover_object_cleanup;
CREATE POLICY profile_cover_cleanup_owner ON public.profile_cover_object_cleanup
FOR ALL TO authenticated USING(user_id = auth.uid()) WITH CHECK(user_id = auth.uid());

CREATE OR REPLACE FUNCTION public.enforce_profile_cover_video()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
BEGIN
  IF EXISTS(SELECT 1 FROM public.profile_cover_object_cleanup WHERE object_path = NEW.object_path) THEN
    RAISE EXCEPTION 'An obsolete cover object cannot be made current again' USING ERRCODE = '23514';
  END IF;
  IF NEW.object_path NOT LIKE '%.mp4' THEN
    NEW.duration_ms := NULL;
    NEW.audio_enabled := false;
  ELSIF NEW.audio_enabled AND NOT public.profile_cover_audio_allowed(NEW.user_id) THEN
    RAISE EXCEPTION 'Profile cover audio is exclusive to the configured administrator'
      USING ERRCODE = '23514';
  END IF;
  RETURN NEW;
END;
$$;
REVOKE ALL ON FUNCTION public.enforce_profile_cover_video() FROM PUBLIC, anon, authenticated;
DROP TRIGGER IF EXISTS profile_cover_video_guard ON public.profile_covers;
CREATE TRIGGER profile_cover_video_guard BEFORE INSERT OR UPDATE ON public.profile_covers
FOR EACH ROW EXECUTE FUNCTION public.enforce_profile_cover_video();

CREATE OR REPLACE FUNCTION public.queue_replaced_profile_cover()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
BEGIN
  IF TG_OP = 'DELETE' OR OLD.object_path IS DISTINCT FROM NEW.object_path THEN
    INSERT INTO public.profile_cover_object_cleanup(object_path,user_id)
      VALUES(OLD.object_path,OLD.user_id) ON CONFLICT(object_path) DO NOTHING;
  END IF;
  IF TG_OP = 'DELETE' THEN RETURN OLD; END IF;
  RETURN NEW;
END;
$$;
REVOKE ALL ON FUNCTION public.queue_replaced_profile_cover() FROM PUBLIC, anon, authenticated;
DROP TRIGGER IF EXISTS profile_cover_replacement_cleanup ON public.profile_covers;
CREATE TRIGGER profile_cover_replacement_cleanup AFTER UPDATE OR DELETE ON public.profile_covers
FOR EACH ROW EXECUTE FUNCTION public.queue_replaced_profile_cover();

UPDATE storage.buckets SET
  file_size_limit = 8388608,
  allowed_mime_types = ARRAY['image/jpeg','image/png','image/gif','image/webp','video/mp4']
WHERE id = 'profile-covers';

CREATE TABLE IF NOT EXISTS public.profile_cover_audio_visits (
  viewer_id uuid NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
  profile_id uuid NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
  first_visit_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY(viewer_id, profile_id),
  CONSTRAINT profile_cover_distinct_visitor CHECK (viewer_id <> profile_id)
);
ALTER TABLE public.profile_cover_audio_visits ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.profile_cover_audio_visits FROM PUBLIC, anon, authenticated;
GRANT SELECT ON public.profile_cover_audio_visits TO authenticated;
GRANT ALL ON public.profile_cover_audio_visits TO service_role;
DROP POLICY IF EXISTS profile_cover_audio_visits_own_read ON public.profile_cover_audio_visits;
CREATE POLICY profile_cover_audio_visits_own_read ON public.profile_cover_audio_visits
FOR SELECT TO authenticated USING(viewer_id = auth.uid());

CREATE OR REPLACE FUNCTION public.profile_cover_video_config(_user_id uuid)
RETURNS jsonb LANGUAGE sql STABLE SECURITY DEFINER SET search_path = '' AS $$
  SELECT jsonb_build_object('max_duration_ms',6000,'audio_enabled',public.profile_cover_audio_allowed(_user_id));
$$;
REVOKE ALL ON FUNCTION public.profile_cover_video_config(uuid) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.profile_cover_video_config(uuid) TO anon, authenticated;

CREATE OR REPLACE FUNCTION public.claim_profile_cover_audio(_profile_id uuid)
RETURNS boolean LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE viewer uuid := auth.uid(); inserted integer;
BEGIN
  IF viewer IS NULL OR viewer = _profile_id OR NOT public.account_is_active(viewer)
    OR NOT public.profile_cover_audio_allowed(_profile_id)
    OR NOT EXISTS (
      SELECT 1 FROM public.profile_covers c
      JOIN public.profiles_public p ON p.id = c.user_id
      WHERE c.user_id = _profile_id AND c.object_path LIKE '%.mp4' AND c.audio_enabled
    ) THEN RETURN false; END IF;
  INSERT INTO public.profile_cover_audio_visits(viewer_id,profile_id)
    VALUES(viewer,_profile_id) ON CONFLICT(viewer_id,profile_id) DO NOTHING;
  GET DIAGNOSTICS inserted = ROW_COUNT;
  RETURN inserted = 1;
END;
$$;
REVOKE ALL ON FUNCTION public.claim_profile_cover_audio(uuid) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.claim_profile_cover_audio(uuid) TO authenticated;
NOTIFY pgrst, 'reload schema';
COMMIT;
