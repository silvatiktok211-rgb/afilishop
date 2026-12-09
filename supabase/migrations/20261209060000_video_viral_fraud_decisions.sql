BEGIN;

-- A risk score is advisory only. No automated decision is made from it.
CREATE TABLE IF NOT EXISTS private.video_viral_fraud_decisions (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  video_id uuid NOT NULL REFERENCES public.social_videos(id) ON DELETE CASCADE,
  period_start timestamptz NOT NULL,
  period_end timestamptz NOT NULL,
  reason text NOT NULL CHECK (reason IN ('automation','coordinated_manipulation','invalid_playback','other_confirmed')),
  evidence_ref text NOT NULL CHECK (length(btrim(evidence_ref)) BETWEEN 8 AND 200),
  confirmed_at timestamptz NOT NULL DEFAULT now(),
  revoked_at timestamptz,
  CHECK (period_start < period_end AND period_end <= confirmed_at),
  CHECK (revoked_at IS NULL OR revoked_at >= confirmed_at)
);
ALTER TABLE private.video_viral_fraud_decisions ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON private.video_viral_fraud_decisions FROM PUBLIC, anon, authenticated, service_role;
CREATE INDEX IF NOT EXISTS af_viral_fraud_pair_idx
  ON private.video_viral_fraud_decisions(user_id,video_id,period_end)
  WHERE revoked_at IS NULL;
COMMIT;
