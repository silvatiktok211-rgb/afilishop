-- OPTIONAL SETUP, NOT APPLIED AUTOMATICALLY.
-- Cosmetic feature isolated from existing profiles, chat, billing and RLS policies.
-- Review PROFILE_FRAMES.md before applying to the app's actual Supabase project.
BEGIN;

-- Fail atomically if the expected existing subscription/profile schema is absent.
DO $$ BEGIN
  PERFORM id FROM public.profiles_public LIMIT 0;
  PERFORM user_id, tier, status, expires_at FROM public.user_subscriptions LIMIT 0;
END $$;

CREATE SCHEMA IF NOT EXISTS profile_frames_private;
REVOKE ALL ON SCHEMA profile_frames_private FROM PUBLIC, anon, authenticated;
GRANT USAGE ON SCHEMA profile_frames_private TO anon, authenticated;

CREATE TABLE IF NOT EXISTS profile_frames_private.catalog (
  id text PRIMARY KEY,
  minimum_level integer NOT NULL CHECK (minimum_level BETWEEN 1 AND 4)
);
CREATE TABLE IF NOT EXISTS profile_frames_private.selections (
  user_id uuid PRIMARY KEY REFERENCES public.profiles(id) ON DELETE CASCADE,
  selected_frame_id text REFERENCES profile_frames_private.catalog(id),
  updated_at timestamptz NOT NULL DEFAULT now()
);
ALTER TABLE profile_frames_private.catalog ENABLE ROW LEVEL SECURITY;
ALTER TABLE profile_frames_private.selections ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON profile_frames_private.catalog, profile_frames_private.selections FROM PUBLIC, anon, authenticated;

INSERT INTO profile_frames_private.catalog (id, minimum_level) VALUES
  ('heart', 1), ('blue_crown', 1), ('blossom', 1), ('stars', 1), ('cat', 1),
  ('fire', 2), ('ocean', 2), ('butterfly', 2), ('forest', 2), ('neon', 2),
  ('dragon', 3), ('ice', 3), ('angel', 3), ('gold', 3), ('moon', 3),
  ('royal_dragon', 4), ('wolf', 4), ('legendary_heart', 4), ('sun', 4), ('royal_purple', 4)
ON CONFLICT (id) DO UPDATE SET minimum_level = EXCLUDED.minimum_level;

-- Provisional rule: free=1, active tier 1=2, tier 2=3, tier 3+=4.
-- This function is the only place where earning a level is defined.
-- It reads existing subscriptions; it grants no subscription or paid entitlement.
CREATE OR REPLACE FUNCTION profile_frames_private.current_level(_user_id uuid)
RETURNS integer LANGUAGE sql STABLE SECURITY DEFINER SET search_path = '' AS $$
  SELECT 1 + least(3, greatest(0, coalesce(max(s.tier), 0)))::integer
  FROM public.user_subscriptions s
  WHERE s.user_id = _user_id AND s.status = 'active'
    AND (s.expires_at IS NULL OR s.expires_at > now());
$$;
REVOKE ALL ON FUNCTION profile_frames_private.current_level(uuid) FROM PUBLIC, anon, authenticated;

-- Intentional public read: only already-public profiles and cosmetic fields.
-- Neither subscription records nor private account fields are returned.
CREATE OR REPLACE FUNCTION profile_frames_private.read_frames(_user_ids uuid[])
RETURNS TABLE (user_id uuid, level integer, selected_frame_id text)
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = '' AS $$
BEGIN
  IF coalesce(cardinality(_user_ids), 0) > 100 THEN
    RAISE EXCEPTION 'At most 100 profiles per request' USING ERRCODE = '22023';
  END IF;
  RETURN QUERY
  SELECT p.id, earned.level,
    CASE WHEN c.minimum_level <= earned.level THEN chosen.selected_frame_id ELSE NULL END
  FROM public.profiles_public p
  LEFT JOIN profile_frames_private.selections chosen ON chosen.user_id = p.id
  LEFT JOIN profile_frames_private.catalog c ON c.id = chosen.selected_frame_id
  CROSS JOIN LATERAL (SELECT profile_frames_private.current_level(p.id) AS level) earned
  WHERE p.id = ANY(coalesce(_user_ids, ARRAY[]::uuid[]));
END;
$$;
REVOKE ALL ON FUNCTION profile_frames_private.read_frames(uuid[]) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION profile_frames_private.read_frames(uuid[]) TO anon, authenticated;

CREATE OR REPLACE FUNCTION profile_frames_private.select_frame(_frame_id text)
RETURNS TABLE (user_id uuid, level integer, selected_frame_id text)
LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE
  owner_id uuid := auth.uid();
  required_level integer;
BEGIN
  IF owner_id IS NULL OR NOT EXISTS (SELECT 1 FROM public.profiles_public p WHERE p.id = owner_id) THEN
    RAISE EXCEPTION 'Active account required' USING ERRCODE = '42501';
  END IF;
  IF _frame_id IS NOT NULL THEN
    SELECT c.minimum_level INTO required_level FROM profile_frames_private.catalog c WHERE c.id = _frame_id;
    IF required_level IS NULL THEN
      RAISE EXCEPTION 'Unknown frame' USING ERRCODE = '22023';
    END IF;
    IF required_level > profile_frames_private.current_level(owner_id) THEN
      RAISE EXCEPTION 'Frame not unlocked' USING ERRCODE = '42501';
    END IF;
  END IF;
  INSERT INTO profile_frames_private.selections AS selected (user_id, selected_frame_id)
  VALUES (owner_id, _frame_id)
  ON CONFLICT ON CONSTRAINT selections_pkey DO UPDATE SET
    selected_frame_id = EXCLUDED.selected_frame_id, updated_at = now();
  RETURN QUERY SELECT * FROM profile_frames_private.read_frames(ARRAY[owner_id]);
END;
$$;
REVOKE ALL ON FUNCTION profile_frames_private.select_frame(text) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION profile_frames_private.select_frame(text) TO authenticated;

-- Only these two invoker wrappers are exposed via PostgREST.
CREATE OR REPLACE FUNCTION public.profile_frames_get(_user_ids uuid[])
RETURNS TABLE (user_id uuid, level integer, selected_frame_id text)
LANGUAGE sql STABLE SECURITY INVOKER SET search_path = '' AS $$
  SELECT * FROM profile_frames_private.read_frames(_user_ids);
$$;
REVOKE ALL ON FUNCTION public.profile_frames_get(uuid[]) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.profile_frames_get(uuid[]) TO anon, authenticated;

CREATE OR REPLACE FUNCTION public.profile_frame_select(_frame_id text)
RETURNS TABLE (user_id uuid, level integer, selected_frame_id text)
LANGUAGE sql SECURITY INVOKER SET search_path = '' AS $$
  SELECT * FROM profile_frames_private.select_frame(_frame_id);
$$;
REVOKE ALL ON FUNCTION public.profile_frame_select(text) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.profile_frame_select(text) TO authenticated;

NOTIFY pgrst, 'reload schema';
COMMIT;
