-- RUN ONLY AFTER APPROVED DEPLOYMENT, not as part of the migration.
-- R2 REVIEW: this implementation currently promotes media to Lovable Storage.
-- Preserve the existing R2 flow. Do not activate until the adapter is corrected.
-- Required: pg_cron, pg_net, Vault, deployed function --no-verify-jwt (it verifies users itself).
-- Store media_project_url and media_worker_secret in Vault through the dashboard.
-- Use the SAME random >=32-character secret as MEDIA_MODERATION_WORKER_SECRET on the function.
BEGIN;
DO $$ BEGIN
 RAISE EXCEPTION 'R2_FLOW_REVIEW_REQUIRED: activation blocked until moderation preserves R2 uploads and playback';
END $$;
DO $$ BEGIN
 IF NOT EXISTS(SELECT 1 FROM vault.decrypted_secrets WHERE name='media_project_url') OR
 NOT EXISTS(SELECT 1 FROM vault.decrypted_secrets WHERE name='media_worker_secret' AND length(decrypted_secret)>=32) THEN
 RAISE EXCEPTION 'Configure media moderation Vault secrets first'; END IF;
END $$;
CREATE OR REPLACE FUNCTION private.dispatch_media_moderation() RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE job record; base text; secret text;
BEGIN
 IF NOT public.media_moderation_enabled() THEN RETURN; END IF;
 SELECT decrypted_secret INTO base FROM vault.decrypted_secrets WHERE name='media_project_url';
 SELECT decrypted_secret INTO secret FROM vault.decrypted_secrets WHERE name='media_worker_secret';
 FOR job IN SELECT id FROM private.media_jobs WHERE state IN ('pending','promoting') AND retry_at<=now()
  AND (lease_until IS NULL OR lease_until<now()) ORDER BY submitted_at LIMIT 3 LOOP
  PERFORM net.http_post(url:=base||'/functions/v1/media-moderation',
   headers:=jsonb_build_object('Content-Type','application/json','x-media-worker-secret',secret),
   body:=jsonb_build_object('id',job.id),timeout_milliseconds:=10000);
 END LOOP;
 IF public.media_cleanup_candidate() IS NOT NULL THEN
  PERFORM net.http_post(url:=base||'/functions/v1/media-moderation',
   headers:=jsonb_build_object('Content-Type','application/json','x-media-worker-secret',secret),
   body:='{}'::jsonb,timeout_milliseconds:=10000);
 END IF;
END; $$;
REVOKE ALL ON FUNCTION private.dispatch_media_moderation() FROM PUBLIC,anon,authenticated;
SELECT cron.schedule('media-moderation-retry','* * * * *','SELECT private.dispatch_media_moderation()');
UPDATE private.media_moderation_config SET project_url=(SELECT decrypted_secret FROM vault.decrypted_secrets WHERE name='media_project_url'),enabled=true;
COMMIT;
