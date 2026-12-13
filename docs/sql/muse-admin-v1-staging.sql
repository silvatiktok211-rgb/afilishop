
-- STAGING ONLY. Review before applying. No changes to balances, gift sends or existing policies.
CREATE TABLE public.muse_service_accounts (
 id uuid PRIMARY KEY DEFAULT gen_random_uuid(), name text NOT NULL UNIQUE, enabled boolean NOT NULL DEFAULT false
);
INSERT INTO public.muse_service_accounts(name) VALUES ('Muse Admin');
CREATE TABLE public.muse_api_keys (
 id uuid PRIMARY KEY DEFAULT gen_random_uuid(), account_id uuid NOT NULL REFERENCES public.muse_service_accounts(id),
 name text NOT NULL CHECK(length(name) BETWEEN 1 AND 80), key_hash text NOT NULL UNIQUE CHECK(key_hash ~ '^[0-9a-f]{64}$'),
 scopes text[] NOT NULL CHECK(scopes <@ ARRAY['read','content.write','content.publish','gifts.write','gifts.publish','visual.write','visual.publish','moderation.write','users.write','notifications.write','notifications.send','admin.dangerous']::text[]),
 expires_at timestamptz NOT NULL, revoked_at timestamptz, last_used_at timestamptz,
 rate_window timestamptz, rate_count integer NOT NULL DEFAULT 0, created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE public.muse_drafts (
 id uuid PRIMARY KEY DEFAULT gen_random_uuid(), account_id uuid NOT NULL REFERENCES public.muse_service_accounts(id),
 kind text NOT NULL CHECK(kind IN ('visual','notification')), payload jsonb NOT NULL, revision integer NOT NULL DEFAULT 1,
 created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE public.muse_visual_versions (
 version bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY, config jsonb NOT NULL, action_id uuid UNIQUE NOT NULL,
 created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE public.muse_pending_actions (
 id uuid PRIMARY KEY DEFAULT gen_random_uuid(), account_id uuid NOT NULL REFERENCES public.muse_service_accounts(id),
 key_id uuid NOT NULL REFERENCES public.muse_api_keys(id), kind text NOT NULL CHECK(kind IN ('visual.publish','visual.rollback','notifications.send')),
 draft_id uuid REFERENCES public.muse_drafts(id), draft_revision integer, snapshot jsonb NOT NULL, base_version bigint,
 status text NOT NULL DEFAULT 'pending' CHECK(status IN ('pending','executed','rejected','stale')),
 created_at timestamptz NOT NULL DEFAULT now(), expires_at timestamptz NOT NULL DEFAULT (now()+interval '24 hours'),
 decided_by uuid, decided_at timestamptz, result jsonb
);
CREATE UNIQUE INDEX muse_pending_draft_once ON public.muse_pending_actions(draft_id,draft_revision) WHERE draft_id IS NOT NULL AND status IN ('pending','executed');
CREATE TABLE public.muse_audit (
 id uuid PRIMARY KEY DEFAULT gen_random_uuid(), actor_id uuid NOT NULL, key_id uuid, operation text NOT NULL,
 object_id uuid, before_state jsonb, after_state jsonb, outcome text NOT NULL, created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE public.muse_idempotency (
 actor_id uuid NOT NULL, idem text NOT NULL, operation text NOT NULL, input jsonb NOT NULL, response jsonb NOT NULL,
 created_at timestamptz NOT NULL DEFAULT now(), PRIMARY KEY(actor_id,idem)
);
CREATE INDEX muse_audit_recent ON public.muse_audit(created_at DESC,id);
DO $$
DECLARE t text;
BEGIN
 FOREACH t IN ARRAY ARRAY['muse_service_accounts','muse_api_keys','muse_drafts','muse_visual_versions','muse_pending_actions','muse_audit','muse_idempotency'] LOOP
  EXECUTE format('ALTER TABLE public.%I ENABLE ROW LEVEL SECURITY',t);
  EXECUTE format('REVOKE ALL ON public.%I FROM PUBLIC, anon, authenticated',t);
  EXECUTE format('GRANT SELECT, INSERT, UPDATE ON public.%I TO service_role',t);
 END LOOP;
END $$;
REVOKE ALL ON SEQUENCE public.muse_visual_versions_version_seq FROM PUBLIC, anon, authenticated;
GRANT USAGE, SELECT ON SEQUENCE public.muse_visual_versions_version_seq TO service_role;
REVOKE UPDATE ON public.muse_audit,public.muse_visual_versions,public.muse_idempotency FROM service_role;
-- Validation also occurs in SQL: direct RPC callers cannot submit arbitrary configuration.
CREATE FUNCTION public.muse_validate_draft(p_kind text,p jsonb) RETURNS boolean
LANGUAGE plpgsql IMMUTABLE SET search_path='' AS $$
DECLARE k text; v jsonb;
BEGIN
 IF jsonb_typeof(p) IS DISTINCT FROM 'object' OR octet_length(p::text)>8192 THEN RETURN false; END IF;
 IF p_kind='visual' THEN
  FOR k,v IN SELECT * FROM jsonb_each(p) LOOP
   IF k IN ('primaryColor','accentColor','backgroundColor') THEN
    IF jsonb_typeof(v)<>'string' OR (v#>>'{}') !~ '^#[0-9A-Fa-f]{6}$' THEN RETURN false; END IF;
   ELSIF k IN ('homeTitle','homeSubtitle') THEN
    IF jsonb_typeof(v)<>'string' OR length(v#>>'{}')>120 THEN RETURN false; END IF;
   ELSE RETURN false; END IF;
  END LOOP;
  RETURN p<>'{}'::jsonb;
 ELSIF p_kind='notification' THEN
  IF p - ARRAY['title','body','target'] <> '{}'::jsonb THEN RETURN false; END IF;
  RETURN coalesce(jsonb_typeof(p->'title')='string' AND length(trim(p->>'title')) BETWEEN 1 AND 120
   AND jsonb_typeof(p->'body')='string' AND length(p->>'body')<=500 AND p->>'target'='all',false);
 END IF;
 RETURN false;
END $$;
REVOKE ALL ON FUNCTION public.muse_validate_draft(text,jsonb) FROM PUBLIC,anon,authenticated;
GRANT EXECUTE ON FUNCTION public.muse_validate_draft(text,jsonb) TO service_role;
-- One transaction per request. Only the trusted server calls this RPC.
CREATE FUNCTION public.muse_admin_dispatch(p_hash text,p_owner uuid,p_op text,p_scope text,p_id uuid,p_cursor uuid,p_search text,p_filter text,p_body jsonb,p_idem text)
RETURNS jsonb LANGUAGE plpgsql SECURITY INVOKER SET search_path='' AS $$
#variable_conflict use_variable
DECLARE
 k public.muse_api_keys%ROWTYPE; a public.muse_service_accounts%ROWTYPE; d public.muse_drafts%ROWTYPE;
 pa public.muse_pending_actions%ROWTYPE; old public.muse_idempotency%ROWTYPE;
 actor uuid; scope_needed text; write_op boolean; outp jsonb; prior jsonb; afterp jsonb; obj uuid;
 current_version bigint; new_version bigint; payload jsonb; kind text; rows_json jsonb; next_cursor uuid;
 input_record jsonb := jsonb_build_object('id',p_id,'body',p_body); minute_now timestamptz := date_trunc('minute',clock_timestamp());
BEGIN
 -- Serialize dispatch transactions before acquiring row locks (initial low-throughput staging design).
 PERFORM pg_advisory_xact_lock(hashtext('muse_admin_dispatch_v1')::bigint);
 -- Authorization is based on server-owned operation allowlist, not caller-supplied scope.
 scope_needed := CASE
  WHEN p_op IN ('health','scopes','stats.overview','stats.users','stats.lives','stats.feed','stats.gifts','users.list','users.get','lives.list','lives.get','reports.list','feed.list','feed.get','gifts.list','gifts.get','notifications.list','audit.list','pending.list','pending.get','visual.current','visual.history','visual.drafts','visual.preview') THEN 'read'
  WHEN p_op IN ('visual.create','visual.patch') THEN 'visual.write'
  WHEN p_op IN ('visual.publish','visual.rollback') THEN 'visual.publish'
  WHEN p_op IN ('notification.create','notification.patch') THEN 'notifications.write'
  WHEN p_op='notifications.send' THEN 'notifications.send'
  WHEN p_op IN ('pending.approve','pending.reject','keys.revoke','keys.list') THEN 'owner'
  ELSE NULL END;
 write_op := p_op IN ('visual.create','visual.patch','visual.publish','visual.rollback','notification.create','notification.patch','notifications.send','pending.approve','pending.reject','keys.revoke');
 IF p_owner IS NOT NULL THEN
  IF p_hash IS NOT NULL OR p_op NOT IN ('pending.list','pending.get','pending.approve','pending.reject','keys.list','keys.revoke') OR NOT EXISTS
   (SELECT 1 FROM public.user_roles ur JOIN public.profiles pr ON pr.id=ur.user_id WHERE ur.user_id=p_owner AND ur.role::text='admin' AND pr.is_banned IS FALSE)
   THEN RETURN jsonb_build_object('status',403,'error','owner_required'); END IF;
  actor:=p_owner;
 ELSE
  SELECT * INTO k FROM public.muse_api_keys WHERE key_hash=p_hash FOR UPDATE;
  IF NOT FOUND OR k.revoked_at IS NOT NULL OR k.expires_at<=clock_timestamp() THEN RETURN jsonb_build_object('status',401,'error','invalid_key'); END IF;
  SELECT * INTO a FROM public.muse_service_accounts WHERE id=k.account_id FOR SHARE;
  IF NOT FOUND OR NOT a.enabled THEN RETURN jsonb_build_object('status',401,'error','invalid_key'); END IF;
  actor:=a.id;
  UPDATE public.muse_api_keys SET rate_count=CASE WHEN rate_window=minute_now THEN rate_count+1 ELSE 1 END,rate_window=minute_now,last_used_at=clock_timestamp() WHERE id=k.id RETURNING * INTO k;
  IF k.rate_count>60 THEN RETURN jsonb_build_object('status',429,'error','rate_limit'); END IF;
  IF scope_needed='owner' OR (scope_needed IS NOT NULL AND NOT scope_needed=ANY(k.scopes)) THEN RETURN jsonb_build_object('status',403,'error','scope_required'); END IF;
 END IF;
 IF scope_needed IS NULL THEN RETURN jsonb_build_object('status',404,'error','not_found'); END IF;
 IF write_op THEN
  IF p_idem IS NULL OR p_idem !~ '^[A-Za-z0-9_-]{16,128}$' THEN RETURN jsonb_build_object('status',400,'error','idempotency_required'); END IF;
  PERFORM pg_advisory_xact_lock(hashtextextended(actor::text||':'||p_idem,0));
  SELECT * INTO old FROM public.muse_idempotency WHERE actor_id=actor AND idem=p_idem;
  IF FOUND THEN
   IF old.operation<>p_op OR old.input<>input_record THEN RETURN jsonb_build_object('status',409,'error','idempotency_conflict'); END IF;
   RETURN old.response;
  END IF;
 END IF;
 -- Static read projections deliberately omit email, phone, auth tokens, conversations and financial details.
 IF p_op='health' THEN outp:=jsonb_build_object('ok',true,'version','1','mode','staging');
 ELSIF p_op='scopes' THEN outp:=jsonb_build_object('ok',true,'name',a.name,'scopes',k.scopes,'expiresAt',k.expires_at);
 ELSIF p_op LIKE 'stats.%' THEN
  outp:=jsonb_build_object('ok',true,'stats',CASE p_op
   WHEN 'stats.users' THEN jsonb_build_object('users',(SELECT count(*) FROM public.profiles))
   WHEN 'stats.lives' THEN jsonb_build_object('activeLives',(SELECT count(*) FROM public.lives WHERE is_live))
   WHEN 'stats.feed' THEN jsonb_build_object('activePosts',(SELECT count(*) FROM public.social_videos WHERE is_active))
   WHEN 'stats.gifts' THEN jsonb_build_object('activeGifts',(SELECT count(*) FROM public.live_gifts WHERE is_active),'sends',(SELECT count(*) FROM public.live_gift_sends))
   ELSE jsonb_build_object('users',(SELECT count(*) FROM public.profiles),'activeLives',(SELECT count(*) FROM public.lives WHERE is_live),'activePosts',(SELECT count(*) FROM public.social_videos WHERE is_active),'activeGifts',(SELECT count(*) FROM public.live_gifts WHERE is_active)) END);
 ELSIF p_op IN ('users.list','users.get','lives.list','lives.get','feed.list','feed.get','gifts.list','gifts.get','reports.list','notifications.list') THEN
  -- All branches have the same safe projection shape. Limit is applied in each branch before union.
  WITH selected AS (
   (SELECT id,to_jsonb(x) AS item FROM (SELECT id,display_name,CASE WHEN avatar_url ~ '^https://' AND avatar_url !~ '[?#]' THEN avatar_url END AS avatar_url,status,is_banned,created_at FROM public.profiles WHERE p_op IN ('users.list','users.get') AND (p_id IS NULL OR id=p_id) AND (p_cursor IS NULL OR id>p_cursor) AND (p_search IS NULL OR strpos(lower(coalesce(display_name,'')),lower(p_search))>0) ORDER BY id LIMIT 51)x)
   UNION ALL
   (SELECT id,to_jsonb(x) FROM (SELECT id,title,CASE WHEN cover_url ~ '^https://' AND cover_url !~ '[?#]' THEN cover_url END AS cover_url,is_live,viewers_count,started_at,ended_at FROM public.lives WHERE p_op IN ('lives.list','lives.get') AND (p_id IS NULL OR id=p_id) AND (p_cursor IS NULL OR id>p_cursor) AND (p_filter IS NULL OR is_live=(p_filter='active')) ORDER BY id LIMIT 51)x)
   UNION ALL
   (SELECT id,to_jsonb(x) FROM (SELECT id,description,CASE WHEN video_url ~ '^https://' AND video_url !~ '[?#]' THEN video_url END AS video_url,CASE WHEN thumbnail_url ~ '^https://' AND thumbnail_url !~ '[?#]' THEN thumbnail_url END AS thumbnail_url,is_active,is_featured,views_count,likes_count,created_at FROM public.social_videos WHERE is_active AND p_op IN ('feed.list','feed.get') AND (p_id IS NULL OR id=p_id) AND (p_cursor IS NULL OR id>p_cursor) ORDER BY id LIMIT 51)x)
   UNION ALL
   (SELECT id,to_jsonb(x) FROM (SELECT id,name,emoji,CASE WHEN image_url ~ '^https://' AND image_url !~ '[?#]' THEN image_url END AS image_url,CASE WHEN video_url ~ '^https://' AND video_url !~ '[?#]' THEN video_url END AS video_url,cost_points,sort_order,is_active,updated_at FROM public.live_gifts WHERE p_op IN ('gifts.list','gifts.get') AND (p_id IS NULL OR id=p_id) AND (p_cursor IS NULL OR id>p_cursor) ORDER BY id LIMIT 51)x)
   UNION ALL
   (SELECT id,to_jsonb(x) FROM (SELECT id,status,created_at FROM public.user_reports WHERE p_op='reports.list' AND (p_cursor IS NULL OR id>p_cursor) AND (p_filter IS NULL OR status=p_filter) ORDER BY id LIMIT 51)x)
   UNION ALL
   (SELECT id,to_jsonb(x) FROM (SELECT id,type,created_at,is_active FROM public.notifications WHERE p_op='notifications.list' AND user_id IS NULL AND (p_cursor IS NULL OR id>p_cursor) ORDER BY id LIMIT 51)x)
  ), page AS (SELECT * FROM selected ORDER BY id LIMIT 50)
  SELECT coalesce(jsonb_agg(item ORDER BY id),'[]'::jsonb),CASE WHEN (SELECT count(*) FROM selected)>50 THEN (SELECT id FROM page ORDER BY id DESC LIMIT 1) END INTO rows_json,next_cursor FROM page;
  IF p_op LIKE '%.get' THEN
   IF jsonb_array_length(rows_json)=0 THEN outp:=jsonb_build_object('status',404,'error','not_found'); ELSE outp:=jsonb_build_object('ok',true,'item',rows_json->0); END IF;
  ELSE outp:=jsonb_build_object('ok',true,'items',rows_json,'nextCursor',next_cursor); END IF;
 ELSIF p_op='audit.list' THEN
  SELECT coalesce(jsonb_agg(to_jsonb(x)),'[]'::jsonb) INTO rows_json FROM (SELECT id,operation,object_id,outcome,created_at FROM public.muse_audit WHERE actor_id=actor AND (p_cursor IS NULL OR id>p_cursor) ORDER BY id LIMIT 51)x;
  outp:=jsonb_build_object('ok',true,'items', (SELECT coalesce(jsonb_agg(value),'[]'::jsonb) FROM (SELECT value FROM jsonb_array_elements(rows_json) LIMIT 50)t), 'nextCursor',CASE WHEN jsonb_array_length(rows_json)>50 THEN rows_json->49->>'id' END);
 ELSIF p_op IN ('visual.current','visual.history') THEN
  SELECT coalesce(jsonb_agg(to_jsonb(x)),'[]'::jsonb) INTO rows_json FROM (SELECT version,config,created_at FROM public.muse_visual_versions ORDER BY version DESC LIMIT 50)x;
  outp:=CASE WHEN p_op='visual.current' THEN jsonb_build_object('ok',true,'current',rows_json->0) ELSE jsonb_build_object('ok',true,'items',rows_json) END;
 ELSIF p_op='visual.drafts' THEN
  SELECT coalesce(jsonb_agg(to_jsonb(x)),'[]'::jsonb) INTO rows_json FROM (SELECT id,payload,revision,created_at,updated_at FROM public.muse_drafts WHERE account_id=actor AND kind='visual' AND (p_cursor IS NULL OR id>p_cursor) ORDER BY id LIMIT 50)x;
  outp:=jsonb_build_object('ok',true,'items',rows_json);
 ELSIF p_op='visual.preview' THEN
  SELECT * INTO d FROM public.muse_drafts WHERE id=p_id AND account_id=actor AND kind='visual';
  IF NOT FOUND THEN outp:=jsonb_build_object('status',404,'error','not_found'); ELSE outp:=jsonb_build_object('ok',true,'preview',d.payload,'revision',d.revision,'rendered',false); END IF;
 ELSIF p_op IN ('visual.create','visual.patch','notification.create','notification.patch') THEN
  kind:=CASE WHEN p_op LIKE 'visual.%' THEN 'visual' ELSE 'notification' END;
  IF p_op LIKE '%.patch' THEN
   SELECT * INTO d FROM public.muse_drafts WHERE id=p_id AND account_id=actor AND muse_drafts.kind=kind FOR UPDATE;
   IF NOT FOUND THEN RETURN jsonb_build_object('status',404,'error','not_found'); END IF;
   IF (p_body->>'revision') IS DISTINCT FROM d.revision::text THEN RETURN jsonb_build_object('status',409,'error','revision_conflict'); END IF;
   prior:=to_jsonb(d); payload:=p_body->'config';
  ELSE payload:=p_body->'config'; END IF;
  IF public.muse_validate_draft(kind,payload) IS NOT TRUE THEN RETURN jsonb_build_object('status',400,'error','invalid_draft'); END IF;
  IF p_op LIKE '%.patch' THEN UPDATE public.muse_drafts SET payload=payload,revision=muse_drafts.revision+1,updated_at=now() WHERE muse_drafts.id=d.id RETURNING * INTO d;
  ELSE INSERT INTO public.muse_drafts(account_id,kind,payload) VALUES(actor,kind,payload) RETURNING * INTO d; END IF;
  obj:=d.id; afterp:=to_jsonb(d); outp:=jsonb_build_object('ok',true,'draft',afterp);
 ELSIF p_op IN ('visual.publish','visual.rollback','notifications.send') THEN
  PERFORM pg_advisory_xact_lock(hashtext('muse_visual_publish')::bigint);
  SELECT max(version) INTO current_version FROM public.muse_visual_versions;
  IF p_op='visual.rollback' THEN
   IF coalesce(p_body->>'version','') !~ '^[1-9][0-9]{0,15}$' THEN RETURN jsonb_build_object('status',400,'error','invalid_version'); END IF;
   SELECT config INTO payload FROM public.muse_visual_versions WHERE version=(p_body->>'version')::bigint;
   IF NOT FOUND THEN RETURN jsonb_build_object('status',404,'error','not_found'); END IF;
  ELSE
   SELECT * INTO d FROM public.muse_drafts WHERE id=p_id AND account_id=actor AND muse_drafts.kind=CASE WHEN p_op='visual.publish' THEN 'visual' ELSE 'notification' END FOR UPDATE;
   IF NOT FOUND THEN RETURN jsonb_build_object('status',404,'error','not_found'); END IF;
   IF (p_body->>'revision') IS DISTINCT FROM d.revision::text THEN RETURN jsonb_build_object('status',409,'error','revision_conflict'); END IF;
   IF EXISTS(SELECT 1 FROM public.muse_pending_actions WHERE draft_id=d.id AND draft_revision=d.revision AND status IN ('pending','executed')) THEN RETURN jsonb_build_object('status',409,'error','already_proposed'); END IF;
   payload:=d.payload;
  END IF;
  INSERT INTO public.muse_pending_actions(account_id,key_id,kind,draft_id,draft_revision,snapshot,base_version)
   VALUES(actor,k.id,p_op,d.id,d.revision,payload,current_version) RETURNING * INTO pa;
  obj:=pa.id; afterp:=to_jsonb(pa); outp:=jsonb_build_object('ok',true,'status',202,'action',afterp);
 ELSIF p_op IN ('pending.list','pending.get') THEN
  SELECT coalesce(jsonb_agg(to_jsonb(x)),'[]'::jsonb) INTO rows_json FROM (SELECT id,kind,draft_id,draft_revision,snapshot,base_version,status,created_at,expires_at,decided_at,result FROM public.muse_pending_actions WHERE (p_owner IS NOT NULL OR account_id=actor) AND (p_id IS NULL OR id=p_id) AND (p_cursor IS NULL OR id>p_cursor) ORDER BY id LIMIT 51)x;
  IF p_op='pending.get' THEN outp:=CASE WHEN jsonb_array_length(rows_json)=0 THEN jsonb_build_object('status',404,'error','not_found') ELSE jsonb_build_object('ok',true,'action',rows_json->0) END;
  ELSE outp:=jsonb_build_object('ok',true,'items',(SELECT coalesce(jsonb_agg(value),'[]'::jsonb) FROM (SELECT value FROM jsonb_array_elements(rows_json) LIMIT 50)t),'nextCursor',CASE WHEN jsonb_array_length(rows_json)>50 THEN rows_json->49->>'id' END); END IF;
 ELSIF p_op IN ('pending.approve','pending.reject') THEN
  PERFORM pg_advisory_xact_lock(hashtext('muse_visual_publish')::bigint);
  SELECT * INTO pa FROM public.muse_pending_actions WHERE id=p_id FOR UPDATE;
  IF NOT FOUND THEN RETURN jsonb_build_object('status',404,'error','not_found'); END IF;
  IF pa.status<>'pending' THEN RETURN jsonb_build_object('status',409,'error','already_decided'); END IF;
  prior:=to_jsonb(pa); obj:=pa.id;
  IF p_op='pending.reject' THEN pa.status:='rejected';
  ELSE
   SELECT max(version) INTO current_version FROM public.muse_visual_versions;
   -- Revoked/expired keys invalidate outstanding proposals. Draft edits invalidate old approvals.
   SELECT * INTO k FROM public.muse_api_keys WHERE id=pa.key_id FOR SHARE;
   SELECT * INTO a FROM public.muse_service_accounts WHERE id=pa.account_id FOR SHARE;
   IF pa.draft_id IS NOT NULL THEN SELECT * INTO d FROM public.muse_drafts WHERE id=pa.draft_id FOR SHARE; END IF;
   IF pa.expires_at<=now() OR k.revoked_at IS NOT NULL OR k.expires_at<=now() OR NOT a.enabled OR
     NOT (CASE WHEN pa.kind LIKE 'visual.%' THEN 'visual.publish' ELSE 'notifications.send' END)=ANY(k.scopes) OR
     (pa.draft_id IS NOT NULL AND d.revision IS DISTINCT FROM pa.draft_revision) OR
     (pa.kind LIKE 'visual.%' AND current_version IS DISTINCT FROM pa.base_version)
   THEN pa.status:='stale';
   ELSIF pa.kind LIKE 'visual.%' THEN
    IF public.muse_validate_draft('visual',pa.snapshot) IS NOT TRUE THEN RETURN jsonb_build_object('status',400,'error','invalid_draft'); END IF;
    INSERT INTO public.muse_visual_versions(config,action_id) VALUES(pa.snapshot,pa.id) RETURNING version INTO new_version;
    pa.status:='executed'; pa.result:=jsonb_build_object('version',new_version);
   ELSIF pa.kind='notifications.send' THEN
    IF public.muse_validate_draft('notification',pa.snapshot) IS NOT TRUE THEN RETURN jsonb_build_object('status',400,'error','invalid_draft'); END IF;
    -- Existing database trigger is the only push dispatcher. No separate FCM call.
    INSERT INTO public.notifications(id,user_id,title,body,type,is_system_protected) VALUES(pa.id,NULL,pa.snapshot->>'title',pa.snapshot->>'body','admin',true);
    pa.status:='executed'; pa.result:=jsonb_build_object('notificationId',pa.id);
   END IF;
  END IF;
  UPDATE public.muse_pending_actions SET status=pa.status,result=pa.result,decided_by=p_owner,decided_at=now() WHERE id=pa.id RETURNING * INTO pa;
  afterp:=to_jsonb(pa); outp:=jsonb_build_object('ok',true,'action',afterp);
 ELSIF p_op='keys.list' THEN
  SELECT coalesce(jsonb_agg(to_jsonb(x)),'[]'::jsonb) INTO rows_json FROM (SELECT id,account_id,name,scopes,expires_at,revoked_at,last_used_at FROM public.muse_api_keys ORDER BY created_at DESC LIMIT 100)x;
  outp:=jsonb_build_object('ok',true,'items',rows_json);
 ELSIF p_op='keys.revoke' THEN
  SELECT * INTO k FROM public.muse_api_keys WHERE id=p_id FOR UPDATE;
  IF NOT FOUND THEN RETURN jsonb_build_object('status',404,'error','not_found'); END IF;
  prior:=jsonb_build_object('revokedAt',k.revoked_at); obj:=k.id;
  UPDATE public.muse_api_keys SET revoked_at=coalesce(revoked_at,now()) WHERE id=k.id RETURNING * INTO k;
  afterp:=jsonb_build_object('revokedAt',k.revoked_at); outp:=jsonb_build_object('ok',true,'id',k.id);
 END IF;
 IF outp IS NULL THEN RETURN jsonb_build_object('status',404,'error','not_found'); END IF;
 IF write_op THEN
  INSERT INTO public.muse_audit(actor_id,key_id,operation,object_id,before_state,after_state,outcome) VALUES(actor,CASE WHEN p_owner IS NULL THEN k.id END,p_op,obj,prior,afterp,coalesce(outp->>'error','accepted'));
  INSERT INTO public.muse_idempotency(actor_id,idem,operation,input,response) VALUES(actor,p_idem,p_op,input_record,outp);
 END IF;
 RETURN outp;
END $$;
REVOKE ALL ON FUNCTION public.muse_admin_dispatch(text,uuid,text,text,uuid,uuid,text,text,jsonb,text) FROM PUBLIC,anon,authenticated;
GRANT EXECUTE ON FUNCTION public.muse_admin_dispatch(text,uuid,text,text,uuid,uuid,text,text,jsonb,text) TO service_role;
NOTIFY pgrst, 'reload schema';
