BEGIN;
CREATE SCHEMA IF NOT EXISTS profile_frames_private;
REVOKE ALL ON SCHEMA profile_frames_private FROM PUBLIC;
GRANT USAGE ON SCHEMA profile_frames_private TO anon, authenticated;
CREATE TABLE IF NOT EXISTS profile_frames_private.catalog (
  id text PRIMARY KEY, minimum_level integer NOT NULL CHECK (minimum_level BETWEEN 1 AND 4)
);
CREATE TABLE IF NOT EXISTS profile_frames_private.selections (
  user_id uuid PRIMARY KEY REFERENCES public.profiles(id) ON DELETE CASCADE,
  selected_frame_id text REFERENCES profile_frames_private.catalog(id), updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE profile_frames_private.progress (
  user_id uuid PRIMARY KEY REFERENCES public.profiles(id) ON DELETE CASCADE,
  xp bigint NOT NULL DEFAULT 0 CHECK (xp >= 0), last_activity_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE profile_frames_private.xp_events (
  user_id uuid NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
  kind text NOT NULL, source text NOT NULL, xp integer NOT NULL CHECK (xp > 0),
  created_at timestamptz NOT NULL DEFAULT now(), PRIMARY KEY(user_id, kind, source)
);
CREATE INDEX xp_events_daily ON profile_frames_private.xp_events(user_id, created_at);
ALTER TABLE profile_frames_private.catalog ENABLE ROW LEVEL SECURITY;
ALTER TABLE profile_frames_private.selections ENABLE ROW LEVEL SECURITY;
ALTER TABLE profile_frames_private.progress ENABLE ROW LEVEL SECURITY;
ALTER TABLE profile_frames_private.xp_events ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON ALL TABLES IN SCHEMA profile_frames_private FROM PUBLIC, anon, authenticated;
INSERT INTO profile_frames_private.catalog(id, minimum_level) VALUES
 ('heart',1),('blue_crown',1),('blossom',1),('stars',1),('cat',1),
 ('fire',2),('ocean',2),('butterfly',2),('forest',2),('neon',2),
 ('dragon',3),('ice',3),('angel',3),('gold',3),('moon',3),
 ('royal_dragon',4),('wolf',4),('legendary_heart',4),('sun',4),('royal_purple',4)
ON CONFLICT(id) DO UPDATE SET minimum_level = excluded.minimum_level;

CREATE FUNCTION profile_frames_private.award(_user_id uuid, _kind text, _source text, _xp integer)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE daily integer; granted integer;
BEGIN
  IF NOT public.account_is_active(_user_id) OR _xp <= 0 THEN RETURN; END IF;
  PERFORM pg_advisory_xact_lock(hashtextextended('xp:' || _user_id::text, 0));
  SELECT coalesce(sum(e.xp),0)::integer INTO daily FROM profile_frames_private.xp_events e
    WHERE e.user_id = _user_id AND e.created_at >= date_trunc('day', now() AT TIME ZONE 'UTC') AT TIME ZONE 'UTC';
  granted := least(_xp, greatest(0,100 - daily));
  IF granted = 0 THEN RETURN; END IF;
  INSERT INTO profile_frames_private.xp_events(user_id,kind,source,xp) VALUES (_user_id,_kind,_source,granted)
    ON CONFLICT DO NOTHING;
  IF FOUND THEN
    INSERT INTO profile_frames_private.progress AS p(user_id,xp,last_activity_at) VALUES (_user_id,granted,now())
    ON CONFLICT(user_id) DO UPDATE SET xp = p.xp + excluded.xp, last_activity_at = now();
  END IF;
END;
$$;
REVOKE ALL ON FUNCTION profile_frames_private.award(uuid,text,text,integer) FROM PUBLIC, anon, authenticated;

CREATE FUNCTION public.app_activity()
RETURNS boolean LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE me uuid := auth.uid();
BEGIN
  IF NOT public.account_is_active(me) THEN RAISE EXCEPTION 'Active account required' USING ERRCODE = '42501'; END IF;
  UPDATE public.profiles SET last_seen_at = now() WHERE id = me;
  PERFORM pg_advisory_xact_lock(hashtextextended('xp:' || me::text, 0));
  INSERT INTO profile_frames_private.progress AS p(user_id,last_activity_at) VALUES (me, now())
    ON CONFLICT(user_id) DO UPDATE SET last_activity_at = now();
  PERFORM profile_frames_private.award(me, 'login', (now() AT TIME ZONE 'UTC')::date::text, 10);
  RETURN true;
END;
$$;

CREATE FUNCTION profile_frames_private.award_interaction()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE actor uuid; source_id text; amount integer; owner_id uuid;
BEGIN
  IF TG_TABLE_NAME = 'user_follows' THEN
    actor := NEW.follower_id; source_id := NEW.following_id::text; amount := 3;
  ELSIF TG_TABLE_NAME = 'messages' THEN
    actor := NEW.sender_id; source_id := NEW.id::text; amount := 2;
  ELSIF TG_TABLE_NAME = 'video_view_events' THEN
    actor := NEW.user_id; source_id := NEW.video_id::text || ':' || (now() AT TIME ZONE 'UTC')::date::text; amount := 2;
    SELECT user_id INTO owner_id FROM public.social_videos WHERE id = NEW.video_id;
    IF actor = owner_id THEN RETURN NEW; END IF;
  ELSIF TG_TABLE_NAME IN ('video_likes','video_comment_likes','message_likes') THEN
    actor := NEW.user_id; amount := 3;
    IF TG_TABLE_NAME = 'video_likes' THEN
      source_id := NEW.video_id::text; SELECT user_id INTO owner_id FROM public.social_videos WHERE id = NEW.video_id;
    ELSIF TG_TABLE_NAME = 'video_comment_likes' THEN
      source_id := NEW.comment_id::text; SELECT user_id INTO owner_id FROM public.video_comments WHERE id = NEW.comment_id;
    ELSE source_id := NEW.message_id::text; SELECT sender_id INTO owner_id FROM public.messages WHERE id = NEW.message_id; END IF;
    IF actor = owner_id THEN RETURN NEW; END IF;
  ELSE actor := NEW.user_id; source_id := NEW.id::text; amount := CASE WHEN TG_TABLE_NAME = 'social_videos' THEN 15 ELSE 5 END;
  END IF;
  IF actor IS NOT NULL THEN PERFORM profile_frames_private.award(actor,TG_TABLE_NAME,source_id,amount); END IF;
  RETURN NEW;
END;
$$;
REVOKE ALL ON FUNCTION profile_frames_private.award_interaction() FROM PUBLIC, anon, authenticated;
DO $$ DECLARE t text; BEGIN
  FOREACH t IN ARRAY ARRAY['user_follows','messages','video_view_events','video_likes','video_comment_likes',
    'message_likes','social_videos','video_comments','product_comments'] LOOP
    EXECUTE format('CREATE TRIGGER award_profile_xp AFTER INSERT ON public.%I FOR EACH ROW EXECUTE FUNCTION profile_frames_private.award_interaction()', t);
  END LOOP;
END $$;

CREATE OR REPLACE FUNCTION profile_frames_private.current_level(_user_id uuid)
RETURNS integer LANGUAGE sql STABLE SECURITY DEFINER SET search_path = '' AS $$
  SELECT CASE WHEN public.has_role(_user_id, 'admin'::public.app_role) THEN 4
    ELSE CASE WHEN coalesce((SELECT xp FROM profile_frames_private.progress WHERE user_id = _user_id),0) >= 1500 THEN 4
      WHEN coalesce((SELECT xp FROM profile_frames_private.progress WHERE user_id = _user_id),0) >= 500 THEN 3
      WHEN coalesce((SELECT xp FROM profile_frames_private.progress WHERE user_id = _user_id),0) >= 100 THEN 2 ELSE 1 END END;
$$;
REVOKE ALL ON FUNCTION profile_frames_private.current_level(uuid) FROM PUBLIC, anon, authenticated;

-- Replace the provisional subscription rule and preserve existing selections.
DROP FUNCTION IF EXISTS public.profile_frames_get(uuid[]);
DROP FUNCTION IF EXISTS public.profile_frame_select(text);
DROP FUNCTION IF EXISTS profile_frames_private.select_frame(text);
DROP FUNCTION IF EXISTS profile_frames_private.read_frames(uuid[]);
CREATE FUNCTION profile_frames_private.read_frames(_user_ids uuid[])
RETURNS TABLE(user_id uuid, level integer, selected_frame_id text, xp bigint, next_level_xp bigint, benefits_active boolean)
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = '' AS $$
BEGIN
  IF coalesce(cardinality(_user_ids),0) > 100 THEN RAISE EXCEPTION 'Too many profiles' USING ERRCODE = '22023'; END IF;
  RETURN QUERY SELECT p.id, earned.level,
    CASE WHEN earned.active AND c.minimum_level <= earned.level THEN s.selected_frame_id ELSE NULL END,
    coalesce(x.xp,0), CASE earned.level WHEN 1 THEN 100::bigint WHEN 2 THEN 500::bigint WHEN 3 THEN 1500::bigint ELSE NULL END,
    earned.active
  FROM public.profiles_public p
    JOIN public.profiles account ON account.id = p.id
    LEFT JOIN profile_frames_private.progress x ON x.user_id = p.id
    LEFT JOIN profile_frames_private.selections s ON s.user_id = p.id
    LEFT JOIN profile_frames_private.catalog c ON c.id = s.selected_frame_id
    CROSS JOIN LATERAL (SELECT profile_frames_private.current_level(p.id) AS level,
      public.has_role(p.id, 'admin'::public.app_role) OR coalesce(x.last_activity_at, account.created_at) > now() - interval '4 days' AS active) earned
  WHERE p.id = ANY(_user_ids);
END;
$$;
CREATE FUNCTION profile_frames_private.select_frame(_frame_id text)
RETURNS TABLE(user_id uuid, level integer, selected_frame_id text, xp bigint, next_level_xp bigint, benefits_active boolean)
LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE me uuid := auth.uid(); needed integer;
BEGIN
  IF NOT public.account_is_active(me) THEN RAISE EXCEPTION 'Active account required' USING ERRCODE = '42501'; END IF;
  -- Returning to the app restores benefits while retaining XP and the old choice.
  PERFORM public.app_activity();
  IF _frame_id IS NOT NULL THEN
    SELECT minimum_level INTO needed FROM profile_frames_private.catalog WHERE id = _frame_id;
    IF needed IS NULL THEN RAISE EXCEPTION 'Unknown frame' USING ERRCODE = '22023'; END IF;
    IF needed > profile_frames_private.current_level(me) THEN RAISE EXCEPTION 'Frame locked' USING ERRCODE = '42501'; END IF;
  END IF;
  INSERT INTO profile_frames_private.selections AS s(user_id,selected_frame_id) VALUES (me,_frame_id)
    ON CONFLICT ON CONSTRAINT selections_pkey DO UPDATE SET selected_frame_id = excluded.selected_frame_id, updated_at = now();
  RETURN QUERY SELECT * FROM profile_frames_private.read_frames(ARRAY[me]);
END;
$$;
REVOKE ALL ON FUNCTION profile_frames_private.read_frames(uuid[]), profile_frames_private.select_frame(text) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION profile_frames_private.read_frames(uuid[]) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION profile_frames_private.select_frame(text) TO authenticated;
CREATE FUNCTION public.profile_frames_get(_user_ids uuid[])
RETURNS TABLE(user_id uuid, level integer, selected_frame_id text, xp bigint, next_level_xp bigint, benefits_active boolean)
LANGUAGE sql STABLE SECURITY INVOKER SET search_path = '' AS $$ SELECT * FROM profile_frames_private.read_frames(_user_ids); $$;
CREATE FUNCTION public.profile_frame_select(_frame_id text)
RETURNS TABLE(user_id uuid, level integer, selected_frame_id text, xp bigint, next_level_xp bigint, benefits_active boolean)
LANGUAGE sql SECURITY INVOKER SET search_path = '' AS $$ SELECT * FROM profile_frames_private.select_frame(_frame_id); $$;
REVOKE ALL ON FUNCTION public.app_activity(), public.profile_frames_get(uuid[]), public.profile_frame_select(text) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.app_activity(), public.profile_frame_select(text) TO authenticated;
GRANT EXECUTE ON FUNCTION public.profile_frames_get(uuid[]) TO anon, authenticated;
NOTIFY pgrst, 'reload schema';
COMMIT;
