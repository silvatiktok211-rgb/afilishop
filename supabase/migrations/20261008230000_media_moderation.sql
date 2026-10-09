-- Prepared rollout; DISABLED until the function, scheduler and new APK are ready.
BEGIN;
CREATE SCHEMA IF NOT EXISTS private;
CREATE TABLE private.media_moderation_config (
  singleton boolean PRIMARY KEY DEFAULT true CHECK(singleton),
  enabled boolean NOT NULL DEFAULT false,
  project_url text NOT NULL DEFAULT '',
  r2_public_base_url text NOT NULL DEFAULT ''
);
INSERT INTO private.media_moderation_config DEFAULT VALUES;
REVOKE ALL ON private.media_moderation_config FROM PUBLIC, anon, authenticated;

ALTER TABLE public.social_videos ADD COLUMN moderation_status text NOT NULL DEFAULT 'pending'
  CHECK(moderation_status IN ('pending','approved','rejected'));
ALTER TABLE public.social_videos ADD COLUMN moderation_result jsonb;
ALTER TABLE public.social_videos ADD COLUMN is_nsfw boolean NOT NULL DEFAULT false;
-- Compatibility only: existing publications have NOT been retrospectively scanned.
UPDATE public.social_videos SET moderation_status='approved',moderation_result='{"source":"legacy_unscanned"}';

