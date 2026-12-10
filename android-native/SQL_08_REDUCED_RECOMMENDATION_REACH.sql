-- SQL 08 — reduce automatic distribution of sensitive videos.
-- Preserves existing viral eligibility conditions and role permissions.
BEGIN;
CREATE OR REPLACE FUNCTION public.video_viewer_warning_batch(_videos jsonb)
RETURNS jsonb
LANGUAGE sql STABLE SECURITY INVOKER SET search_path = ''
AS $$
  SELECT coalesce(jsonb_object_agg(v.id::text,
      to_jsonb(public.video_viewer_warnings(v.id, v.video_url))), '{}'::jsonb)
  FROM (
      SELECT DISTINCT id, source_url
      FROM jsonb_to_recordset(CASE WHEN jsonb_typeof(_videos) = 'array'
        THEN _videos ELSE '[]'::jsonb END) AS x(id uuid, source_url text)
      LIMIT 100
  ) x
  JOIN public.social_videos v ON v.id = x.id AND v.video_url = x.source_url
  WHERE v.is_active AND NOT v.moderation_disabled;
$$;
REVOKE ALL ON FUNCTION public.video_viewer_warning_batch(jsonb) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.video_viewer_warning_batch(jsonb) TO anon, authenticated;

CREATE OR REPLACE FUNCTION public.af_viral_candidate_allowed(_video_id uuid)
 RETURNS boolean
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
    SELECT auth.uid() IS NOT NULL

    AND public.account_is_active(auth.uid())

    AND public.social_features_allowed(auth.uid())

    AND EXISTS (
        SELECT 1
        FROM public.social_videos v
        WHERE v.id = _video_id
        AND v.is_active
        AND NOT v.moderation_disabled
        AND NOT (public.video_viewer_warnings(v.id, v.video_url)
            && ARRAY['age_18','dangerous_activity','sensitive_conflict']::text[])
        AND v.user_id IS NOT NULL
        AND v.user_id <> auth.uid()
        AND public.account_is_active(v.user_id)

        AND NOT EXISTS (
            SELECT 1
            FROM public.blocked_users b
            WHERE (
                b.blocker_id = auth.uid()
                AND b.blocked_id = v.user_id
            ) OR (
                b.blocker_id = v.user_id
                AND b.blocked_id = auth.uid()
            )
        )

        AND NOT EXISTS (
            SELECT 1
            FROM public.user_video_feedback f
            WHERE f.user_id = auth.uid()
            AND f.video_id = v.id
            AND f.not_interested
        )

        AND NOT EXISTS (
            SELECT 1
            FROM private.video_view_cooldowns d
            WHERE d.video_id = v.id
            AND d.viewer_key IN (
                'u:' || auth.uid()::text,
                'user:' || auth.uid()::text
            )
            AND d.counted_at >
                now() - interval '45 minutes'
        )

        AND NOT EXISTS (
            SELECT 1
            FROM public.video_point_promotion_campaigns p
            WHERE p.video_id = v.id
            AND p.status <> 'cancelled'
            AND p.starts_at < now()
            AND p.ends_at >
                now() - interval '48 hours'
        )
    );
$function$;
NOTIFY pgrst, 'reload schema';
COMMIT;
SELECT 'SQL 08' AS etapa,
  to_regprocedure('public.video_viewer_warning_batch(jsonb)') IS NOT NULL AS consulta_em_lote,
  position('dangerous_activity' in pg_get_functiondef('public.af_viral_candidate_allowed(uuid)'::regprocedure)) > 0 AS filtro_viral_instalado,
  public.video_viewer_warning_batch('[]'::jsonb) = '{}'::jsonb AS teste_vazio;
