-- SQL 07: explicit publication of limited viewer advisories (manual installation).
-- Run against the official AfiliShop Lovable Cloud database only.
-- Does not publish age_18, expose evidence, remove RLS or change existing video visibility.
BEGIN;

ALTER TABLE private.admin_video_review_drafts
    ADD COLUMN IF NOT EXISTS viewer_notice boolean NOT NULL DEFAULT false;

CREATE OR REPLACE FUNCTION public.admin_save_video_viewer_review(
    _video_id uuid, _source_url text, _labels text[], _note text
)
RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = ''
AS $$
DECLARE
    review_id uuid;
BEGIN
    IF auth.uid() IS NULL
        OR public.has_role(auth.uid(), 'admin'::public.app_role) IS NOT TRUE
        OR public.account_is_active(auth.uid()) IS NOT TRUE
    THEN
        RAISE EXCEPTION 'Acesso restrito' USING ERRCODE = '42501';
    END IF;

    IF _labels IS NULL OR NOT (_labels <@ ARRAY[
        'ai_generated','dangerous_activity','sensitive_conflict'
    ]::text[]) OR array_position(_labels, NULL::text) IS NOT NULL
    THEN
        RAISE EXCEPTION 'Classificacao invalida ou exige revisao restrita'
            USING ERRCODE = '22023';
    END IF;

    -- The existing private-save RPC locks the video and validates its current URL.
    review_id := public.admin_save_video_review_draft(
        _video_id, _source_url, _labels, _note
    );
    UPDATE private.admin_video_review_drafts
        SET viewer_notice = true, created_at = clock_timestamp()
        WHERE id = review_id;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Revisao nao confirmada';
    END IF;
    RETURN review_id;
END;
$$;

-- This endpoint intentionally returns public warning codes only, never the
-- private review, author, justification, candidate evidence or asset URL.
-- Match current source URL as well as video ID; manual notices are advisory,
-- not cryptographic provenance or an approval of the underlying asset.
CREATE OR REPLACE FUNCTION public.video_viewer_warnings(
    _video_id uuid, _source_url text
)
RETURNS text[]
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = ''
AS $$
    WITH visible_video AS (
        SELECT v.id, v.video_url FROM public.social_videos v
        WHERE v.id = _video_id AND v.video_url = _source_url
            AND v.is_active AND NOT v.moderation_disabled
    ), latest_review AS (
        SELECT d.labels, d.viewer_notice
        FROM private.admin_video_review_drafts d
        JOIN visible_video v ON d.video_id = v.id AND d.source_url = v.video_url
        ORDER BY d.created_at DESC, d.id DESC LIMIT 1
    ), warnings AS (
        SELECT CASE WHEN x.code = 'ai_generated' THEN 'ai_suspected'
                    ELSE x.code END AS code
        FROM latest_review d CROSS JOIN LATERAL unnest(d.labels) AS x(code)
        WHERE d.viewer_notice AND NOT ('age_18' = ANY(d.labels))
          AND x.code IN ('ai_generated','dangerous_activity','sensitive_conflict')
        UNION
        SELECT x.code
        FROM public.video_safety_labels s
        JOIN visible_video v ON s.video_id = v.id AND s.source_url = v.video_url
        CROSS JOIN LATERAL unnest(s.labels) AS x(code)
        WHERE s.asset_sha256 ~ '^[a-f0-9]{64}$'
          AND x.code IN ('ai_generated','dangerous_activity','sensitive_conflict')
    )
    SELECT coalesce(array_agg(DISTINCT code ORDER BY code), ARRAY[]::text[])
    FROM warnings;
$$;

REVOKE ALL ON FUNCTION public.admin_save_video_viewer_review(uuid,text,text[],text)
    FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.admin_save_video_viewer_review(uuid,text,text[],text)
    TO authenticated;

REVOKE ALL ON FUNCTION public.video_viewer_warnings(uuid,text)
    FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.video_viewer_warnings(uuid,text)
    TO anon, authenticated;

NOTIFY pgrst, 'reload schema';
COMMIT;

SELECT 'SQL 07' AS etapa,
    to_regprocedure('public.admin_save_video_viewer_review(uuid,text,text[],text)') IS NOT NULL
        AS salvar_avisos,
    to_regprocedure('public.video_viewer_warnings(uuid,text)') IS NOT NULL
        AS consultar_avisos,
    has_function_privilege('anon','public.admin_save_video_viewer_review(uuid,text,text[],text)','EXECUTE')
        AS anon_pode_editar,
    public.video_viewer_warnings('00000000-0000-0000-0000-000000000000'::uuid,'invalid') = ARRAY[]::text[]
        AS video_inexistente_sem_avisos;
