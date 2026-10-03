BEGIN;

ALTER TABLE public.profiles
  ADD COLUMN IF NOT EXISTS level integer NOT NULL DEFAULT 1,
  ADD COLUMN IF NOT EXISTS active_frame_url text;

DO $$
BEGIN
  IF NOT EXISTS (
    SELECT 1
    FROM pg_constraint
    WHERE conname = 'profiles_level_positive'
      AND conrelid = 'public.profiles'::regclass
  ) THEN
    ALTER TABLE public.profiles
      ADD CONSTRAINT profiles_level_positive CHECK (level >= 1);
  END IF;
END $$;

ALTER TABLE public.profiles_public
  ADD COLUMN IF NOT EXISTS level integer NOT NULL DEFAULT 1,
  ADD COLUMN IF NOT EXISTS active_frame_url text;

ALTER TABLE public.profiles_chat
  ADD COLUMN IF NOT EXISTS level integer NOT NULL DEFAULT 1,
  ADD COLUMN IF NOT EXISTS active_frame_url text;

UPDATE public.profiles_public pp
SET
  level = p.level,
  active_frame_url = p.active_frame_url
FROM public.profiles p
WHERE p.id = pp.id;

UPDATE public.profiles_chat pc
SET
  level = p.level,
  active_frame_url = p.active_frame_url
FROM public.profiles p
WHERE p.id = pc.id;

CREATE OR REPLACE FUNCTION public.sync_profile_projections()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
BEGIN
  IF TG_OP = 'DELETE' THEN
    DELETE FROM public.profiles_public WHERE id = OLD.id;
    DELETE FROM public.profiles_chat WHERE id = OLD.id;
    RETURN OLD;
  END IF;

  IF coalesce(NEW.is_banned, false) OR NEW.status IS DISTINCT FROM 'active' THEN
    DELETE FROM public.profiles_public WHERE id = NEW.id;
    DELETE FROM public.profiles_chat WHERE id = NEW.id;
    RETURN NEW;
  END IF;

  INSERT INTO public.profiles_public (
    id, display_name, avatar_url, bio, verification_type, is_admin,
    city, state, social_links, is_seller, followers_count, following_count,
    level, active_frame_url
  )
  VALUES (
    NEW.id,
    NEW.display_name,
    NEW.avatar_url,
    NEW.bio,
    NEW.verification_type,
    coalesce(NEW.is_admin, false),
    NEW.city,
    NEW.state,
    NEW.social_links,
    NEW.is_seller,
    (SELECT count(*) FROM public.user_follows f WHERE f.following_id = NEW.id),
    (SELECT count(*) FROM public.user_follows f WHERE f.follower_id = NEW.id),
    greatest(coalesce(NEW.level, 1), 1),
    NEW.active_frame_url
  )
  ON CONFLICT (id) DO UPDATE SET
    display_name = EXCLUDED.display_name,
    avatar_url = EXCLUDED.avatar_url,
    bio = EXCLUDED.bio,
    verification_type = EXCLUDED.verification_type,
    is_admin = EXCLUDED.is_admin,
    city = EXCLUDED.city,
    state = EXCLUDED.state,
    social_links = EXCLUDED.social_links,
    is_seller = EXCLUDED.is_seller,
    level = EXCLUDED.level,
    active_frame_url = EXCLUDED.active_frame_url;

  INSERT INTO public.profiles_chat (
    id, display_name, avatar_url, bio, verification_type, is_admin,
    hide_last_seen, last_seen_at, level, active_frame_url
  )
  VALUES (
    NEW.id,
    NEW.display_name,
    NEW.avatar_url,
    NEW.bio,
    NEW.verification_type,
    coalesce(NEW.is_admin, false),
    coalesce(NEW.hide_last_seen, false),
    CASE WHEN coalesce(NEW.hide_last_seen, false) THEN NULL ELSE NEW.last_seen_at END,
    greatest(coalesce(NEW.level, 1), 1),
    NEW.active_frame_url
  )
  ON CONFLICT (id) DO UPDATE SET
    display_name = EXCLUDED.display_name,
    avatar_url = EXCLUDED.avatar_url,
    bio = EXCLUDED.bio,
    verification_type = EXCLUDED.verification_type,
    is_admin = EXCLUDED.is_admin,
    hide_last_seen = EXCLUDED.hide_last_seen,
    last_seen_at = EXCLUDED.last_seen_at,
    level = EXCLUDED.level,
    active_frame_url = EXCLUDED.active_frame_url;

  RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION public.sync_profile_projections() FROM PUBLIC;

CREATE OR REPLACE FUNCTION public.set_profile_frame(frame_url text)
RETURNS text
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
  me uuid := auth.uid();
  normalized text := NULLIF(btrim(frame_url), '');
BEGIN
  IF me IS NULL THEN
    RAISE EXCEPTION 'Not authenticated' USING ERRCODE = '42501';
  END IF;

  IF normalized IS NOT NULL AND char_length(normalized) > 2048 THEN
    RAISE EXCEPTION 'Frame URL is too long' USING ERRCODE = '22001';
  END IF;

  UPDATE public.profiles
  SET active_frame_url = normalized
  WHERE id = me;

  IF NOT FOUND THEN
    RAISE EXCEPTION 'Profile not found' USING ERRCODE = 'P0002';
  END IF;

  RETURN normalized;
END;
$$;

REVOKE ALL ON FUNCTION public.set_profile_frame(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.set_profile_frame(text) TO authenticated;

COMMENT ON COLUMN public.profiles.level IS
  'Profile progression level used to unlock cosmetic profile frames.';
COMMENT ON COLUMN public.profiles.active_frame_url IS
  'Currently equipped cosmetic profile frame. NULL means no frame.';

COMMIT;
