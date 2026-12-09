-- REVIEW ONLY: isolated database test, not an activation or production migration.
-- Requires the base social_videos table and prepare_secondary_moderation_pilot.sql. No triggers, scheduler, notification or label writes.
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
  inference_started boolean NOT NULL DEFAULT false,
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
CREATE UNIQUE INDEX secondary_ai_one_active_video ON public.secondary_ai_review_jobs(video_id) WHERE status='processing';
CREATE INDEX secondary_ai_jobs_claim ON public.secondary_ai_review_jobs(priority DESC,next_attempt_at,created_at)
  WHERE status IN ('pending','processing');

-- The trusted producer inserts only after evaluating material evidence and verifying the asset.
-- Identical evidence must reuse evidence_revision. Never accept a revision from the app.
-- One claimant at a time per row, with a bounded lease. An abandoned attempt is not an approval.
CREATE FUNCTION public.claim_secondary_ai_review_job()
RETURNS SETOF public.secondary_ai_review_jobs
LANGUAGE plpgsql SECURITY INVOKER SET search_path = '' AS $$
BEGIN
  PERFORM pg_advisory_xact_lock(hashtextextended('secondary-ai-claim',0));
  UPDATE public.secondary_ai_review_jobs SET status='manual_review',lease_id=NULL,lease_until=NULL,updated_at=now()
    WHERE status='processing' AND lease_until <= now() AND (attempts >= 3 OR inference_started);
  UPDATE public.secondary_ai_review_jobs SET status='pending',lease_id=NULL,lease_until=NULL,updated_at=now()
    WHERE status='processing' AND lease_until<=now() AND NOT inference_started AND attempts<3;
  RETURN QUERY WITH picked AS (
    SELECT j.id FROM public.secondary_ai_review_jobs j
    WHERE j.attempts < 3 AND j.status='pending' AND j.next_attempt_at<=now()
      AND NOT EXISTS (SELECT 1 FROM public.secondary_ai_review_jobs active WHERE active.video_id=j.video_id AND active.status='processing')
    ORDER BY j.priority DESC,j.next_attempt_at,j.created_at,j.id
    LIMIT 1 FOR UPDATE SKIP LOCKED
  )
  UPDATE public.secondary_ai_review_jobs j SET status='processing',attempts=j.attempts+1,
    lease_id=gen_random_uuid(),lease_until=now()+interval '10 minutes',updated_at=now()
  FROM picked WHERE j.id=picked.id RETURNING j.*;
END $$;

-- Lease verification and reservation are one transaction; a crash after this
-- point cannot automatically replay an inference. The key is derived in SQL.
CREATE FUNCTION public.reserve_secondary_ai_job_frame(p_id uuid,p_lease uuid,p_index integer)
RETURNS text LANGUAGE plpgsql SECURITY INVOKER SET search_path = '' AS $$
DECLARE
  j public.secondary_ai_review_jobs%ROWTYPE;
  d date := (now() AT TIME ZONE 'UTC')::date;
  k text;
  spent bigint;
BEGIN
  SELECT * INTO j FROM public.secondary_ai_review_jobs WHERE id=p_id
    AND lease_id=p_lease AND status='processing' AND lease_until>now() FOR UPDATE;
  IF NOT FOUND THEN RETURN 'stale'; END IF;
  IF p_index IS NULL OR p_index<0 OR p_index>=j.frame_count THEN RETURN 'invalid'; END IF;
  k := concat_ws(':',j.policy_version,j.video_id,j.asset_sha256,j.evidence_revision,p_index,j.frame_count);
  PERFORM pg_advisory_xact_lock(hashtextextended('secondary-ai-budget:' || d::text,0));
  IF EXISTS (SELECT 1 FROM public.secondary_ai_budget_reservations WHERE request_key=k) THEN RETURN 'duplicate'; END IF;
  SELECT coalesce(sum(reserved_neurons),0) INTO spent FROM public.secondary_ai_budget_reservations WHERE utc_day=d;
  IF spent+25>8000 THEN RETURN 'quota'; END IF;
  INSERT INTO public.secondary_ai_budget_reservations(request_key,utc_day,reserved_neurons)
    VALUES (k,d,25) ON CONFLICT DO NOTHING;
  IF NOT FOUND THEN RETURN 'duplicate'; END IF;
  UPDATE public.secondary_ai_review_jobs SET inference_started=true,updated_at=now() WHERE id=j.id;
  RETURN 'reserved';
END $$;
REVOKE ALL ON FUNCTION public.reserve_secondary_ai_job_frame(uuid,uuid,integer) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.reserve_secondary_ai_job_frame(uuid,uuid,integer) TO service_role;

-- Only the current unexpired lease can finish. Candidate is advisory; no enforcement.
-- Automatic retries are only for failures BEFORE any inference reservation/request.
-- Partial inference or an ambiguous outcome goes to manual review, not automatic replay.
CREATE FUNCTION public.finish_secondary_ai_review_job(p_id uuid,p_lease uuid,p_outcome text,p_candidate jsonb DEFAULT NULL)
RETURNS boolean LANGUAGE plpgsql SECURITY INVOKER SET search_path = '' AS $$
BEGIN
  IF p_outcome IS NULL OR p_outcome NOT IN ('candidate','retry_before_inference','defer_budget','manual_review') THEN RETURN false; END IF;
  IF p_outcome='candidate' THEN
    IF p_candidate IS NULL OR jsonb_typeof(p_candidate)<>'object' OR octet_length(p_candidate::text)>16384 THEN RETURN false; END IF;
  ELSIF p_candidate IS NOT NULL THEN RETURN false;
  END IF;
  UPDATE public.secondary_ai_review_jobs SET
    status=CASE WHEN p_outcome='defer_budget' THEN 'pending' WHEN p_outcome='retry_before_inference' THEN
      CASE WHEN attempts<3 THEN 'pending' ELSE 'manual_review' END ELSE p_outcome END,
    attempts=CASE WHEN p_outcome='defer_budget' THEN greatest(0,attempts-1) ELSE attempts END,
    candidate=p_candidate, lease_id=NULL,lease_until=NULL,
    next_attempt_at=CASE WHEN p_outcome='defer_budget' THEN ((date_trunc('day',now() AT TIME ZONE 'UTC')+interval '1 day') AT TIME ZONE 'UTC') WHEN p_outcome='retry_before_inference' THEN now()+interval '5 minutes'*attempts ELSE next_attempt_at END,
    updated_at=now()
  WHERE id=p_id AND lease_id=p_lease AND status='processing' AND lease_until>now()
    AND (p_outcome NOT IN ('retry_before_inference','defer_budget') OR NOT inference_started)
    AND (p_outcome<>'candidate' OR inference_started);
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
-- 4. An expired lease with any reservation becomes manual_review; it is never automatically replayed.
-- 5. Validate concurrent claim, stale completion, retries, role denial, deletion, and rollback.
-- 6. Schedule only once the database, extractor, and runtime are confirmed. No automatic publish.
