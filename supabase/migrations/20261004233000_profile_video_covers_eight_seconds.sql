-- Increase existing profile video covers to eight seconds.
-- Apply after 20261004220000_profile_video_covers_and_first_visit_audio.sql.
-- Keeps cover ownership, administrator-only audio, cleanup and the 8 MB bucket unchanged.
BEGIN;

ALTER TABLE public.profile_covers DROP CONSTRAINT IF EXISTS profile_cover_video_duration;
ALTER TABLE public.profile_covers ADD CONSTRAINT profile_cover_video_duration CHECK (
  (object_path LIKE '%.mp4' AND duration_ms IS NOT NULL AND duration_ms BETWEEN 1 AND 8000)
  OR (object_path NOT LIKE '%.mp4' AND duration_ms IS NULL AND audio_enabled = false)
);

CREATE OR REPLACE FUNCTION public.profile_cover_video_config(_user_id uuid)
RETURNS jsonb LANGUAGE sql STABLE SECURITY DEFINER SET search_path = '' AS $$
  SELECT jsonb_build_object('max_duration_ms',8000,'audio_enabled',public.profile_cover_audio_allowed(_user_id));
$$;
REVOKE ALL ON FUNCTION public.profile_cover_video_config(uuid) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.profile_cover_video_config(uuid) TO anon, authenticated;

NOTIFY pgrst, 'reload schema';
COMMIT;
