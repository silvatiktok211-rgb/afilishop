-- REVIEW ONLY. Not a migration, not installed, and not an activation script.
-- Run only in an isolated copy after checking current Lovable schema and grants.
-- Never write to the separate R2 bridge project.
BEGIN;
CREATE TABLE public.video_safety_labels (
  video_id uuid PRIMARY KEY REFERENCES public.social_videos(id) ON DELETE CASCADE,
  source_url text NOT NULL,
  labels text[] NOT NULL DEFAULT '{}',
  updated_at timestamptz NOT NULL DEFAULT now(),
  CHECK (labels <@ ARRAY['ai_generated','sensitive_conflict','dangerous_activity','age_18']::text[]),
  CHECK (cardinality(labels) <= 4)
);
ALTER TABLE public.video_safety_labels ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.video_safety_labels FROM PUBLIC, anon, authenticated;
GRANT SELECT (video_id, labels) ON public.video_safety_labels TO anon, authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.video_safety_labels TO service_role;
CREATE POLICY video_safety_labels_visible_video ON public.video_safety_labels
  FOR SELECT TO anon, authenticated USING (
    EXISTS (SELECT 1 FROM public.social_videos v
      WHERE v.id = video_safety_labels.video_id AND v.is_active
      AND v.video_url = video_safety_labels.source_url)
  );
-- Evidence, candidate decisions and reservations are never exposed to users.
CREATE TABLE public.secondary_ai_budget_reservations (
  request_key text PRIMARY KEY CHECK (length(request_key) BETWEEN 1 AND 250),
  utc_day date NOT NULL,
  reserved_neurons integer NOT NULL CHECK (reserved_neurons = 25),
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX secondary_ai_budget_day ON public.secondary_ai_budget_reservations(utc_day);
ALTER TABLE public.secondary_ai_budget_reservations ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.secondary_ai_budget_reservations FROM PUBLIC, anon, authenticated;
GRANT SELECT, INSERT ON public.secondary_ai_budget_reservations TO service_role;
CREATE FUNCTION public.reserve_secondary_ai_frame(p_request_key text)
RETURNS boolean LANGUAGE plpgsql SECURITY INVOKER SET search_path = '' AS $$
DECLARE
  d date := (now() AT TIME ZONE 'UTC')::date;
  spent bigint;
BEGIN
  IF p_request_key IS NULL OR length(p_request_key) NOT BETWEEN 1 AND 250 THEN RETURN false; END IF;
  PERFORM pg_advisory_xact_lock(hashtextextended('secondary-ai-budget:' || d::text,0));
  IF EXISTS (SELECT 1 FROM public.secondary_ai_budget_reservations WHERE request_key = p_request_key) THEN RETURN false; END IF;
  SELECT coalesce(sum(reserved_neurons),0) INTO spent FROM public.secondary_ai_budget_reservations WHERE utc_day = d;
  IF spent + 25 > 8000 THEN RETURN false; END IF;
  INSERT INTO public.secondary_ai_budget_reservations(request_key,utc_day,reserved_neurons)
    VALUES (p_request_key,d,25) ON CONFLICT DO NOTHING;
  RETURN FOUND;
END $$;
REVOKE ALL ON FUNCTION public.reserve_secondary_ai_frame(text) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.reserve_secondary_ai_frame(text) TO service_role;
CREATE TABLE public.secondary_ai_candidates (
  video_id uuid NOT NULL REFERENCES public.social_videos(id) ON DELETE CASCADE,
  asset_sha256 text NOT NULL CHECK (asset_sha256 ~ '^[a-f0-9]{64}$'),
  policy_version text NOT NULL,
  candidate jsonb NOT NULL CHECK (jsonb_typeof(candidate) = 'object'),
  created_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY(video_id,asset_sha256,policy_version)
);
ALTER TABLE public.secondary_ai_candidates ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.secondary_ai_candidates FROM PUBLIC, anon, authenticated;
GRANT SELECT, INSERT, UPDATE ON public.secondary_ai_candidates TO service_role;
-- A confirmed notification and this key must be inserted in the same transaction.
-- Until enum values, push dispatch and authoritative age enforcement have been
-- validated on the correct backend, do not publish any candidate or send events.
CREATE TABLE public.secondary_ai_notification_receipts (
  event_key text PRIMARY KEY CHECK (length(event_key) BETWEEN 1 AND 250),
  video_id uuid NOT NULL REFERENCES public.social_videos(id) ON DELETE CASCADE,
  notification_id uuid NOT NULL UNIQUE REFERENCES public.notifications(id) ON DELETE CASCADE,
  created_at timestamptz NOT NULL DEFAULT now()
);
ALTER TABLE public.secondary_ai_notification_receipts ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.secondary_ai_notification_receipts FROM PUBLIC, anon, authenticated;
GRANT SELECT, INSERT ON public.secondary_ai_notification_receipts TO service_role;
COMMIT;
-- Required before enabling: immutable media bytes / trusted extraction, exact age
-- gate on all reads/playback, notification enum/dispatch compatibility, review
-- authorization, transactional publication and push idempotency, test quota usage.
-- No cron, triggers, new write policy, automatic label, or production activation.
