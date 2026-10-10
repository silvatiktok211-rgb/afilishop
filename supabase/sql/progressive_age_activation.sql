-- SQL 11: execute only AFTER deploying the progressive backend and installing/testing versionCode 45.
BEGIN;
DO $$ BEGIN
 IF NOT EXISTS(SELECT 1 FROM age_guard.policy WHERE singleton AND min_observation_days>=7 AND min_active_days>=3) THEN
  RAISE EXCEPTION 'Execute SQL 10 e mantenha a observacao minima de 7 dias / 3 dias ativos';
 END IF;
END $$;
SELECT age_guard.set_enabled(true);
COMMIT;
SELECT enabled,threshold,min_observation_days,min_active_days,'SQL 11 concluído' AS resultado FROM age_guard.policy WHERE singleton;
