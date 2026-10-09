-- DIAGNOSTICO SOMENTE LEITURA PARA O BANCO ORIGINAL LOVABLE CLOUD.
-- Nao instala funcoes, nao altera videos, nao altera contadores.
SELECT
  to_regprocedure('public.begin_qualified_video_view(uuid,uuid,text,text)') IS NOT NULL AS begin_rpc_installed,
  to_regprocedure('public.confirm_qualified_video_view(uuid,bigint,text)') IS NOT NULL AS confirm_rpc_installed,
  to_regclass('private.video_view_attempts') IS NOT NULL AS challenge_table_installed,
  to_regclass('private.video_view_cooldowns') IS NOT NULL AS cooldown_table_installed,
  EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = 'public' AND table_name = 'video_view_events'
      AND column_name = 'qualified_at'
  ) AS qualified_events_installed,
  EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = 'public' AND table_name = 'social_videos'
      AND column_name = 'views_count'
  ) AS video_views_count_column_installed,
  (SELECT count(*) FROM public.social_videos WHERE is_active) AS active_videos;
