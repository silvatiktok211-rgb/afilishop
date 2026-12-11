-- Prepared for manual review and staging; DO NOT apply automatically.
-- Shared web/native guard: no model calls, no player changes.
BEGIN;

CREATE TABLE IF NOT EXISTS public.live_chat_controls (
    live_id uuid PRIMARY KEY REFERENCES public.lives(id) ON DELETE CASCADE,
    comments_enabled boolean NOT NULL DEFAULT true,
    blocked_keywords text[] NOT NULL DEFAULT '{}',
    slow_seconds integer NOT NULL DEFAULT 1 CHECK (slow_seconds BETWEEN 1 AND 60),
    CHECK (cardinality(blocked_keywords) <= 500),
    CHECK (length(array_to_string(blocked_keywords, '')) <= 15000)
);
CREATE TABLE IF NOT EXISTS public.live_chat_mutes (
    live_id uuid NOT NULL REFERENCES public.lives(id) ON DELETE CASCADE,
    user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    muted_until timestamptz NOT NULL,
    PRIMARY KEY (live_id,user_id)
);
ALTER TABLE public.live_chat_controls ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.live_chat_mutes ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.live_chat_controls, public.live_chat_mutes FROM PUBLIC, anon, authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.live_chat_controls, public.live_chat_mutes TO authenticated;
DROP POLICY IF EXISTS af_host_chat_controls ON public.live_chat_controls;
CREATE POLICY af_host_chat_controls ON public.live_chat_controls FOR ALL TO authenticated
USING (EXISTS (SELECT 1 FROM public.lives l WHERE l.id=live_id AND l.is_live AND
    (l.host_id=(SELECT auth.uid()) OR public.has_role((SELECT auth.uid()),'admin'))))
WITH CHECK (EXISTS (SELECT 1 FROM public.lives l WHERE l.id=live_id AND l.is_live AND
    (l.host_id=(SELECT auth.uid()) OR public.has_role((SELECT auth.uid()),'admin'))));
DROP POLICY IF EXISTS af_host_chat_mutes ON public.live_chat_mutes;
CREATE POLICY af_host_chat_mutes ON public.live_chat_mutes FOR ALL TO authenticated
USING (EXISTS (SELECT 1 FROM public.lives l WHERE l.id=live_id AND l.is_live AND
    (l.host_id=(SELECT auth.uid()) OR public.has_role((SELECT auth.uid()),'admin'))))
WITH CHECK (EXISTS (SELECT 1 FROM public.lives l WHERE l.id=live_id AND l.is_live AND
    (l.host_id=(SELECT auth.uid()) OR public.has_role((SELECT auth.uid()),'admin'))));
DROP POLICY IF EXISTS af_own_chat_mute ON public.live_chat_mutes;
CREATE POLICY af_own_chat_mute ON public.live_chat_mutes FOR SELECT TO authenticated
USING (user_id=(SELECT auth.uid()));

-- Per-room / per-sender lock, not a room-wide write bottleneck. Deleted with live.
CREATE TABLE IF NOT EXISTS private.af_live_chat_rate (
    live_id uuid NOT NULL REFERENCES public.lives(id) ON DELETE CASCADE,
    user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    sent_at timestamptz[] NOT NULL DEFAULT '{}',
    last_at timestamptz,
    last_hash text,
    PRIMARY KEY (live_id,user_id)
);
ALTER TABLE private.af_live_chat_rate ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON private.af_live_chat_rate FROM PUBLIC, anon, authenticated;

CREATE OR REPLACE FUNCTION private.af_guard_live_chat()
RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog
AS $$
DECLARE
    caller uuid := auth.uid();
    at_time timestamptz;
    normalized text;
    msg_hash text;
    recent timestamptz[];
    last_sent timestamptz;
    previous_hash text;
    controls public.live_chat_controls%ROWTYPE;
