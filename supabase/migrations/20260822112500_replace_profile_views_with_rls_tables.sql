-- Replace security-definer views with RLS-protected projection tables.
-- These tables contain only fields intended for the social and chat interfaces.

BEGIN;

DROP VIEW IF EXISTS public.profiles_chat;
DROP VIEW IF EXISTS public.profiles_public;

CREATE TABLE public.profiles_public (
  id uuid PRIMARY KEY REFERENCES public.profiles(id) ON DELETE CASCADE,
  display_name text,
  avatar_url text,
  bio text,
  verification_type text,
  is_admin boolean NOT NULL DEFAULT false,
  city text,
  state text,
  social_links jsonb,
  is_seller boolean,
  followers_count bigint NOT NULL DEFAULT 0,
  following_count bigint NOT NULL DEFAULT 0
);

ALTER TABLE public.profiles_public ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.profiles_public FROM PUBLIC;
REVOKE ALL ON public.profiles_public FROM anon, authenticated;
GRANT SELECT ON public.profiles_public TO anon, authenticated;

CREATE POLICY "Public profiles are readable"
ON public.profiles_public
FOR SELECT
TO anon, authenticated
USING (true);

CREATE TABLE public.profiles_chat (
  id uuid PRIMARY KEY REFERENCES public.profiles(id) ON DELETE CASCADE,
  display_name text,
  avatar_url text,
  bio text,
  verification_type text,
  is_admin boolean NOT NULL DEFAULT false,
  hide_last_seen boolean NOT NULL DEFAULT false,
  last_seen_at timestamptz
);

ALTER TABLE public.profiles_chat ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.profiles_chat FROM PUBLIC;
REVOKE ALL ON public.profiles_chat FROM anon, authenticated;
GRANT SELECT ON public.profiles_chat TO authenticated;

CREATE POLICY "Participants can read chat profiles"
ON public.profiles_chat
FOR SELECT
TO authenticated
USING (
  id = auth.uid()
  OR EXISTS (
    SELECT 1
    FROM public.conversations c
    WHERE c.status = 'accepted'
      AND (
        (c.user_a = auth.uid() AND c.user_b = profiles_chat.id)
        OR
        (c.user_b = auth.uid() AND c.user_a = profiles_chat.id)
      )
  )
);

INSERT INTO public.profiles_public (
  id, display_name, avatar_url, bio, verification_type, is_admin,
  city, state, social_links, is_seller, followers_count, following_count
)
SELECT
  p.id,
  p.display_name,
  p.avatar_url,
  p.bio,
  p.verification_type,
  coalesce(p.is_admin, false),
  p.city,
  p.state,
  p.social_links,
  p.is_seller,
  (SELECT count(*) FROM public.user_follows f WHERE f.following_id = p.id),
  (SELECT count(*) FROM public.user_follows f WHERE f.follower_id = p.id)
FROM public.profiles p
WHERE coalesce(p.is_banned, false) = false
  AND p.status = 'active';

INSERT INTO public.profiles_chat (
  id, display_name, avatar_url, bio, verification_type, is_admin,
  hide_last_seen, last_seen_at
)
SELECT
  p.id,
  p.display_name,
  p.avatar_url,
  p.bio,
  p.verification_type,
  coalesce(p.is_admin, false),
  coalesce(p.hide_last_seen, false),
  CASE WHEN coalesce(p.hide_last_seen, false) THEN NULL ELSE p.last_seen_at END
FROM public.profiles p
WHERE coalesce(p.is_banned, false) = false
  AND p.status = 'active';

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
    city, state, social_links, is_seller, followers_count, following_count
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
    (SELECT count(*) FROM public.user_follows f WHERE f.follower_id = NEW.id)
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
    is_seller = EXCLUDED.is_seller;

  INSERT INTO public.profiles_chat (
    id, display_name, avatar_url, bio, verification_type, is_admin,
    hide_last_seen, last_seen_at
  )
  VALUES (
    NEW.id,
    NEW.display_name,
    NEW.avatar_url,
    NEW.bio,
    NEW.verification_type,
    coalesce(NEW.is_admin, false),
    coalesce(NEW.hide_last_seen, false),
    CASE WHEN coalesce(NEW.hide_last_seen, false) THEN NULL ELSE NEW.last_seen_at END
  )
  ON CONFLICT (id) DO UPDATE SET
    display_name = EXCLUDED.display_name,
    avatar_url = EXCLUDED.avatar_url,
    bio = EXCLUDED.bio,
    verification_type = EXCLUDED.verification_type,
    is_admin = EXCLUDED.is_admin,
    hide_last_seen = EXCLUDED.hide_last_seen,
    last_seen_at = EXCLUDED.last_seen_at;

  RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION public.sync_profile_projections() FROM PUBLIC;

DROP TRIGGER IF EXISTS trg_sync_profile_projections ON public.profiles;
CREATE TRIGGER trg_sync_profile_projections
AFTER INSERT OR UPDATE OR DELETE ON public.profiles
FOR EACH ROW
EXECUTE FUNCTION public.sync_profile_projections();

CREATE OR REPLACE FUNCTION public.refresh_profile_follow_counts(target_id uuid)
RETURNS void
LANGUAGE sql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
  UPDATE public.profiles_public
  SET
    followers_count = (
      SELECT count(*)
      FROM public.user_follows f
      WHERE f.following_id = target_id
    ),
    following_count = (
      SELECT count(*)
      FROM public.user_follows f
      WHERE f.follower_id = target_id
    )
  WHERE id = target_id;
$$;

REVOKE ALL ON FUNCTION public.refresh_profile_follow_counts(uuid) FROM PUBLIC;

CREATE OR REPLACE FUNCTION public.sync_profile_follow_counts()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
BEGIN
  IF TG_OP IN ('DELETE', 'UPDATE') THEN
    PERFORM public.refresh_profile_follow_counts(OLD.follower_id);
    PERFORM public.refresh_profile_follow_counts(OLD.following_id);
  END IF;

  IF TG_OP IN ('INSERT', 'UPDATE') THEN
    PERFORM public.refresh_profile_follow_counts(NEW.follower_id);
    PERFORM public.refresh_profile_follow_counts(NEW.following_id);
  END IF;

  IF TG_OP = 'DELETE' THEN
    RETURN OLD;
  END IF;
  RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION public.sync_profile_follow_counts() FROM PUBLIC;

DROP TRIGGER IF EXISTS trg_sync_profile_follow_counts ON public.user_follows;
CREATE TRIGGER trg_sync_profile_follow_counts
AFTER INSERT OR UPDATE OR DELETE ON public.user_follows
FOR EACH ROW
EXECUTE FUNCTION public.sync_profile_follow_counts();

COMMENT ON TABLE public.profiles_public IS
  'Safe social projection. Never stores phone, address, push tokens or moderation fields.';
COMMENT ON TABLE public.profiles_chat IS
  'Chat-safe projection visible only to accepted conversation participants.';

COMMIT;