CREATE TABLE private.media_jobs (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), user_id uuid NOT NULL REFERENCES public.profiles(id),
  directory text NOT NULL UNIQUE, photo_count integer NOT NULL CHECK(photo_count BETWEEN 0 AND 35),
  state text NOT NULL DEFAULT 'draft' CHECK(state IN ('draft','pending','promoting','approved','rejected')),
  lease uuid, lease_until timestamptz, retry_at timestamptz NOT NULL DEFAULT now(),
  created_at timestamptz NOT NULL DEFAULT now(), submitted_at timestamptz, attempts integer NOT NULL DEFAULT 0,
  last_reason text, staging_cleaned boolean NOT NULL DEFAULT false
);
CREATE TABLE private.media_assets (
  job_id uuid NOT NULL REFERENCES private.media_jobs ON DELETE CASCADE,
  path text NOT NULL UNIQUE, ordinal integer NOT NULL, mime text NOT NULL,
  status text NOT NULL DEFAULT 'pending' CHECK(status IN ('pending','approved','rejected')),
  result jsonb, sha256 text, published boolean NOT NULL DEFAULT false,
  PRIMARY KEY(job_id, ordinal)
);
CREATE TABLE private.media_moderation_logs (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY, job_id uuid NOT NULL REFERENCES private.media_jobs ON DELETE CASCADE,
  asset_path text, action text NOT NULL, result jsonb, created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX media_queue ON private.media_jobs(retry_at) WHERE state IN ('pending','promoting');
REVOKE ALL ON private.media_jobs,private.media_assets,private.media_moderation_logs FROM PUBLIC,anon,authenticated;

CREATE FUNCTION public.media_moderation_enabled() RETURNS boolean
LANGUAGE sql STABLE SECURITY DEFINER SET search_path='' AS $$
 SELECT enabled FROM private.media_moderation_config WHERE singleton;
$$;

CREATE FUNCTION public.begin_media_upload(_photo_count integer DEFAULT 0) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE j private.media_jobs; base text; uid uuid:=auth.uid();
BEGIN
 IF uid IS NULL OR NOT public.social_features_allowed(uid) OR NOT
  (coalesce(public.is_vip_user(uid),false) OR coalesce(public.has_role(uid,'admin'::public.app_role),false)) THEN
  RAISE EXCEPTION 'Posting unavailable' USING ERRCODE='42501'; END IF;
 SELECT r2_public_base_url INTO base FROM private.media_moderation_config WHERE enabled;
 IF base IS NULL OR base !~ '^https://[^/?#]+/functions/v1/r2-video[?]key=videos THEN RAISE EXCEPTION 'R2 playback URL unavailable'; END IF;
 IF _photo_count NOT BETWEEN 0 AND 35 THEN RAISE EXCEPTION 'Invalid photo count'; END IF;
 -- Serialize per owner so parallel requests cannot evade the limit.
 PERFORM pg_advisory_xact_lock(hashtextextended(uid::text, 83));
 IF (SELECT count(*) FROM private.media_jobs WHERE user_id=uid AND created_at>now()-interval '1 day')>=20 THEN
   RAISE EXCEPTION 'Upload limit reached'; END IF;
 j.id:=gen_random_uuid(); j.user_id:=uid; j.photo_count:=_photo_count;
 j.directory:=uid::text||'/posts/'||CASE WHEN _photo_count>0 THEN 'photos-v1-'||_photo_count||'-' ELSE 'media-v1-' END||j.id;
 INSERT INTO private.media_jobs(id,user_id,directory,photo_count) VALUES(j.id,uid,j.directory,_photo_count);
 INSERT INTO private.media_assets(job_id,path,ordinal,mime)
 SELECT j.id,j.directory||'/'||n||'.jpg',n,'image/jpeg' FROM generate_series(1,_photo_count) n;
 INSERT INTO private.media_assets(job_id,path,ordinal,mime) VALUES(j.id,j.directory||'/video.mp4',_photo_count+1,'video/mp4');
 RETURN jsonb_build_object('id',j.id,'directory',j.directory,'photo_count',_photo_count,
   'video_url',rtrim(base,'/')||'/'||j.directory||'/video.mp4',
   'thumbnail_url',CASE WHEN _photo_count>0 THEN rtrim(base,'/')||'/'||j.directory||'/1.jpg' ELSE NULL END);
END; $$;

CREATE FUNCTION private.media_receipt(_id uuid) RETURNS jsonb
LANGUAGE sql STABLE SET search_path='' AS $$
 SELECT jsonb_build_object('id',id,'status',CASE WHEN state IN ('draft','pending','promoting') THEN 'pending' ELSE state END,
  'reason',coalesce(last_reason,'queued')) FROM private.media_jobs WHERE id=_id;
$$;
CREATE FUNCTION public.media_upload_status(_id uuid) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
BEGIN
 IF NOT EXISTS(SELECT 1 FROM private.media_jobs WHERE id=_id AND user_id=auth.uid()) THEN
   RAISE EXCEPTION 'Upload not found' USING ERRCODE='42501'; END IF;
 RETURN private.media_receipt(_id);
END; $$;

CREATE FUNCTION public.submit_media_upload(_id uuid,_post jsonb) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE j private.media_jobs; base text;
BEGIN
 SELECT * INTO j FROM private.media_jobs WHERE id=_id AND user_id=auth.uid() FOR UPDATE;
 IF j.id IS NULL OR NOT public.social_features_allowed(j.user_id) OR NOT
  (coalesce(public.is_vip_user(j.user_id),false) OR coalesce(public.has_role(j.user_id,'admin'::public.app_role),false)) THEN
  RAISE EXCEPTION 'Posting unavailable' USING ERRCODE='42501'; END IF;
 IF j.state<>'draft' THEN RETURN private.media_receipt(j.id); END IF; -- Idempotent after a lost response.
 IF j.created_at<now()-interval '1 day' THEN RAISE EXCEPTION 'Draft expired'; END IF;
 IF NOT public.media_moderation_enabled() THEN RAISE EXCEPTION 'Moderation unavailable'; END IF;
 -- Missing or changed draft files in private R2 never pass the scanning worker.
 SELECT r2_public_base_url INTO base FROM private.media_moderation_config WHERE singleton;
 IF base IS NULL OR base !~ '^https://[^/]+(/[^?#]*)?$' THEN RAISE EXCEPTION 'R2 playback URL unavailable'; END IF;
 PERFORM set_config('media_moderation.trusted','on',true);
 INSERT INTO public.social_videos(id,user_id,video_url,thumbnail_url,description,category_id,product_id,
  product_external_url,product_title,product_price,product_image,is_active,moderation_status,is_nsfw)
 VALUES(j.id,j.user_id,rtrim(base,'/')||'/'||j.directory||'/video.mp4',
  CASE WHEN j.photo_count>0 THEN rtrim(base,'/')||'/'||j.directory||'/1.jpg' ELSE NULL END,
  nullif(left(_post->>'description',4000),''),nullif(_post->>'category_id','')::uuid,nullif(_post->>'product_id','')::uuid,
  _post->>'product_external_url',_post->>'product_title',nullif(_post->>'product_price','')::numeric,_post->>'product_image',false,'pending',false);
 PERFORM set_config('media_moderation.trusted','off',true);
 UPDATE private.media_jobs SET state='pending',submitted_at=now() WHERE id=j.id;
 INSERT INTO private.media_moderation_logs(job_id,action) VALUES(j.id,'submitted');
 RETURN private.media_receipt(j.id);
END; $$;

CREATE FUNCTION private.media_post_guard() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
BEGIN
 IF current_setting('media_moderation.trusted',true) IS DISTINCT FROM 'on' THEN
  IF TG_OP='INSERT' THEN
   IF public.media_moderation_enabled() THEN RAISE EXCEPTION 'Use moderated upload' USING ERRCODE='42501'; END IF;
   NEW.moderation_status:='approved'; NEW.is_nsfw:=false; NEW.moderation_result:='{"source":"legacy_unscanned"}';
  ELSE
   IF (NEW.moderation_status,NEW.moderation_result,NEW.is_nsfw) IS DISTINCT FROM
      (OLD.moderation_status,OLD.moderation_result,OLD.is_nsfw) THEN RAISE EXCEPTION 'Protected moderation fields' USING ERRCODE='42501'; END IF;
   IF public.media_moderation_enabled() AND (NEW.video_url,NEW.thumbnail_url,NEW.user_id) IS DISTINCT FROM
      (OLD.video_url,OLD.thumbnail_url,OLD.user_id) THEN RAISE EXCEPTION 'Media replacement needs moderation' USING ERRCODE='42501'; END IF;
   IF EXISTS(SELECT 1 FROM private.media_jobs WHERE id=NEW.id AND state<>'approved') THEN NEW.is_active:=false; END IF;
  END IF;
 END IF;
 IF NEW.moderation_status<>'approved' THEN NEW.is_active:=false; END IF;
 RETURN NEW;
END; $$;
CREATE TRIGGER zz_media_post_guard BEFORE INSERT OR UPDATE ON public.social_videos
FOR EACH ROW EXECUTE FUNCTION private.media_post_guard();
CREATE POLICY approved_media_only ON public.social_videos AS RESTRICTIVE FOR SELECT
USING(moderation_status='approved'); -- Pending feedback uses the owner-only status RPC.

-- Private Cloudflare R2 staging: no Lovable Storage buckets or public reads.
CREATE FUNCTION public.media_asset_upload_authorized(
 _id uuid, _path text, _mime text, _size bigint
) RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER SET search_path='' AS $$
 SELECT EXISTS(
  SELECT 1 FROM private.media_jobs j JOIN private.media_assets a ON a.job_id=j.id
  WHERE j.id=_id AND j.user_id=auth.uid() AND j.state='draft'
   AND j.created_at>now()-interval '1 day' AND a.path=_path AND a.mime=_mime
   AND _size BETWEEN 12 AND 41943040 AND public.media_moderation_enabled()
 );
$$;

-- These worker RPCs are service-role ONLY; no public client can write scan results.
CREATE FUNCTION public.claim_media_job(_id uuid DEFAULT NULL) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE j private.media_jobs;
BEGIN
 IF NOT public.media_moderation_enabled() THEN RETURN NULL; END IF;
 SELECT * INTO j FROM private.media_jobs WHERE state IN ('pending','promoting') AND retry_at<=now()
  AND (lease_until IS NULL OR lease_until<now()) AND (_id IS NULL OR id=_id)
  ORDER BY submitted_at FOR UPDATE SKIP LOCKED LIMIT 1;
 IF j.id IS NULL THEN RETURN NULL; END IF;
 UPDATE private.media_jobs SET lease=gen_random_uuid(),lease_until=now()+interval '3 minutes',attempts=attempts+1
 WHERE id=j.id RETURNING * INTO j;
 RETURN to_jsonb(j)||jsonb_build_object('assets',(SELECT jsonb_agg(to_jsonb(a) ORDER BY ordinal) FROM private.media_assets a WHERE job_id=j.id));
END; $$;

CREATE FUNCTION public.record_media_asset(_id uuid,_lease uuid,_path text,_status text,_result jsonb,_sha256 text) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE j private.media_jobs;
BEGIN
 SELECT * INTO j FROM private.media_jobs WHERE id=_id AND lease=_lease AND lease_until>now() AND state='pending' FOR UPDATE;
 IF j.id IS NULL THEN RAISE EXCEPTION 'Lease expired'; END IF;
 IF _status NOT IN ('pending','approved','rejected') OR _sha256 !~ '^[a-f0-9]{64}$' THEN RAISE EXCEPTION 'Invalid scan'; END IF;
 UPDATE private.media_assets SET status=_status,result=_result,sha256=_sha256 WHERE job_id=j.id AND path=_path AND status='pending';
 IF NOT FOUND THEN RAISE EXCEPTION 'Asset not pending'; END IF;
 INSERT INTO private.media_moderation_logs(job_id,asset_path,action,result) VALUES(j.id,_path,_status,_result);
 PERFORM set_config('media_moderation.trusted','on',true);
 UPDATE public.social_videos SET moderation_result=(SELECT jsonb_agg(jsonb_build_object('ordinal',ordinal,'status',status,'result',result) ORDER BY ordinal)
  FROM private.media_assets WHERE job_id=j.id) WHERE id=j.id;
 IF _status='rejected' THEN
  UPDATE private.media_jobs SET state='rejected',lease=NULL,lease_until=NULL,last_reason='nsfw_content' WHERE id=j.id;
  UPDATE public.social_videos SET moderation_status='rejected',is_nsfw=true,is_active=false WHERE id=j.id;
 ELSIF NOT EXISTS(SELECT 1 FROM private.media_assets WHERE job_id=j.id AND status<>'approved') THEN
  -- Scanned and safe, but still invisible until EVERY object is promoted.
  UPDATE private.media_jobs SET state='promoting',last_reason='publishing' WHERE id=j.id;
  UPDATE public.social_videos SET moderation_status='approved',is_nsfw=false,is_active=false WHERE id=j.id;
 END IF;
 PERFORM set_config('media_moderation.trusted','off',true);
 RETURN private.media_receipt(j.id);
END; $$;

CREATE FUNCTION public.mark_media_published(_id uuid,_lease uuid,_path text) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
BEGIN
 PERFORM 1 FROM private.media_jobs WHERE id=_id AND lease=_lease AND lease_until>now() AND state='promoting' FOR UPDATE;
 IF NOT FOUND THEN RAISE EXCEPTION 'Lease expired'; END IF;
 UPDATE private.media_assets SET published=true WHERE job_id=_id AND path=_path AND status='approved';
 IF NOT FOUND THEN RAISE EXCEPTION 'Asset not approved'; END IF;
 IF NOT EXISTS(SELECT 1 FROM private.media_assets WHERE job_id=_id AND NOT published) THEN
  PERFORM set_config('media_moderation.trusted','on',true);
  UPDATE public.social_videos SET is_active=true WHERE id=_id AND moderation_status='approved';
  PERFORM set_config('media_moderation.trusted','off',true);
  UPDATE private.media_jobs SET state='approved',last_reason='clean',lease=NULL,lease_until=NULL WHERE id=_id;
  INSERT INTO private.media_moderation_logs(job_id,action) VALUES(_id,'published');
 END IF;
END; $$;
CREATE FUNCTION public.release_media_job(_id uuid,_lease uuid,_reason text DEFAULT 'queued',_delay integer DEFAULT 0) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
BEGIN
 UPDATE private.media_jobs SET lease=NULL,lease_until=NULL,retry_at=now()+make_interval(secs=>greatest(0,least(_delay,86400))),last_reason=left(_reason,80)
 WHERE id=_id AND lease=_lease AND state IN ('pending','promoting');
 IF FOUND THEN INSERT INTO private.media_moderation_logs(job_id,action,result)
 VALUES(_id,'retry',jsonb_build_object('reason',left(_reason,80),'delay_seconds',_delay)); END IF;
END; $$;

-- Cleanup private R2 objects through the Edge worker, never with SQL.
CREATE FUNCTION public.media_cleanup_candidate() RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path='' AS $$
 SELECT jsonb_build_object('id',j.id,'paths',(SELECT jsonb_agg(path ORDER BY ordinal) FROM private.media_assets WHERE job_id=j.id))
 FROM private.media_jobs j WHERE NOT staging_cleaned AND (state='approved'
  OR (state='rejected' AND created_at<now()-interval '7 days')
  OR (state='draft' AND created_at<now()-interval '1 day')) ORDER BY created_at LIMIT 1;
$$;
CREATE FUNCTION public.mark_media_cleanup_done(_id uuid) RETURNS void
LANGUAGE sql SECURITY DEFINER SET search_path='' AS $$
 UPDATE private.media_jobs SET staging_cleaned=true WHERE id=_id AND (state='approved'
  OR (state='rejected' AND created_at<now()-interval '7 days')
  OR (state='draft' AND created_at<now()-interval '1 day'));
$$;

REVOKE ALL ON FUNCTION public.media_moderation_enabled(),public.begin_media_upload(integer),public.submit_media_upload(uuid,jsonb),
 public.media_upload_status(uuid),public.media_asset_upload_authorized(uuid,text,text,bigint) FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.media_moderation_enabled(),public.begin_media_upload(integer),public.submit_media_upload(uuid,jsonb),
 public.media_upload_status(uuid),public.media_asset_upload_authorized(uuid,text,text,bigint) TO authenticated;
REVOKE ALL ON FUNCTION public.claim_media_job(uuid),public.record_media_asset(uuid,uuid,text,text,jsonb,text),
 public.mark_media_published(uuid,uuid,text),public.release_media_job(uuid,uuid,text,integer),
 public.media_cleanup_candidate(),public.mark_media_cleanup_done(uuid) FROM PUBLIC,anon,authenticated;
GRANT EXECUTE ON FUNCTION public.claim_media_job(uuid),public.record_media_asset(uuid,uuid,text,text,jsonb,text),
 public.mark_media_published(uuid,uuid,text),public.release_media_job(uuid,uuid,text,integer),
 public.media_cleanup_candidate(),public.mark_media_cleanup_done(uuid) TO service_role;
REVOKE ALL ON FUNCTION private.media_receipt(uuid),private.media_post_guard() FROM PUBLIC,anon,authenticated;
COMMIT;
 THEN RAISE EXCEPTION 'R2 playback URL unavailable'; END IF;
 IF _photo_count NOT BETWEEN 0 AND 35 THEN RAISE EXCEPTION 'Invalid photo count'; END IF;
 -- Serialize per owner so parallel requests cannot evade the limit.
 PERFORM pg_advisory_xact_lock(hashtextextended(uid::text, 83));
 IF (SELECT count(*) FROM private.media_jobs WHERE user_id=uid AND created_at>now()-interval '1 day')>=20 THEN
   RAISE EXCEPTION 'Upload limit reached'; END IF;
 j.id:=gen_random_uuid(); j.user_id:=uid; j.photo_count:=_photo_count;
 j.directory:=uid::text||'/posts/'||CASE WHEN _photo_count>0 THEN 'photos-v1-'||_photo_count||'-' ELSE 'media-v1-' END||j.id;
 INSERT INTO private.media_jobs(id,user_id,directory,photo_count) VALUES(j.id,uid,j.directory,_photo_count);
 INSERT INTO private.media_assets(job_id,path,ordinal,mime)
 SELECT j.id,j.directory||'/'||n||'.jpg',n,'image/jpeg' FROM generate_series(1,_photo_count) n;
 INSERT INTO private.media_assets(job_id,path,ordinal,mime) VALUES(j.id,j.directory||'/video.mp4',_photo_count+1,'video/mp4');
 RETURN jsonb_build_object('id',j.id,'directory',j.directory,'photo_count',_photo_count,
   'video_url',rtrim(base,'/')||'/'||j.directory||'/video.mp4',
   'thumbnail_url',CASE WHEN _photo_count>0 THEN rtrim(base,'/')||'/'||j.directory||'/1.jpg' ELSE NULL END);
END; $$;

CREATE FUNCTION private.media_receipt(_id uuid) RETURNS jsonb
LANGUAGE sql STABLE SET search_path='' AS $$
 SELECT jsonb_build_object('id',id,'status',CASE WHEN state IN ('draft','pending','promoting') THEN 'pending' ELSE state END,
  'reason',coalesce(last_reason,'queued')) FROM private.media_jobs WHERE id=_id;
$$;
CREATE FUNCTION public.media_upload_status(_id uuid) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
BEGIN
 IF NOT EXISTS(SELECT 1 FROM private.media_jobs WHERE id=_id AND user_id=auth.uid()) THEN
   RAISE EXCEPTION 'Upload not found' USING ERRCODE='42501'; END IF;
 RETURN private.media_receipt(_id);
END; $$;

CREATE FUNCTION public.submit_media_upload(_id uuid,_post jsonb) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE j private.media_jobs; base text;
BEGIN
 SELECT * INTO j FROM private.media_jobs WHERE id=_id AND user_id=auth.uid() FOR UPDATE;
 IF j.id IS NULL OR NOT public.social_features_allowed(j.user_id) OR NOT
  (coalesce(public.is_vip_user(j.user_id),false) OR coalesce(public.has_role(j.user_id,'admin'::public.app_role),false)) THEN
  RAISE EXCEPTION 'Posting unavailable' USING ERRCODE='42501'; END IF;
 IF j.state<>'draft' THEN RETURN private.media_receipt(j.id); END IF; -- Idempotent after a lost response.
 IF j.created_at<now()-interval '1 day' THEN RAISE EXCEPTION 'Draft expired'; END IF;
 IF NOT public.media_moderation_enabled() THEN RAISE EXCEPTION 'Moderation unavailable'; END IF;
 -- Missing or changed draft files in private R2 never pass the scanning worker.
 SELECT r2_public_base_url INTO base FROM private.media_moderation_config WHERE singleton;
 IF base IS NULL OR base !~ '^https://[^/?#]+/functions/v1/r2-video[?]key=videos THEN RAISE EXCEPTION 'R2 playback URL unavailable'; END IF;
 PERFORM set_config('media_moderation.trusted','on',true);
 INSERT INTO public.social_videos(id,user_id,video_url,thumbnail_url,description,category_id,product_id,
  product_external_url,product_title,product_price,product_image,is_active,moderation_status,is_nsfw)
 VALUES(j.id,j.user_id,rtrim(base,'/')||'/'||j.directory||'/video.mp4',
  CASE WHEN j.photo_count>0 THEN rtrim(base,'/')||'/'||j.directory||'/1.jpg' ELSE NULL END,
  nullif(left(_post->>'description',4000),''),nullif(_post->>'category_id','')::uuid,nullif(_post->>'product_id','')::uuid,
  _post->>'product_external_url',_post->>'product_title',nullif(_post->>'product_price','')::numeric,_post->>'product_image',false,'pending',false);
 PERFORM set_config('media_moderation.trusted','off',true);
 UPDATE private.media_jobs SET state='pending',submitted_at=now() WHERE id=j.id;
 INSERT INTO private.media_moderation_logs(job_id,action) VALUES(j.id,'submitted');
 RETURN private.media_receipt(j.id);
END; $$;

CREATE FUNCTION private.media_post_guard() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
BEGIN
 IF current_setting('media_moderation.trusted',true) IS DISTINCT FROM 'on' THEN
  IF TG_OP='INSERT' THEN
   IF public.media_moderation_enabled() THEN RAISE EXCEPTION 'Use moderated upload' USING ERRCODE='42501'; END IF;
   NEW.moderation_status:='approved'; NEW.is_nsfw:=false; NEW.moderation_result:='{"source":"legacy_unscanned"}';
  ELSE
   IF (NEW.moderation_status,NEW.moderation_result,NEW.is_nsfw) IS DISTINCT FROM
      (OLD.moderation_status,OLD.moderation_result,OLD.is_nsfw) THEN RAISE EXCEPTION 'Protected moderation fields' USING ERRCODE='42501'; END IF;
   IF public.media_moderation_enabled() AND (NEW.video_url,NEW.thumbnail_url,NEW.user_id) IS DISTINCT FROM
      (OLD.video_url,OLD.thumbnail_url,OLD.user_id) THEN RAISE EXCEPTION 'Media replacement needs moderation' USING ERRCODE='42501'; END IF;
   IF EXISTS(SELECT 1 FROM private.media_jobs WHERE id=NEW.id AND state<>'approved') THEN NEW.is_active:=false; END IF;
  END IF;
 END IF;
 IF NEW.moderation_status<>'approved' THEN NEW.is_active:=false; END IF;
 RETURN NEW;
END; $$;
CREATE TRIGGER zz_media_post_guard BEFORE INSERT OR UPDATE ON public.social_videos
FOR EACH ROW EXECUTE FUNCTION private.media_post_guard();
CREATE POLICY approved_media_only ON public.social_videos AS RESTRICTIVE FOR SELECT
USING(moderation_status='approved'); -- Pending feedback uses the owner-only status RPC.

-- Private Cloudflare R2 staging: no Lovable Storage buckets or public reads.
CREATE FUNCTION public.media_asset_upload_authorized(
 _id uuid, _path text, _mime text, _size bigint
) RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER SET search_path='' AS $$
 SELECT EXISTS(
  SELECT 1 FROM private.media_jobs j JOIN private.media_assets a ON a.job_id=j.id
  WHERE j.id=_id AND j.user_id=auth.uid() AND j.state='draft'
   AND j.created_at>now()-interval '1 day' AND a.path=_path AND a.mime=_mime
   AND _size BETWEEN 12 AND 41943040 AND public.media_moderation_enabled()
 );
$$;

-- These worker RPCs are service-role ONLY; no public client can write scan results.
CREATE FUNCTION public.claim_media_job(_id uuid DEFAULT NULL) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE j private.media_jobs;
BEGIN
 IF NOT public.media_moderation_enabled() THEN RETURN NULL; END IF;
 SELECT * INTO j FROM private.media_jobs WHERE state IN ('pending','promoting') AND retry_at<=now()
  AND (lease_until IS NULL OR lease_until<now()) AND (_id IS NULL OR id=_id)
  ORDER BY submitted_at FOR UPDATE SKIP LOCKED LIMIT 1;
 IF j.id IS NULL THEN RETURN NULL; END IF;
 UPDATE private.media_jobs SET lease=gen_random_uuid(),lease_until=now()+interval '3 minutes',attempts=attempts+1
 WHERE id=j.id RETURNING * INTO j;
 RETURN to_jsonb(j)||jsonb_build_object('assets',(SELECT jsonb_agg(to_jsonb(a) ORDER BY ordinal) FROM private.media_assets a WHERE job_id=j.id));
END; $$;

CREATE FUNCTION public.record_media_asset(_id uuid,_lease uuid,_path text,_status text,_result jsonb,_sha256 text) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE j private.media_jobs;
BEGIN
 SELECT * INTO j FROM private.media_jobs WHERE id=_id AND lease=_lease AND lease_until>now() AND state='pending' FOR UPDATE;
 IF j.id IS NULL THEN RAISE EXCEPTION 'Lease expired'; END IF;
 IF _status NOT IN ('pending','approved','rejected') OR _sha256 !~ '^[a-f0-9]{64}$' THEN RAISE EXCEPTION 'Invalid scan'; END IF;
 UPDATE private.media_assets SET status=_status,result=_result,sha256=_sha256 WHERE job_id=j.id AND path=_path AND status='pending';
 IF NOT FOUND THEN RAISE EXCEPTION 'Asset not pending'; END IF;
 INSERT INTO private.media_moderation_logs(job_id,asset_path,action,result) VALUES(j.id,_path,_status,_result);
 PERFORM set_config('media_moderation.trusted','on',true);
 UPDATE public.social_videos SET moderation_result=(SELECT jsonb_agg(jsonb_build_object('ordinal',ordinal,'status',status,'result',result) ORDER BY ordinal)
  FROM private.media_assets WHERE job_id=j.id) WHERE id=j.id;
 IF _status='rejected' THEN
  UPDATE private.media_jobs SET state='rejected',lease=NULL,lease_until=NULL,last_reason='nsfw_content' WHERE id=j.id;
  UPDATE public.social_videos SET moderation_status='rejected',is_nsfw=true,is_active=false WHERE id=j.id;
 ELSIF NOT EXISTS(SELECT 1 FROM private.media_assets WHERE job_id=j.id AND status<>'approved') THEN
  -- Scanned and safe, but still invisible until EVERY object is promoted.
  UPDATE private.media_jobs SET state='promoting',last_reason='publishing' WHERE id=j.id;
  UPDATE public.social_videos SET moderation_status='approved',is_nsfw=false,is_active=false WHERE id=j.id;
 END IF;
 PERFORM set_config('media_moderation.trusted','off',true);
 RETURN private.media_receipt(j.id);
END; $$;

CREATE FUNCTION public.mark_media_published(_id uuid,_lease uuid,_path text) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
BEGIN
 PERFORM 1 FROM private.media_jobs WHERE id=_id AND lease=_lease AND lease_until>now() AND state='promoting' FOR UPDATE;
 IF NOT FOUND THEN RAISE EXCEPTION 'Lease expired'; END IF;
 UPDATE private.media_assets SET published=true WHERE job_id=_id AND path=_path AND status='approved';
 IF NOT FOUND THEN RAISE EXCEPTION 'Asset not approved'; END IF;
 IF NOT EXISTS(SELECT 1 FROM private.media_assets WHERE job_id=_id AND NOT published) THEN
  PERFORM set_config('media_moderation.trusted','on',true);
  UPDATE public.social_videos SET is_active=true WHERE id=_id AND moderation_status='approved';
  PERFORM set_config('media_moderation.trusted','off',true);
  UPDATE private.media_jobs SET state='approved',last_reason='clean',lease=NULL,lease_until=NULL WHERE id=_id;
  INSERT INTO private.media_moderation_logs(job_id,action) VALUES(_id,'published');
 END IF;
END; $$;
CREATE FUNCTION public.release_media_job(_id uuid,_lease uuid,_reason text DEFAULT 'queued',_delay integer DEFAULT 0) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
BEGIN
 UPDATE private.media_jobs SET lease=NULL,lease_until=NULL,retry_at=now()+make_interval(secs=>greatest(0,least(_delay,86400))),last_reason=left(_reason,80)
 WHERE id=_id AND lease=_lease AND state IN ('pending','promoting');
 IF FOUND THEN INSERT INTO private.media_moderation_logs(job_id,action,result)
 VALUES(_id,'retry',jsonb_build_object('reason',left(_reason,80),'delay_seconds',_delay)); END IF;
END; $$;

-- Cleanup private R2 objects through the Edge worker, never with SQL.
CREATE FUNCTION public.media_cleanup_candidate() RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path='' AS $$
 SELECT jsonb_build_object('id',j.id,'paths',(SELECT jsonb_agg(path ORDER BY ordinal) FROM private.media_assets WHERE job_id=j.id))
 FROM private.media_jobs j WHERE NOT staging_cleaned AND (state='approved'
  OR (state='rejected' AND created_at<now()-interval '7 days')
  OR (state='draft' AND created_at<now()-interval '1 day')) ORDER BY created_at LIMIT 1;
$$;
CREATE FUNCTION public.mark_media_cleanup_done(_id uuid) RETURNS void
LANGUAGE sql SECURITY DEFINER SET search_path='' AS $$
 UPDATE private.media_jobs SET staging_cleaned=true WHERE id=_id AND (state='approved'
  OR (state='rejected' AND created_at<now()-interval '7 days')
  OR (state='draft' AND created_at<now()-interval '1 day'));
$$;

REVOKE ALL ON FUNCTION public.media_moderation_enabled(),public.begin_media_upload(integer),public.submit_media_upload(uuid,jsonb),
 public.media_upload_status(uuid),public.media_asset_upload_authorized(uuid,text,text,bigint) FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.media_moderation_enabled(),public.begin_media_upload(integer),public.submit_media_upload(uuid,jsonb),
 public.media_upload_status(uuid),public.media_asset_upload_authorized(uuid,text,text,bigint) TO authenticated;
REVOKE ALL ON FUNCTION public.claim_media_job(uuid),public.record_media_asset(uuid,uuid,text,text,jsonb,text),
 public.mark_media_published(uuid,uuid,text),public.release_media_job(uuid,uuid,text,integer),
 public.media_cleanup_candidate(),public.mark_media_cleanup_done(uuid) FROM PUBLIC,anon,authenticated;
GRANT EXECUTE ON FUNCTION public.claim_media_job(uuid),public.record_media_asset(uuid,uuid,text,text,jsonb,text),
 public.mark_media_published(uuid,uuid,text),public.release_media_job(uuid,uuid,text,integer),
 public.media_cleanup_candidate(),public.mark_media_cleanup_done(uuid) TO service_role;
REVOKE ALL ON FUNCTION private.media_receipt(uuid),private.media_post_guard() FROM PUBLIC,anon,authenticated;
COMMIT;
 THEN RAISE EXCEPTION 'R2 playback URL unavailable'; END IF;
 PERFORM set_config('media_moderation.trusted','on',true);
 INSERT INTO public.social_videos(id,user_id,video_url,thumbnail_url,description,category_id,product_id,
  product_external_url,product_title,product_price,product_image,is_active,moderation_status,is_nsfw)
 VALUES(j.id,j.user_id,rtrim(base,'/')||'/'||j.directory||'/video.mp4',
  CASE WHEN j.photo_count>0 THEN rtrim(base,'/')||'/'||j.directory||'/1.jpg' ELSE NULL END,
  nullif(left(_post->>'description',4000),''),nullif(_post->>'category_id','')::uuid,nullif(_post->>'product_id','')::uuid,
  _post->>'product_external_url',_post->>'product_title',nullif(_post->>'product_price','')::numeric,_post->>'product_image',false,'pending',false);
 PERFORM set_config('media_moderation.trusted','off',true);
 UPDATE private.media_jobs SET state='pending',submitted_at=now() WHERE id=j.id;
 INSERT INTO private.media_moderation_logs(job_id,action) VALUES(j.id,'submitted');
 RETURN private.media_receipt(j.id);
END; $$;

CREATE FUNCTION private.media_post_guard() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
BEGIN
 IF current_setting('media_moderation.trusted',true) IS DISTINCT FROM 'on' THEN
  IF TG_OP='INSERT' THEN
   IF public.media_moderation_enabled() THEN RAISE EXCEPTION 'Use moderated upload' USING ERRCODE='42501'; END IF;
   NEW.moderation_status:='approved'; NEW.is_nsfw:=false; NEW.moderation_result:='{"source":"legacy_unscanned"}';
  ELSE
   IF (NEW.moderation_status,NEW.moderation_result,NEW.is_nsfw) IS DISTINCT FROM
      (OLD.moderation_status,OLD.moderation_result,OLD.is_nsfw) THEN RAISE EXCEPTION 'Protected moderation fields' USING ERRCODE='42501'; END IF;
   IF public.media_moderation_enabled() AND (NEW.video_url,NEW.thumbnail_url,NEW.user_id) IS DISTINCT FROM
      (OLD.video_url,OLD.thumbnail_url,OLD.user_id) THEN RAISE EXCEPTION 'Media replacement needs moderation' USING ERRCODE='42501'; END IF;
   IF EXISTS(SELECT 1 FROM private.media_jobs WHERE id=NEW.id AND state<>'approved') THEN NEW.is_active:=false; END IF;
  END IF;
 END IF;
 IF NEW.moderation_status<>'approved' THEN NEW.is_active:=false; END IF;
 RETURN NEW;
END; $$;
CREATE TRIGGER zz_media_post_guard BEFORE INSERT OR UPDATE ON public.social_videos
FOR EACH ROW EXECUTE FUNCTION private.media_post_guard();
CREATE POLICY approved_media_only ON public.social_videos AS RESTRICTIVE FOR SELECT
USING(moderation_status='approved'); -- Pending feedback uses the owner-only status RPC.

-- Private Cloudflare R2 staging: no Lovable Storage buckets or public reads.
CREATE FUNCTION public.media_asset_upload_authorized(
 _id uuid, _path text, _mime text, _size bigint
) RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER SET search_path='' AS $$
 SELECT EXISTS(
  SELECT 1 FROM private.media_jobs j JOIN private.media_assets a ON a.job_id=j.id
  WHERE j.id=_id AND j.user_id=auth.uid() AND j.state='draft'
   AND j.created_at>now()-interval '1 day' AND a.path=_path AND a.mime=_mime
   AND _size BETWEEN 12 AND 41943040 AND public.media_moderation_enabled()
 );
$$;

-- These worker RPCs are service-role ONLY; no public client can write scan results.
CREATE FUNCTION public.claim_media_job(_id uuid DEFAULT NULL) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE j private.media_jobs;
BEGIN
 IF NOT public.media_moderation_enabled() THEN RETURN NULL; END IF;
 SELECT * INTO j FROM private.media_jobs WHERE state IN ('pending','promoting') AND retry_at<=now()
  AND (lease_until IS NULL OR lease_until<now()) AND (_id IS NULL OR id=_id)
  ORDER BY submitted_at FOR UPDATE SKIP LOCKED LIMIT 1;
 IF j.id IS NULL THEN RETURN NULL; END IF;
 UPDATE private.media_jobs SET lease=gen_random_uuid(),lease_until=now()+interval '3 minutes',attempts=attempts+1
 WHERE id=j.id RETURNING * INTO j;
 RETURN to_jsonb(j)||jsonb_build_object('assets',(SELECT jsonb_agg(to_jsonb(a) ORDER BY ordinal) FROM private.media_assets a WHERE job_id=j.id));
END; $$;

CREATE FUNCTION public.record_media_asset(_id uuid,_lease uuid,_path text,_status text,_result jsonb,_sha256 text) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE j private.media_jobs;
BEGIN
 SELECT * INTO j FROM private.media_jobs WHERE id=_id AND lease=_lease AND lease_until>now() AND state='pending' FOR UPDATE;
 IF j.id IS NULL THEN RAISE EXCEPTION 'Lease expired'; END IF;
 IF _status NOT IN ('pending','approved','rejected') OR _sha256 !~ '^[a-f0-9]{64}$' THEN RAISE EXCEPTION 'Invalid scan'; END IF;
 UPDATE private.media_assets SET status=_status,result=_result,sha256=_sha256 WHERE job_id=j.id AND path=_path AND status='pending';
 IF NOT FOUND THEN RAISE EXCEPTION 'Asset not pending'; END IF;
 INSERT INTO private.media_moderation_logs(job_id,asset_path,action,result) VALUES(j.id,_path,_status,_result);
 PERFORM set_config('media_moderation.trusted','on',true);
 UPDATE public.social_videos SET moderation_result=(SELECT jsonb_agg(jsonb_build_object('ordinal',ordinal,'status',status,'result',result) ORDER BY ordinal)
  FROM private.media_assets WHERE job_id=j.id) WHERE id=j.id;
 IF _status='rejected' THEN
  UPDATE private.media_jobs SET state='rejected',lease=NULL,lease_until=NULL,last_reason='nsfw_content' WHERE id=j.id;
  UPDATE public.social_videos SET moderation_status='rejected',is_nsfw=true,is_active=false WHERE id=j.id;
 ELSIF NOT EXISTS(SELECT 1 FROM private.media_assets WHERE job_id=j.id AND status<>'approved') THEN
  -- Scanned and safe, but still invisible until EVERY object is promoted.
  UPDATE private.media_jobs SET state='promoting',last_reason='publishing' WHERE id=j.id;
  UPDATE public.social_videos SET moderation_status='approved',is_nsfw=false,is_active=false WHERE id=j.id;
 END IF;
 PERFORM set_config('media_moderation.trusted','off',true);
 RETURN private.media_receipt(j.id);
END; $$;

CREATE FUNCTION public.mark_media_published(_id uuid,_lease uuid,_path text) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
BEGIN
 PERFORM 1 FROM private.media_jobs WHERE id=_id AND lease=_lease AND lease_until>now() AND state='promoting' FOR UPDATE;
 IF NOT FOUND THEN RAISE EXCEPTION 'Lease expired'; END IF;
 UPDATE private.media_assets SET published=true WHERE job_id=_id AND path=_path AND status='approved';
 IF NOT FOUND THEN RAISE EXCEPTION 'Asset not approved'; END IF;
 IF NOT EXISTS(SELECT 1 FROM private.media_assets WHERE job_id=_id AND NOT published) THEN
  PERFORM set_config('media_moderation.trusted','on',true);
  UPDATE public.social_videos SET is_active=true WHERE id=_id AND moderation_status='approved';
  PERFORM set_config('media_moderation.trusted','off',true);
  UPDATE private.media_jobs SET state='approved',last_reason='clean',lease=NULL,lease_until=NULL WHERE id=_id;
  INSERT INTO private.media_moderation_logs(job_id,action) VALUES(_id,'published');
 END IF;
END; $$;
CREATE FUNCTION public.release_media_job(_id uuid,_lease uuid,_reason text DEFAULT 'queued',_delay integer DEFAULT 0) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
BEGIN
 UPDATE private.media_jobs SET lease=NULL,lease_until=NULL,retry_at=now()+make_interval(secs=>greatest(0,least(_delay,86400))),last_reason=left(_reason,80)
 WHERE id=_id AND lease=_lease AND state IN ('pending','promoting');
 IF FOUND THEN INSERT INTO private.media_moderation_logs(job_id,action,result)
 VALUES(_id,'retry',jsonb_build_object('reason',left(_reason,80),'delay_seconds',_delay)); END IF;
END; $$;

-- Cleanup private R2 objects through the Edge worker, never with SQL.
CREATE FUNCTION public.media_cleanup_candidate() RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path='' AS $$
 SELECT jsonb_build_object('id',j.id,'paths',(SELECT jsonb_agg(path ORDER BY ordinal) FROM private.media_assets WHERE job_id=j.id))
 FROM private.media_jobs j WHERE NOT staging_cleaned AND (state='approved'
  OR (state='rejected' AND created_at<now()-interval '7 days')
  OR (state='draft' AND created_at<now()-interval '1 day')) ORDER BY created_at LIMIT 1;
$$;
CREATE FUNCTION public.mark_media_cleanup_done(_id uuid) RETURNS void
LANGUAGE sql SECURITY DEFINER SET search_path='' AS $$
 UPDATE private.media_jobs SET staging_cleaned=true WHERE id=_id AND (state='approved'
  OR (state='rejected' AND created_at<now()-interval '7 days')
  OR (state='draft' AND created_at<now()-interval '1 day'));
$$;

REVOKE ALL ON FUNCTION public.media_moderation_enabled(),public.begin_media_upload(integer),public.submit_media_upload(uuid,jsonb),
 public.media_upload_status(uuid),public.media_asset_upload_authorized(uuid,text,text,bigint) FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.media_moderation_enabled(),public.begin_media_upload(integer),public.submit_media_upload(uuid,jsonb),
 public.media_upload_status(uuid),public.media_asset_upload_authorized(uuid,text,text,bigint) TO authenticated;
REVOKE ALL ON FUNCTION public.claim_media_job(uuid),public.record_media_asset(uuid,uuid,text,text,jsonb,text),
 public.mark_media_published(uuid,uuid,text),public.release_media_job(uuid,uuid,text,integer),
 public.media_cleanup_candidate(),public.mark_media_cleanup_done(uuid) FROM PUBLIC,anon,authenticated;
GRANT EXECUTE ON FUNCTION public.claim_media_job(uuid),public.record_media_asset(uuid,uuid,text,text,jsonb,text),
 public.mark_media_published(uuid,uuid,text),public.release_media_job(uuid,uuid,text,integer),
 public.media_cleanup_candidate(),public.mark_media_cleanup_done(uuid) TO service_role;
REVOKE ALL ON FUNCTION private.media_receipt(uuid),private.media_post_guard() FROM PUBLIC,anon,authenticated;
COMMIT;
