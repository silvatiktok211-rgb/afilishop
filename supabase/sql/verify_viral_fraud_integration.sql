SELECT
  to_regclass('private.video_viral_fraud_decisions') IS NOT NULL AS decisions_ready,
  (SELECT relrowsecurity FROM pg_class WHERE oid=to_regclass('private.video_viral_fraud_decisions')) AS rls,
  NOT has_table_privilege('authenticated','private.video_viral_fraud_decisions','SELECT') AS client_read_denied,
  NOT has_table_privilege('authenticated','private.video_viral_fraud_decisions','INSERT') AS client_write_denied,
  position('private.video_viral_fraud_decisions' IN pg_get_functiondef('public.refresh_video_viral_scores()'::regprocedure))>0 AS integrated,
  (SELECT count(*) FROM private.video_viral_fraud_decisions WHERE revoked_at IS NULL) AS confirmed_decisions;
