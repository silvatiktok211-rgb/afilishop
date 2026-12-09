-- Read-only installation checks; never expose raw viewer identities.
SELECT
  to_regclass('private.video_account_trust') IS NOT NULL AS trust_engine,
  (SELECT relrowsecurity FROM pg_class WHERE oid=to_regclass('private.video_account_trust')) AS rls,
  NOT has_table_privilege('authenticated','private.video_account_trust','SELECT') AS clients_cannot_read,
  NOT has_function_privilege('authenticated','private.refresh_video_account_trust()','EXECUTE') AS clients_cannot_refresh,
  (SELECT count(*) FROM private.video_account_trust) AS accounts_observed,
  (SELECT count(*) FROM private.video_account_trust WHERE risk_score IS NULL) AS insufficient_data,
  (SELECT count(*) FROM private.video_account_trust WHERE risk_score>=60) AS review_candidates,
  EXISTS(SELECT 1 FROM cron.job WHERE jobname='afilishop-trust-observe' AND active) AS scheduled,
  EXISTS(SELECT 1 FROM cron.job WHERE jobname='afilishop-viral-refresh' AND active) AS viral_still_scheduled;

SELECT j.jobname,j.schedule,j.active,r.status,r.start_time,r.end_time
FROM cron.job j LEFT JOIN LATERAL (
    SELECT status,start_time,end_time FROM cron.job_run_details d WHERE d.jobid=j.jobid
    ORDER BY start_time DESC LIMIT 1
) r ON true
WHERE j.jobname IN ('afilishop-trust-observe','afilishop-viral-refresh');
