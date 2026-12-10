-- Auditable human decisions on advisory AI review jobs.
-- No changes to the secondary AI worker or automatic moderation/enforcement.
CREATE TABLE IF NOT EXISTS public.admin_video_review_decisions (
  job_id uuid PRIMARY KEY REFERENCES public.secondary_ai_review_jobs(id) ON DELETE CASCADE,
  video_id uuid NOT NULL REFERENCES public.social_videos(id) ON DELETE CASCADE,
  reviewer_id uuid NOT NULL REFERENCES auth.users(id),
  asset_sha256 text NOT NULL CHECK (asset_sha256 ~ '^[a-f0-9]{64}$'),
  decision text NOT NULL CHECK (decision IN ('approved', 'rejected', 'needs_more_info')),
  -- Human visual assessment ONLY: not automatically verified AI provenance.
  ai_origin_assessment text NOT NULL CHECK (ai_origin_assessment IN ('suspected_ai', 'no_indication', 'unknown')),
  reason text NOT NULL CHECK (length(btrim(reason)) BETWEEN 3 AND 500),
  reviewed_at timestamptz NOT NULL DEFAULT now()
);

ALTER TABLE public.admin_video_review_decisions ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.admin_video_review_decisions FROM PUBLIC, anon, authenticated;
GRANT SELECT ON public.admin_video_review_decisions TO authenticated;

DROP POLICY IF EXISTS admin_video_review_select ON public.admin_video_review_decisions;
CREATE POLICY admin_video_review_select ON public.admin_video_review_decisions
  FOR SELECT TO authenticated
  USING (public.has_role(auth.uid(), 'admin'::public.app_role) AND public.account_is_active(auth.uid()));

CREATE INDEX IF NOT EXISTS admin_video_review_decisions_video_id_idx
  ON public.admin_video_review_decisions(video_id, reviewed_at DESC);

-- All writes are performed atomically by an authenticated admin through this
-- security-definer RPC. Service-role writes from browser code are forbidden.
CREATE OR REPLACE FUNCTION public.admin_decide_secondary_video(
  _job_id uuid,
  _decision text,
  _ai_origin_assessment text,
  _reason text
) RETURNS boolean
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path TO ''
AS $$
DECLARE
  reviewer uuid := auth.uid();
  j public.secondary_ai_review_jobs%ROWTYPE;
  v public.social_videos%ROWTYPE;
  existing_review text;
BEGIN
  IF reviewer IS NULL
    OR NOT public.has_role(reviewer, 'admin'::public.app_role)
    OR NOT public.account_is_active(reviewer) THEN
    RAISE EXCEPTION 'Administrator required' USING ERRCODE = '42501';
  END IF;
  IF _decision NOT IN ('approved','rejected','needs_more_info')
    OR _ai_origin_assessment NOT IN ('suspected_ai','no_indication','unknown')
    OR _reason IS NULL OR length(btrim(_reason)) NOT BETWEEN 3 AND 500 THEN
    RAISE EXCEPTION 'Invalid review' USING ERRCODE = '22023';
  END IF;

  SELECT * INTO j FROM public.secondary_ai_review_jobs
    WHERE id = _job_id FOR UPDATE;
  IF NOT FOUND OR j.status <> 'candidate' OR j.candidate IS NULL THEN
    RAISE EXCEPTION 'No candidate ready for review' USING ERRCODE = '22023';
  END IF;
  SELECT decision INTO existing_review
    FROM public.admin_video_review_decisions
    WHERE job_id = _job_id FOR UPDATE;
  IF FOUND AND existing_review <> 'needs_more_info' THEN
    RAISE EXCEPTION 'This review has already been finalized' USING ERRCODE = '23505';
  END IF;
  IF existing_review = 'needs_more_info' AND _decision = 'needs_more_info' THEN
    RAISE EXCEPTION 'Review already awaiting investigation' USING ERRCODE = '23505';
  END IF;

  SELECT * INTO v FROM public.social_videos WHERE id = j.video_id FOR UPDATE;
  IF NOT FOUND THEN
    RAISE EXCEPTION 'Video not found' USING ERRCODE = '22023';
  END IF;

  -- Approval is a review conclusion, NOT permission to undo an existing ban,
  -- age restriction, or an independent moderation hold.
  IF _decision = 'approved' AND (NOT v.is_active OR v.moderation_disabled) THEN
    RAISE EXCEPTION 'Video already restricted; cannot approve it here' USING ERRCODE = '22023';
  END IF;

  IF existing_review IS NULL THEN
    INSERT INTO public.admin_video_review_decisions
      (job_id, video_id, reviewer_id, asset_sha256, decision, ai_origin_assessment, reason)
    VALUES (_job_id, j.video_id, reviewer, j.asset_sha256, _decision,
            _ai_origin_assessment, btrim(_reason));
  ELSE
    -- "needs_more_info" is not a final verdict: allow exactly one later
    -- final decision, while the append-only moderation audit preserves both steps.
    UPDATE public.admin_video_review_decisions
       SET decision = _decision,
           ai_origin_assessment = _ai_origin_assessment,
           reviewer_id = reviewer,
           reason = btrim(_reason),
           reviewed_at = now()
     WHERE job_id = _job_id AND decision = 'needs_more_info';
  END IF;

  IF _decision = 'rejected' THEN
    UPDATE public.social_videos
       SET is_active = false, moderation_disabled = true
     WHERE id = j.video_id;
  END IF;

  INSERT INTO public.moderation_audit(actor_id, user_id, action, reason)
  VALUES (reviewer, v.user_id, 'secondary_video_review_' || _decision,
          'video=' || j.video_id::text || '; job=' || _job_id::text ||
          '; ai_origin=' || _ai_origin_assessment || '; ' || btrim(_reason));
  RETURN true;
END;
$$;

REVOKE ALL ON FUNCTION public.admin_decide_secondary_video(uuid,text,text,text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.admin_decide_secondary_video(uuid,text,text,text) TO authenticated;
