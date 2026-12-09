-- REVIEW ONLY: isolated database test, not an activation or production migration.
-- Requires the base social_videos table. No triggers, scheduler, notification or label writes.
BEGIN;
CREATE TABLE public.secondary_ai_review_jobs (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  video_id uuid NOT NULL REFERENCES public.social_videos(id) ON DELETE CASCADE,
  asset_sha256 text NOT NULL CHECK (asset_sha256 ~ '^[a-f0-9]{64}$'),
  policy_version text NOT NULL CHECK (length(policy_version) BETWEEN 1 AND 50),
  evidence_revision uuid NOT NULL,
  priority smallint NOT NULL CHECK (priority IN (1,2)),
  frame_count smallint NOT NULL CHECK (frame_count IN (3,5)),
  status text NOT NULL DEFAULT 'pending' CHECK (status IN ('pending','processing','candidate','manual_review')),
  attempts integer NOT NULL DEFAULT 0 CHECK (attempts BETWEEN 0 AND 3),
  next_attempt_at timestamptz NOT NULL DEFAULT now(),
  lease_id uuid,
  lease_until timestamptz,
  candidate jsonb CHECK (candidate IS NULL OR jsonb_typeof(candidate) = 'object'),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (video_id,asset_sha256,policy_version,evidence_revision),
  CHECK ((status = 'processing') = (lease_id IS NOT NULL AND lease_until IS NOT NULL)),
  CHECK ((status = 'candidate') = (candidate IS NOT NULL))
);
ALTER TABLE public.secondary_ai_review_jobs ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.secondary_ai_review_jobs FROM PUBLIC, anon, authenticated;
GRANT SELECT, INSERT, UPDATE ON public.secondary_ai_review_jobs TO service_role;
CREATE INDEX secondary_ai_jobs_claim ON public.secondary_ai_review_jobs(priority DESC,next_attempt_at,created_at)
  WHERE status IN ('pending','processing');

-- The trusted producer inserts only after evaluating material evidence and verifying the asset.
-- Identical evidence must reuse evidence_revision. Never accept a revision from the app.
-- One claimant at a time per row, with a bounded lease. An abandoned attempt is not an approval.
CREATE FUNCTION public.claim_secondary_ai_review_job()
RETURNS SETOF public.secondary_ai_review_jobs
LANGUAGE plpgsql SECURITY INVOKER SET search_path = '' AS $$
BEGIN
  UPDATE public.secondary_ai_review_jobs SET status='manual_review',lease_id=NULL,lease_until=NULL,updated_at=now()
    WHERE status='processing' AND lease_until <= now() AND attempts >= 3;
  RETURN QUERY WITH picked AS (
    SELECT j.id FROM public.secondary_ai_review_jobs j
    WHERE j.attempts < 3 AND (
      (j.status='pending' AND j.next_attempt_at<=now()) OR
      (j.status='processing' AND j.lease_until<=now()))
    ORDER BY j.priority DESC,j.next_attempt_at,j.created_at,j.id
    LIMIT 1 FOR UPDATE SKIP LOCKED
  )
  UPDATE public.secondary_ai_review_jobs j SET status='processing',attempts=j.attempts+1,
    lease_id=gen_random_uuid(),lease_until=now()+interval '10 minutes',updated_at=now()
  FROM picked WHERE j.id=picked.id RETURNING j.*;
END $$;

-- Only the current unexpired lease can finish. Candidate is advisory; no enforcement.
-- Automatic retries are only for failures BEFORE any inference reservation/request.
-- Partial inference or an ambiguous outcome goes to manual review, not automatic replay.
CREATE FUNCTION public.finish_secondary_ai_review_job(p_id uuid,p_lease uuid,p_outcome text,p_candidate jsonb DEFAULT NULL)
RETURNS boolean LANGUAGE plpgsql SECURITY INVOKER SET search_path = '' AS $$
BEGIN
  IF p_outcome IS NULL OR p_outcome NOT IN ('candidate','retry_before_inference','manual_review') THEN RETURN false; END IF;
  IF p_outcome='candidate' THEN
    IF p_candidate IS NULL OR jsonb_typeof(p_candidate)<>'object' OR octet_length(p_candidate::text)>16384 THEN RETURN false; END IF;
  ELSIF p_candidate IS NOT NULL THEN RETURN false;
  END IF;
  UPDATE public.secondary_ai_review_jobs SET
    status=CASE WHEN p_outcome='retry_before_inference' THEN
      CASE WHEN attempts<3 THEN 'pending' ELSE 'manual_review' END ELSE p_outcome END,
    candidate=p_candidate, lease_id=NULL,lease_until=NULL,
    next_attempt_at=CASE WHEN p_outcome='retry_before_inference' THEN now()+interval '5 minutes'*attempts ELSE next_attempt_at END,
    updated_at=now()
  WHERE id=p_id AND lease_id=p_lease AND status='processing' AND lease_until>now();
  RETURN FOUND;
END $$;
REVOKE ALL ON FUNCTION public.claim_secondary_ai_review_job() FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public.finish_secondary_ai_review_job(uuid,uuid,text,jsonb) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.claim_secondary_ai_review_job() TO service_role;
GRANT EXECUTE ON FUNCTION public.finish_secondary_ai_review_job(uuid,uuid,text,jsonb) TO service_role;
COMMIT;
-- Required before activation:
-- 1. Bind evidence revisions to authoritative events and deduplicate against prior candidates.
-- 2. Wire the existing durable quota reservations into each frame request.
-- 3. Verify actual asset bytes and production FFmpeg/runtime support; sandbox presence is not proof.
-- 4. After lease expiry, consult persisted request reservations; do not repeat spent frames.
-- 5. Validate concurrent claim, stale completion, retries, role denial, deletion, and rollback.
-- 6. Schedule only once the database, extractor, and runtime are confirmed. No automatic publish.