BEGIN
    IF caller IS NULL OR NEW.user_id IS DISTINCT FROM caller THEN
        RAISE EXCEPTION 'live_chat_auth_required' USING ERRCODE='42501';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.lives l WHERE l.id=NEW.live_id AND l.is_live
                   AND l.started_at > clock_timestamp()-interval '4 hours') THEN
        RAISE EXCEPTION 'live_chat_room_closed' USING ERRCODE='42501';
    END IF;
    -- Retry with the same message ID and payload still gets the existing PK
    -- conflict; Android's existing readback handles that case without duplicates.
    IF EXISTS (SELECT 1 FROM public.live_chat_messages m WHERE m.id=NEW.id
        AND m.user_id=caller AND m.live_id=NEW.live_id AND m.message=NEW.message) THEN
        RETURN NEW;
    END IF;
    normalized := btrim(regexp_replace(private.normalize_social_text(NEW.message),'[[:space:]]+',' ','g'));
    IF normalized='' OR char_length(NEW.message)>300 THEN
        RAISE EXCEPTION 'live_chat_invalid_message' USING ERRCODE='22023';
    END IF;
    SELECT * INTO controls FROM public.live_chat_controls WHERE live_id=NEW.live_id;
    IF controls.comments_enabled IS FALSE THEN
        RAISE EXCEPTION 'live_chat_disabled' USING ERRCODE='42501';
    END IF;
    IF EXISTS (SELECT 1 FROM public.live_chat_mutes WHERE live_id=NEW.live_id
        AND user_id=caller AND muted_until>clock_timestamp()) THEN
        RAISE EXCEPTION 'live_chat_muted' USING ERRCODE='42501';
    END IF;
    IF EXISTS (SELECT 1 FROM unnest(coalesce(controls.blocked_keywords,'{}'::text[])) AS k(word)
        WHERE length(btrim(k.word)) BETWEEN 1 AND 30
        AND strpos(normalized,private.normalize_social_text(btrim(k.word)))>0
        AND private.normalize_social_text(btrim(k.word)) <> '') THEN
        RAISE EXCEPTION 'live_chat_keyword_blocked' USING ERRCODE='42501';
    END IF;
    INSERT INTO private.af_live_chat_rate(live_id,user_id) VALUES (NEW.live_id,caller)
        ON CONFLICT DO NOTHING;
    SELECT r.sent_at,r.last_at,r.last_hash INTO recent,last_sent,previous_hash
        FROM private.af_live_chat_rate r WHERE r.live_id=NEW.live_id AND r.user_id=caller FOR UPDATE;
    at_time := clock_timestamp();
    SELECT coalesce(array_agg(t ORDER BY t),'{}'::timestamptz[]) INTO recent
        FROM unnest(recent) AS times(t) WHERE t>at_time-interval '10 seconds';
    msg_hash := md5(normalized);
    IF cardinality(recent)>=5 OR (last_sent IS NOT NULL AND
        last_sent>at_time-make_interval(secs=>coalesce(controls.slow_seconds,1))) THEN
        RAISE EXCEPTION 'live_chat_slow_down' USING ERRCODE='P0001';
    END IF;
    IF previous_hash=msg_hash AND last_sent>at_time-interval '15 seconds' THEN
        RAISE EXCEPTION 'live_chat_duplicate' USING ERRCODE='P0001';
    END IF;
    UPDATE private.af_live_chat_rate SET sent_at=array_append(recent,at_time),
        last_at=at_time,last_hash=msg_hash WHERE live_id=NEW.live_id AND user_id=caller;
    NEW.created_at:=at_time;
    RETURN NEW;
END;
$$;
REVOKE ALL ON FUNCTION private.af_guard_live_chat() FROM PUBLIC, anon, authenticated;
DROP TRIGGER IF EXISTS af_live_chat_guard ON public.live_chat_messages;
CREATE TRIGGER af_live_chat_guard BEFORE INSERT ON public.live_chat_messages
FOR EACH ROW EXECUTE FUNCTION private.af_guard_live_chat();
COMMIT;

-- Existing age_guard_write remains installed. No client-side bypass.
-- Validate in staging with real authenticated users: 300-character check,
-- per-user concurrency, duplicate UUID retry, closed room, muted user,
-- keyword rejection, own-vs-other-room control RLS, and 5/10s burst.
-- Host controls are database primitives only until native/web management UI is connected.
-- Does not provide AI moderation, removal fanout, delegated moderators or viewer bans.
