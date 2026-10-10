-- Afilishop: progressive age assurance, contract 1.
-- Original database only. Install after didit_age_assurance.sql.
-- Additive installation; enable only after deploying both clients and server.
BEGIN;
DO $$ BEGIN
  IF to_regclass('public.account_age_assurance') IS NULL OR
     to_regclass('public.didit_verification_sessions') IS NULL THEN
    RAISE EXCEPTION 'Install the existing age/D idit prerequisites first';
  END IF;
END $$;

CREATE SCHEMA IF NOT EXISTS age_guard;
REVOKE ALL ON SCHEMA age_guard FROM PUBLIC, anon, authenticated;
CREATE TABLE IF NOT EXISTS age_guard.policy (
  singleton boolean PRIMARY KEY DEFAULT true CHECK(singleton),
  enabled boolean NOT NULL DEFAULT false,
  threshold integer NOT NULL DEFAULT 70 CHECK(threshold BETWEEN 70 AND 150),
  weak_cap integer NOT NULL DEFAULT 30 CHECK(weak_cap BETWEEN 0 AND 35),
  review_ttl interval NOT NULL DEFAULT interval '72 hours',
  version integer NOT NULL DEFAULT 1
);
INSERT INTO age_guard.policy(singleton) VALUES(true) ON CONFLICT DO NOTHING;
ALTER TABLE age_guard.policy
 ADD COLUMN IF NOT EXISTS min_observation_days integer NOT NULL DEFAULT 7 CHECK(min_observation_days BETWEEN 0 AND 90),
 ADD COLUMN IF NOT EXISTS min_active_days integer NOT NULL DEFAULT 3 CHECK(min_active_days BETWEEN 0 AND 30);
CREATE TABLE IF NOT EXISTS age_guard.usage_days (
 user_id uuid NOT NULL REFERENCES auth.users ON DELETE CASCADE,
 used_on date NOT NULL DEFAULT current_date,
 first_seen_at timestamptz NOT NULL DEFAULT now(),
 PRIMARY KEY(user_id,used_on)
);
ALTER TABLE age_guard.usage_days ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON age_guard.usage_days FROM PUBLIC,anon,authenticated,service_role;

CREATE TABLE IF NOT EXISTS age_guard.rules (
  code text PRIMARY KEY, family text NOT NULL,
  strong boolean NOT NULL, base_weight integer NOT NULL CHECK(base_weight>=0),
  weight integer NOT NULL CHECK(weight>=0), max_weight integer NOT NULL,
  true_positives integer NOT NULL DEFAULT 0,
  false_positives integer NOT NULL DEFAULT 0,
  version integer NOT NULL DEFAULT 1,
  CHECK(weight BETWEEN base_weight AND max_weight)
);
INSERT INTO age_guard.rules(code,family,strong,base_weight,weight,max_weight) VALUES
 ('confirmed_report','report',true,40,40,50),
 ('explicit_under13','self_age',true,35,35,45),
 ('school_context','context',false,5,5,5),
 ('new_account_context','context',false,5,5,5),
 ('confirmed_minor_interactions','network',false,5,5,5),
 ('username_birth_year','username',false,10,10,10),
 ('restricted18_attempt','restriction',false,0,0,0),
 ('school_hours','schedule',false,0,0,0),
 ('little_adult_activity','activity',false,0,0,0)
 ON CONFLICT(code) DO NOTHING;

ALTER TABLE public.account_age_assurance
 ADD COLUMN IF NOT EXISTS date_of_birth date GENERATED ALWAYS AS (declared_birth_date) STORED,
 ADD COLUMN IF NOT EXISTS age integer,
 ADD COLUMN IF NOT EXISTS age_verification_status text NOT NULL DEFAULT 'pending_birth_date'
   CHECK(age_verification_status IN ('pending_birth_date','self_declared','under_review','document_verified','banned_underage')),
 ADD COLUMN IF NOT EXISTS suspicion_score integer NOT NULL DEFAULT 0 CHECK(suspicion_score BETWEEN 0 AND 200),
 ADD COLUMN IF NOT EXISTS age_verified_at timestamptz,
 ADD COLUMN IF NOT EXISTS verified_birth_date date,
 ADD COLUMN IF NOT EXISTS last_suspicion_check timestamptz,
 ADD COLUMN IF NOT EXISTS verification_requested_at timestamptz,
 ADD COLUMN IF NOT EXISTS ban_reason text;

CREATE TABLE IF NOT EXISTS age_guard.signals (
  user_id uuid NOT NULL REFERENCES auth.users ON DELETE CASCADE,
  rule_code text NOT NULL REFERENCES age_guard.rules,
  source_key text NOT NULL CHECK(length(source_key) BETWEEN 1 AND 160),
  detected_at timestamptz NOT NULL DEFAULT now(),
  expires_at timestamptz NOT NULL DEFAULT now()+interval '30 days',
  active boolean NOT NULL DEFAULT true,
  PRIMARY KEY(user_id,rule_code,source_key)
);
CREATE INDEX IF NOT EXISTS age_signals_active ON age_guard.signals(user_id,expires_at) WHERE active;
CREATE TABLE IF NOT EXISTS age_guard.reviews (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid NOT NULL REFERENCES auth.users ON DELETE CASCADE,
  requested_at timestamptz NOT NULL DEFAULT now(),
  expires_at timestamptz NOT NULL,
  score integer NOT NULL, rules_snapshot jsonb NOT NULL,
  policy_version integer NOT NULL,
  state text NOT NULL DEFAULT 'open' CHECK(state IN ('open','verified','under13','dismissed')),
  resolved_at timestamptz, resolution_reason text
);
CREATE UNIQUE INDEX IF NOT EXISTS one_open_age_review ON age_guard.reviews(user_id) WHERE state='open';
CREATE TABLE IF NOT EXISTS age_guard.events (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  user_id uuid REFERENCES auth.users ON DELETE CASCADE,
  kind text NOT NULL, detail jsonb NOT NULL DEFAULT '{}',
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE IF NOT EXISTS age_guard.reports (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  reporter_id uuid NOT NULL REFERENCES auth.users ON DELETE CASCADE,
  target_id uuid NOT NULL REFERENCES auth.users ON DELETE CASCADE,
  explanation text NOT NULL CHECK(length(explanation) BETWEEN 10 AND 1000),
  state text NOT NULL DEFAULT 'pending' CHECK(state IN ('pending','confirmed','dismissed')),
  created_at timestamptz NOT NULL DEFAULT now(), moderated_at timestamptz,
  UNIQUE(reporter_id,target_id), CHECK(reporter_id<>target_id)
);
CREATE TABLE IF NOT EXISTS age_guard.appeals (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid NOT NULL REFERENCES auth.users ON DELETE CASCADE,
  explanation text NOT NULL CHECK(length(explanation) BETWEEN 10 AND 1000),
  state text NOT NULL DEFAULT 'pending' CHECK(state IN ('pending','resolved')),
  created_at timestamptz NOT NULL DEFAULT now(), resolved_at timestamptz,
  resolution text
);
CREATE UNIQUE INDEX IF NOT EXISTS one_pending_age_appeal ON age_guard.appeals(user_id) WHERE state='pending';
CREATE TABLE IF NOT EXISTS age_guard.attempts (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid NOT NULL REFERENCES auth.users ON DELETE CASCADE,
  review_id uuid NOT NULL REFERENCES age_guard.reviews,
  created_at timestamptz NOT NULL DEFAULT now(),
  session_id uuid UNIQUE, result text,
  completed_at timestamptz
);
CREATE INDEX IF NOT EXISTS age_attempts_rate ON age_guard.attempts(user_id,created_at DESC);
ALTER TABLE public.didit_verification_sessions ADD COLUMN IF NOT EXISTS progressive_attempt_id uuid REFERENCES age_guard.attempts;
CREATE TABLE IF NOT EXISTS age_guard.feedback (
  review_id uuid PRIMARY KEY REFERENCES age_guard.reviews ON DELETE CASCADE,
  user_id uuid NOT NULL UNIQUE REFERENCES auth.users ON DELETE CASCADE,
  outcome text NOT NULL CHECK(outcome IN ('under13','eligible')),
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE IF NOT EXISTS age_guard.weight_history (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  code text NOT NULL, old_weight integer NOT NULL, new_weight integer NOT NULL,
  true_positives integer NOT NULL, false_positives integer NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE IF NOT EXISTS age_guard.verified_identities (
  identity_hmac text NOT NULL CHECK(identity_hmac ~ '^[0-9a-f]{64}$'),
  user_id uuid NOT NULL REFERENCES auth.users ON DELETE CASCADE,
  verified_birth_date date NOT NULL,
  session_id uuid NOT NULL UNIQUE REFERENCES public.didit_verification_sessions,
  created_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY(identity_hmac,user_id)
);
-- Private schema is not exposed by PostgREST. Defense in depth: no client grants + RLS.
DO $$ DECLARE r record; BEGIN
 FOR r IN SELECT tablename FROM pg_tables WHERE schemaname='age_guard' LOOP
  EXECUTE format('ALTER TABLE age_guard.%I ENABLE ROW LEVEL SECURITY',r.tablename);
 END LOOP;
END $$;
REVOKE ALL ON ALL TABLES IN SCHEMA age_guard FROM PUBLIC,anon,authenticated;
REVOKE ALL ON ALL SEQUENCES IN SCHEMA age_guard FROM PUBLIC,anon,authenticated;
ALTER DEFAULT PRIVILEGES IN SCHEMA age_guard REVOKE EXECUTE ON FUNCTIONS FROM PUBLIC;

CREATE OR REPLACE FUNCTION age_guard.years(_dob date, _today date DEFAULT current_date)
RETURNS integer LANGUAGE sql IMMUTABLE SET search_path='' AS $$
 SELECT CASE WHEN _dob IS NULL OR _dob>_today THEN NULL
 ELSE extract(year FROM age(_today,_dob))::integer END
$$;
CREATE OR REPLACE FUNCTION age_guard.enabled()
RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER SET search_path='' AS $$
 SELECT enabled FROM age_guard.policy WHERE singleton
$$;
-- Preserve the owner's existing exemption using the protected role table only.
CREATE OR REPLACE FUNCTION age_guard.owner_exempt(_user uuid)
RETURNS boolean LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path='' AS $$
DECLARE result boolean:=false; BEGIN
 IF to_regclass('public.user_roles') IS NOT NULL THEN
  EXECUTE 'SELECT EXISTS(SELECT 1 FROM public.user_roles r WHERE to_jsonb(r)->>''user_id''=$1 AND to_jsonb(r)->>''role''=''admin'')'
   INTO result USING _user::text;
 END IF;
 RETURN result;
END $$;
CREATE OR REPLACE FUNCTION age_guard.refresh(_user uuid)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE a public.account_age_assurance; n integer; BEGIN
 PERFORM pg_advisory_xact_lock(hashtextextended(_user::text,20261008));
 SELECT * INTO a FROM public.account_age_assurance WHERE user_id=_user FOR UPDATE;
 IF NOT FOUND THEN
  INSERT INTO public.account_age_assurance(user_id) VALUES(_user) RETURNING * INTO a;
 END IF;
 n:=age_guard.years(coalesce(a.verified_birth_date,a.declared_birth_date));
 UPDATE public.account_age_assurance SET age=n,
   age_band=CASE WHEN n IS NULL THEN 'unknown' WHEN n<13 THEN 'under_13'
     WHEN n<18 THEN 'teen_13_17' ELSE 'adult_18_plus' END,
   age_verification_status=CASE
     WHEN a.age_verification_status='banned_underage' THEN 'banned_underage'
     WHEN a.declared_birth_date IS NULL THEN 'pending_birth_date'
     WHEN n IS NULL THEN 'pending_birth_date'
     WHEN n<13 AND a.age_verification_status<>'under_review' THEN 'banned_underage'
     WHEN a.age_verification_status='pending_birth_date' THEN
       CASE WHEN (a.verified_birth_date IS NOT NULL AND a.age_verified_at IS NOT NULL)
        OR (a.status='verified_18_plus' AND a.verification_provider LIKE 'didit:%'
         AND a.verified_at IS NOT NULL) THEN 'document_verified' ELSE 'self_declared' END
     ELSE a.age_verification_status END,
   age_verified_at=coalesce(a.age_verified_at,CASE WHEN a.status='verified_18_plus'
    AND a.verification_provider LIKE 'didit:%' THEN a.verified_at END),
   ban_reason=CASE WHEN n<13 THEN coalesce(a.ban_reason,'declared_under13') ELSE a.ban_reason END
 WHERE user_id=_user;
END $$;

CREATE OR REPLACE FUNCTION age_guard.allowed(_user uuid,_adult boolean DEFAULT false,_read boolean DEFAULT false)
RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER SET search_path='' AS $$
 SELECT coalesce(EXISTS(SELECT 1 FROM public.account_age_assurance a
  WHERE a.user_id=_user AND a.declared_birth_date IS NOT NULL
   AND age_guard.years(coalesce(a.verified_birth_date,a.declared_birth_date))>=CASE WHEN _adult THEN 18 ELSE 13 END
   AND a.age_verification_status IN ('self_declared','document_verified',CASE WHEN _read OR age_guard.owner_exempt(_user) THEN 'under_review' ELSE '' END)),false)
$$;
CREATE OR REPLACE FUNCTION public.social_features_allowed(_user_id uuid)
RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER SET search_path='' AS $$
 SELECT coalesce((auth.role()='service_role' OR auth.uid()=_user_id) AND
 CASE WHEN age_guard.enabled() THEN age_guard.allowed(_user_id)
 ELSE EXISTS(SELECT 1 FROM public.account_age_assurance WHERE user_id=_user_id AND status='verified_18_plus' AND age_band='adult_18_plus') END,false)
$$;
CREATE OR REPLACE FUNCTION public.adult_features_allowed(_user_id uuid)
RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER SET search_path='' AS $$
 SELECT coalesce((auth.role()='service_role' OR auth.uid()=_user_id) AND
 CASE WHEN age_guard.enabled() THEN age_guard.allowed(_user_id,true)
 ELSE EXISTS(SELECT 1 FROM public.account_age_assurance WHERE user_id=_user_id AND status='verified_18_plus' AND age_band='adult_18_plus') END,false)
$$;
CREATE OR REPLACE FUNCTION public.progressive_age_read_allowed()
RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER SET search_path='' AS $$
 SELECT NOT age_guard.enabled() OR age_guard.allowed(auth.uid(),false,true)
$$;

-- Server time only; polling many times on one day cannot accelerate observation.
CREATE OR REPLACE FUNCTION age_guard.observe_usage(_user uuid)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
BEGIN
 IF auth.role() IS DISTINCT FROM 'authenticated' OR auth.uid() IS DISTINCT FROM _user THEN RETURN; END IF;
 IF NOT EXISTS(SELECT 1 FROM public.account_age_assurance WHERE user_id=_user
   AND age_guard.years(declared_birth_date)>=13 AND age_verification_status IN ('self_declared','under_review')) THEN RETURN; END IF;
 INSERT INTO age_guard.usage_days(user_id) VALUES(_user) ON CONFLICT DO NOTHING;
END $$;
CREATE OR REPLACE FUNCTION age_guard.observation_ready(_user uuid)
RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER SET search_path='' AS $$
 SELECT CASE WHEN p.min_active_days=0 AND p.min_observation_days=0 THEN true ELSE
  coalesce((SELECT count(*)>=p.min_active_days AND min(first_seen_at)<=now()-make_interval(days=>p.min_observation_days)
   FROM age_guard.usage_days WHERE user_id=_user),false) END FROM age_guard.policy p WHERE singleton
$$;

-- Recomputes, never increments an arbitrary client-supplied total. One weight per rule.
CREATE OR REPLACE FUNCTION age_guard.recompute(_user uuid)
RETURNS integer LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE a public.account_age_assurance; p age_guard.policy; total integer;
 strong_families integer; snapshot jsonb; BEGIN
 PERFORM age_guard.refresh(_user);
 SELECT * INTO a FROM public.account_age_assurance WHERE user_id=_user FOR UPDATE;
 SELECT * INTO p FROM age_guard.policy WHERE singleton;
 SELECT coalesce(sum(weight) FILTER(WHERE strong),0)+least(p.weak_cap,coalesce(sum(weight) FILTER(WHERE NOT strong),0)),
   count(DISTINCT family) FILTER(WHERE strong),coalesce(jsonb_object_agg(code,weight),'{}')
 INTO total,strong_families,snapshot FROM age_guard.rules r WHERE EXISTS(
   SELECT 1 FROM age_guard.signals s WHERE s.user_id=_user AND s.rule_code=r.code AND s.active AND s.expires_at>now());
 -- The public score reaches the threshold only with independent strong evidence.
 IF strong_families<2 THEN total:=least(total,p.threshold-1); END IF;
 IF a.age_verification_status IN ('document_verified','banned_underage','pending_birth_date') THEN total:=0; END IF;
 UPDATE public.account_age_assurance SET suspicion_score=total,last_suspicion_check=now() WHERE user_id=_user;
 IF p.enabled AND total>=p.threshold AND strong_families>=2 AND a.age_verification_status='self_declared' AND age_guard.observation_ready(_user) AND NOT age_guard.owner_exempt(_user) THEN
  INSERT INTO age_guard.reviews(user_id,expires_at,score,rules_snapshot,policy_version)
   VALUES(_user,now()+p.review_ttl,total,snapshot,p.version);
  UPDATE public.account_age_assurance SET age_verification_status='under_review',verification_requested_at=now() WHERE user_id=_user;
  INSERT INTO age_guard.events(user_id,kind,detail) VALUES(_user,'review_requested',jsonb_build_object('score',total,'rules',snapshot));
 END IF;
 RETURN total;
END $$;

-- Existing users' network interactions may be contextual evidence, never strong proof.
CREATE OR REPLACE FUNCTION age_guard.observe_follow()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE d jsonb; u uuid; count_minors integer; BEGIN
 d:=CASE WHEN TG_OP='DELETE' THEN to_jsonb(OLD) ELSE to_jsonb(NEW) END;
 u:=coalesce(d->>'follower_id',d->>'user_id')::uuid;
 IF u IS NULL THEN RETURN NULL; END IF;
 EXECUTE 'SELECT count(DISTINCT to_jsonb(f)->>''following_id'') FROM public.user_follows f
  JOIN public.account_age_assurance a ON a.user_id::text=to_jsonb(f)->>''following_id''
  WHERE coalesce(to_jsonb(f)->>''follower_id'',to_jsonb(f)->>''user_id'')=$1
    AND a.ban_reason=''document_confirmed_under13'' AND age_guard.years(a.verified_birth_date)<13'
  INTO count_minors USING u::text;
 PERFORM age_guard.signal(u,'confirmed_minor_interactions','follows',count_minors>=3);
 RETURN NULL;
END $$;
DO $$ BEGIN
 IF EXISTS(SELECT 1 FROM pg_class WHERE oid=to_regclass('public.user_follows') AND relkind IN ('r','p')) THEN
  DROP TRIGGER IF EXISTS age_guard_follow ON public.user_follows;
  CREATE TRIGGER age_guard_follow AFTER INSERT OR UPDATE OR DELETE ON public.user_follows
   FOR EACH ROW EXECUTE FUNCTION age_guard.observe_follow();
 END IF;
END $$;
CREATE OR REPLACE FUNCTION age_guard.signal(_user uuid,_rule text,_source text,_active boolean DEFAULT true)
RETURNS integer LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
BEGIN
 PERFORM pg_advisory_xact_lock(hashtextextended(_user::text,20261008));
 INSERT INTO age_guard.signals(user_id,rule_code,source_key,active) VALUES(_user,_rule,_source,_active)
 ON CONFLICT(user_id,rule_code,source_key) DO UPDATE SET active=excluded.active,detected_at=now(),expires_at=now()+interval '30 days';
 RETURN age_guard.recompute(_user);
END $$;

CREATE OR REPLACE FUNCTION public.progressive_age_snapshot()
RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE a public.account_age_assurance; r age_guard.reviews; BEGIN
 IF auth.uid() IS NULL THEN RAISE EXCEPTION 'authentication_required' USING errcode='42501'; END IF;
 IF age_guard.enabled() THEN
  PERFORM age_guard.observe_usage(auth.uid());
  PERFORM age_guard.recompute(auth.uid());
 END IF;
 SELECT * INTO a FROM public.account_age_assurance WHERE user_id=auth.uid();
 SELECT * INTO r FROM age_guard.reviews WHERE user_id=auth.uid() AND state='open';
 RETURN coalesce(to_jsonb(a),'{}')||jsonb_build_object('enabled',age_guard.enabled(),'contract_version',1,
  'social_allowed',public.social_features_allowed(auth.uid()),'adult_allowed',public.adult_features_allowed(auth.uid()),
  'read_allowed',public.progressive_age_read_allowed(),'review_id',r.id,'review_expires_at',r.expires_at,
  'review_expired',coalesce(r.expires_at<=now(),false));
END $$;
CREATE OR REPLACE FUNCTION public.progressive_declare_birth_date(_birth_date date)
RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
BEGIN
 IF auth.uid() IS NULL THEN RAISE EXCEPTION 'authentication_required' USING errcode='42501'; END IF;
 -- Retains the existing immutable DOB and legacy behavior while flag is off.
 PERFORM public.set_declared_birth_date(_birth_date);
 IF age_guard.enabled() THEN
  PERFORM age_guard.refresh(auth.uid());
  UPDATE public.account_age_assurance SET last_suspicion_check=now() WHERE user_id=auth.uid();
 END IF;
 RETURN public.progressive_age_snapshot();
END $$;
CREATE OR REPLACE FUNCTION public.report_underage_account(_target uuid,_explanation text)
RETURNS uuid LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE rid uuid; BEGIN
 IF NOT public.social_features_allowed(auth.uid()) THEN RAISE EXCEPTION 'age_access_denied' USING errcode='42501'; END IF;
 PERFORM pg_advisory_xact_lock(hashtextextended(auth.uid()::text,20261009));
 IF (SELECT count(*) FROM age_guard.reports WHERE reporter_id=auth.uid() AND created_at>now()-interval '24 hours')>=5 THEN
  RAISE EXCEPTION 'report_rate_limited' USING errcode='22023';
 END IF;
 INSERT INTO age_guard.reports(reporter_id,target_id,explanation) VALUES(auth.uid(),_target,btrim(_explanation))
 ON CONFLICT(reporter_id,target_id) DO UPDATE SET explanation=age_guard.reports.explanation RETURNING id INTO rid;
 RETURN rid;
END $$;
CREATE OR REPLACE FUNCTION public.appeal_age_decision(_explanation text)
RETURNS uuid LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE rid uuid; BEGIN
 IF auth.uid() IS NULL THEN RAISE EXCEPTION 'authentication_required' USING errcode='42501'; END IF;
 INSERT INTO age_guard.appeals(user_id,explanation) VALUES(auth.uid(),btrim(_explanation))
 ON CONFLICT(user_id) WHERE state='pending' DO UPDATE SET explanation=age_guard.appeals.explanation RETURNING id INTO rid;
 RETURN rid;
END $$;
-- Reuse the app's existing report menu and existing user_reports insert.
CREATE OR REPLACE FUNCTION age_guard.observe_report()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE d jsonb:=to_jsonb(NEW); reporter uuid; target uuid; description text; BEGIN
 IF NOT age_guard.enabled() THEN RETURN NULL; END IF;
 description:=coalesce(d->>'reason','');
 IF lower(description) NOT LIKE '%conta de menor de 13 anos%' THEN RETURN NULL; END IF;
 reporter:=(d->>'reporter_id')::uuid; target:=(d->>'reported_user_id')::uuid;
 IF reporter IS NULL OR target IS NULL OR reporter=target THEN RAISE EXCEPTION 'invalid_report'; END IF;
 IF auth.role()='authenticated' AND reporter IS DISTINCT FROM auth.uid() THEN RAISE EXCEPTION 'reporter_mismatch' USING errcode='42501'; END IF;
 IF NOT age_guard.allowed(reporter) THEN RAISE EXCEPTION 'age_access_denied' USING errcode='42501'; END IF;
 PERFORM pg_advisory_xact_lock(hashtextextended(reporter::text,20261009));
 IF NOT EXISTS(SELECT 1 FROM age_guard.reports WHERE reporter_id=reporter AND target_id=target) AND
  (SELECT count(*) FROM age_guard.reports WHERE reporter_id=reporter AND created_at>now()-interval '24 hours')>=5 THEN
   RAISE EXCEPTION 'report_rate_limited'; END IF;
 INSERT INTO age_guard.reports(reporter_id,target_id,explanation) VALUES(reporter,target,left(description,1000)) ON CONFLICT DO NOTHING;
 RETURN NULL;
END $$;
DO $$ BEGIN
 IF EXISTS(SELECT 1 FROM pg_class WHERE oid=to_regclass('public.user_reports') AND relkind IN ('r','p')) THEN
  DROP TRIGGER IF EXISTS age_guard_report ON public.user_reports;
  CREATE TRIGGER age_guard_report AFTER INSERT ON public.user_reports FOR EACH ROW EXECUTE FUNCTION age_guard.observe_report();
 END IF;
END $$;

-- Backend only. Raw reports never call signal(). Moderator must examine the evidence.
CREATE OR REPLACE FUNCTION public.moderate_age_report(_report uuid,_confirmed boolean)
RETURNS integer LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE r age_guard.reports; BEGIN
 IF auth.role() IS DISTINCT FROM 'service_role' THEN RAISE EXCEPTION 'service_required' USING errcode='42501'; END IF;
 SELECT * INTO r FROM age_guard.reports WHERE id=_report;
 IF NOT FOUND THEN RAISE EXCEPTION 'report_not_found'; END IF;
 PERFORM pg_advisory_xact_lock(hashtextextended(r.target_id::text,20261008));
 UPDATE age_guard.reports SET state=CASE WHEN _confirmed THEN 'confirmed' ELSE 'dismissed' END,moderated_at=now() WHERE id=_report;
 -- Same source for all reports: brigading never multiplies points.
 RETURN age_guard.signal(r.target_id,'confirmed_report','moderated_reports',EXISTS(
  SELECT 1 FROM age_guard.reports WHERE target_id=r.target_id AND state='confirmed' AND moderated_at>now()-interval '30 days'));
END $$;
CREATE OR REPLACE FUNCTION public.record_age_signal(_user uuid,_rule text,_source text,_active boolean DEFAULT true)
RETURNS integer LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
BEGIN
 IF auth.role() IS DISTINCT FROM 'service_role' THEN RAISE EXCEPTION 'service_required' USING errcode='42501'; END IF;
 IF _rule IN ('confirmed_report','explicit_under13','username_birth_year','school_context','new_account_context') THEN
  RAISE EXCEPTION 'use_moderation_or_content_observer';
 END IF;
 RETURN age_guard.signal(_user,_rule,_source,_active);
END $$;
CREATE OR REPLACE FUNCTION public.dismiss_age_review(_review uuid,_reason text)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE r age_guard.reviews; BEGIN
 IF auth.role() IS DISTINCT FROM 'service_role' THEN RAISE EXCEPTION 'service_required' USING errcode='42501'; END IF;
 SELECT * INTO r FROM age_guard.reviews WHERE id=_review;
 IF NOT FOUND THEN RAISE EXCEPTION 'review_not_found'; END IF;
 PERFORM pg_advisory_xact_lock(hashtextextended(r.user_id::text,20261008));
 IF length(btrim(_reason))<10 THEN RAISE EXCEPTION 'reason_required'; END IF;
 IF r.state<>'open' THEN RETURN; END IF;
 IF NOT age_guard.years((SELECT coalesce(verified_birth_date,declared_birth_date) FROM public.account_age_assurance WHERE user_id=r.user_id))>=13 THEN
  RAISE EXCEPTION 'document_required_for_birth_date_appeal'; END IF;
 UPDATE age_guard.reviews SET state='dismissed',resolved_at=now(),resolution_reason=left(_reason,1000) WHERE id=_review;
 UPDATE age_guard.signals SET active=false WHERE user_id=r.user_id;
 UPDATE public.account_age_assurance SET age_verification_status='self_declared',suspicion_score=0 WHERE user_id=r.user_id;
 -- A dismissal has no verified age label and is not used as training truth.
 INSERT INTO age_guard.events(user_id,kind,detail) VALUES(r.user_id,'review_dismissed',jsonb_build_object('review_id',_review,'reason',left(_reason,1000)));
END $$;
CREATE OR REPLACE FUNCTION public.resolve_age_appeal(_appeal uuid,_allow_verification boolean,_reason text)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE a age_guard.appeals; BEGIN
 IF auth.role() IS DISTINCT FROM 'service_role' THEN RAISE EXCEPTION 'service_required' USING errcode='42501'; END IF;
 SELECT * INTO a FROM age_guard.appeals WHERE id=_appeal;
 IF NOT FOUND THEN RAISE EXCEPTION 'appeal_not_found'; END IF;
 PERFORM pg_advisory_xact_lock(hashtextextended(a.user_id::text,20261008));
 IF length(btrim(_reason))<10 THEN RAISE EXCEPTION 'reason_required'; END IF;
 SELECT * INTO a FROM age_guard.appeals WHERE id=_appeal FOR UPDATE;
 IF a.state<>'pending' THEN RETURN; END IF;
 IF _allow_verification THEN
  INSERT INTO age_guard.reviews(user_id,expires_at,score,rules_snapshot,policy_version)
   VALUES(a.user_id,now()+interval '72 hours',0,'{}',(SELECT version FROM age_guard.policy))
   ON CONFLICT(user_id) WHERE state='open' DO NOTHING;
  UPDATE public.account_age_assurance SET age_verification_status='under_review',verification_requested_at=now() WHERE user_id=a.user_id;
 END IF;
 UPDATE age_guard.appeals SET state='resolved',resolved_at=now(),resolution=left(_reason,1000) WHERE id=_appeal;
 INSERT INTO age_guard.events(user_id,kind,detail) VALUES(a.user_id,'appeal_resolved',jsonb_build_object('appeal_id',_appeal,'verification_allowed',_allow_verification,'reason',left(_reason,1000)));
END $$;
CREATE OR REPLACE FUNCTION public.age_moderation_queue()
RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
BEGIN
 IF auth.role() IS DISTINCT FROM 'service_role' THEN RAISE EXCEPTION 'service_required' USING errcode='42501'; END IF;
 RETURN jsonb_build_object('reports',coalesce((SELECT jsonb_agg(to_jsonb(q)) FROM
  (SELECT * FROM age_guard.reports WHERE state='pending' ORDER BY created_at LIMIT 50) q),'[]'),
  'appeals',coalesce((SELECT jsonb_agg(to_jsonb(q)) FROM
  (SELECT * FROM age_guard.appeals WHERE state='pending' ORDER BY created_at LIMIT 50) q),'[]'),
  'reviews',coalesce((SELECT jsonb_agg(to_jsonb(q)) FROM
  (SELECT * FROM age_guard.reviews WHERE state='open' ORDER BY requested_at LIMIT 50) q),'[]'),
  'rules',(SELECT jsonb_agg(to_jsonb(r)) FROM age_guard.rules r));
END $$;
CREATE OR REPLACE FUNCTION public.register_verified_age_identity(_user uuid,_session uuid,_identity_hmac text)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE dob date; prior integer; BEGIN
 IF auth.role() IS DISTINCT FROM 'service_role' THEN RAISE EXCEPTION 'service_required' USING errcode='42501'; END IF;
 IF NOT age_guard.enabled() THEN RETURN; END IF;
 SELECT a.verified_birth_date INTO dob FROM public.account_age_assurance a JOIN age_guard.attempts t
  ON t.user_id=a.user_id WHERE a.user_id=_user AND t.session_id=_session AND t.result='approved';
 IF dob IS NULL THEN RETURN; END IF;
 SELECT count(*) INTO prior FROM age_guard.verified_identities WHERE identity_hmac=_identity_hmac AND user_id<>_user;
 INSERT INTO age_guard.verified_identities(identity_hmac,user_id,verified_birth_date,session_id)
  VALUES(_identity_hmac,_user,dob,_session) ON CONFLICT(identity_hmac,user_id) DO NOTHING;
 IF FOUND AND prior>0 THEN
  INSERT INTO age_guard.events(user_id,kind,detail) VALUES(_user,'verified_identity_reused',jsonb_build_object('other_accounts',prior));
 END IF;
 -- Reuse alone is not age proof. The Approved DOB already blocks all confirmed under13 accounts.
END $$;
CREATE OR REPLACE FUNCTION age_guard.maintenance()
RETURNS integer LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE u uuid; count_users integer:=0; BEGIN
 IF NOT age_guard.enabled() THEN RETURN 0; END IF;
 FOR u IN SELECT user_id FROM public.account_age_assurance LOOP
  PERFORM age_guard.recompute(u); count_users:=count_users+1;
 END LOOP;
 DELETE FROM age_guard.signals WHERE expires_at<now()-interval '30 days';
 DELETE FROM age_guard.events WHERE created_at<now()-interval '90 days';
 DELETE FROM age_guard.reports WHERE state<>'pending' AND moderated_at<now()-interval '90 days';
 DELETE FROM age_guard.verified_identities WHERE created_at<now()-interval '90 days';
 RETURN count_users;
END $$;

-- Conservative text scanner. No fuzzy NLP, no school-year-to-age assumptions.
CREATE OR REPLACE FUNCTION age_guard.scan_text(_user uuid,_source text,_text text,_username text DEFAULT '')
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE t text:=lower(left(coalesce(_text,''),4000)); explicit boolean:=false;
 m text[]; y integer; weak_year boolean:=false; context boolean; created timestamptz;
BEGIN
 -- Quote/third-party contexts require manual assessment; they do not score automatically.
 IF t !~ '(meu filho|minha filha|meu aluno|minha aluna|personagem|citação|citacao|anos de|n[aã]o tenho|se eu|exemplo|brincadeira|fic[cç][aã]o|"|“|”|«|»)' THEN
  FOR m IN SELECT regexp_matches(t,'\m(tenho|eu tenho|estou com)\s+([0-9]{1,2})\s+anos\M','g') LOOP
   IF m[2]::integer BETWEEN 1 AND 12 THEN explicit:=true; END IF;
  END LOOP;
  FOR m IN SELECT regexp_matches(t,'\m(nasci em|sou de)\s+((19|20)[0-9]{2})\M','g') LOOP
   y:=m[2]::integer;
   -- If even Jan 1 of that birth year is under 13, there is no birthday ambiguity.
   IF y<=extract(year FROM current_date) AND age_guard.years(make_date(y,1,1)) BETWEEN 1 AND 12 THEN explicit:=true; END IF;
  END LOOP;
 END IF;
 FOR m IN SELECT regexp_matches(lower(_username),'((19|20)[0-9]{2})','g') LOOP
  y:=m[1]::integer;
  IF y<=extract(year FROM current_date) AND age_guard.years(make_date(y,1,1)) BETWEEN 1 AND 12 THEN weak_year:=true; END IF;
 END LOOP;
 context:=t ~ '\m(recreio|ensino fundamental|escola|prova amanhã|prova amanha)\M';
 SELECT created_at INTO created FROM auth.users WHERE id=_user;
 PERFORM age_guard.signal(_user,'explicit_under13',_source,explicit);
 PERFORM age_guard.signal(_user,'school_context',_source,context);
 PERFORM age_guard.signal(_user,'new_account_context',_source,context AND created>now()-interval '7 days');
 IF _source='profile' THEN PERFORM age_guard.signal(_user,'username_birth_year',_source,weak_year); END IF;
END $$;
CREATE OR REPLACE FUNCTION age_guard.observe_content()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE d jsonb; u uuid; source text; BEGIN
 d:=CASE WHEN TG_OP='DELETE' THEN to_jsonb(OLD) ELSE to_jsonb(NEW) END;
 IF TG_OP='UPDATE' AND
  jsonb_build_array(d->'bio',d->'display_name',d->'username',d->'description',d->'caption')
   IS NOT DISTINCT FROM
  jsonb_build_array(to_jsonb(OLD)->'bio',to_jsonb(OLD)->'display_name',to_jsonb(OLD)->'username',to_jsonb(OLD)->'description',to_jsonb(OLD)->'caption') THEN RETURN NULL; END IF;
 IF TG_TABLE_NAME='profiles' THEN u:=coalesce(d->>'user_id',d->>'id')::uuid; source:='profile';
 ELSE u:=coalesce(d->>'user_id',d->>'author_id')::uuid; source:='video:'||(d->>'id'); END IF;
 IF u IS NULL THEN RETURN NULL; END IF;
 IF TG_OP='DELETE' THEN
  UPDATE age_guard.signals SET active=false WHERE user_id=u AND source_key=source;
  PERFORM age_guard.recompute(u);
 ELSE
  PERFORM age_guard.scan_text(u,source,coalesce(d->>'bio','')||' '||coalesce(d->>'display_name','')||' '||coalesce(d->>'description','')||' '||coalesce(d->>'caption',''),coalesce(d->>'username',''));
 END IF;
 RETURN NULL;
END $$;
DO $$ DECLARE t text; BEGIN
 FOREACH t IN ARRAY ARRAY['profiles','social_videos'] LOOP
  IF EXISTS(SELECT 1 FROM pg_class WHERE oid=to_regclass('public.'||t) AND relkind IN ('r','p')) THEN
   EXECUTE format('DROP TRIGGER IF EXISTS age_guard_observe ON public.%I',t);
   EXECUTE format('CREATE TRIGGER age_guard_observe AFTER INSERT OR UPDATE OR DELETE ON public.%I FOR EACH ROW EXECUTE FUNCTION age_guard.observe_content()',t);
  END IF;
 END LOOP;
END $$;

CREATE OR REPLACE FUNCTION public.reserve_progressive_age_attempt(_user uuid)
RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE r age_guard.reviews; a public.account_age_assurance; attempt uuid;
BEGIN
 IF auth.role() IS DISTINCT FROM 'service_role' THEN RAISE EXCEPTION 'service_required' USING errcode='42501'; END IF;
 IF NOT age_guard.enabled() THEN RETURN jsonb_build_object('enabled',false); END IF;
 PERFORM age_guard.refresh(_user);
 SELECT * INTO a FROM public.account_age_assurance WHERE user_id=_user;
 IF a.age_verification_status<>'under_review' THEN
  RETURN jsonb_build_object('enabled',true,'error',CASE WHEN a.age_verification_status='banned_underage' THEN 'banned_underage'
    WHEN a.declared_birth_date IS NULL THEN 'birth_date_required' ELSE 'verification_not_required' END);
 END IF;
 SELECT * INTO r FROM age_guard.reviews WHERE user_id=_user AND state='open' FOR UPDATE;
 IF NOT FOUND THEN RAISE EXCEPTION 'review_missing'; END IF;
 IF (SELECT count(*) FROM age_guard.attempts WHERE user_id=_user AND created_at>now()-interval '24 hours')>=3 THEN
  RETURN jsonb_build_object('enabled',true,'error','verification_rate_limited');
 END IF;
 IF EXISTS(SELECT 1 FROM age_guard.attempts WHERE user_id=_user AND completed_at IS NULL AND created_at>now()-interval '15 minutes') THEN
  RETURN jsonb_build_object('enabled',true,'error','verification_already_started');
 END IF;
 UPDATE age_guard.reviews SET expires_at=now()+(SELECT review_ttl FROM age_guard.policy) WHERE id=r.id;
 INSERT INTO age_guard.attempts(user_id,review_id) VALUES(_user,r.id) RETURNING id INTO attempt;
 RETURN jsonb_build_object('enabled',true,'attempt_id',attempt,'review_id',r.id);
END $$;
CREATE OR REPLACE FUNCTION public.bind_progressive_age_session(_attempt uuid,_session uuid)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE a age_guard.attempts; previous age_guard.attempts; BEGIN
 IF auth.role() IS DISTINCT FROM 'service_role' THEN RAISE EXCEPTION 'service_required' USING errcode='42501'; END IF;
 SELECT * INTO a FROM age_guard.attempts WHERE id=_attempt FOR UPDATE;
 IF NOT FOUND OR NOT EXISTS(SELECT 1 FROM public.didit_verification_sessions WHERE session_id=_session AND user_id=a.user_id) THEN
  RAISE EXCEPTION 'session_binding_invalid'; END IF;
 IF a.session_id IS NOT NULL AND a.session_id<>_session THEN RAISE EXCEPTION 'attempt_already_bound'; END IF;
 SELECT * INTO previous FROM age_guard.attempts WHERE session_id=_session FOR UPDATE;
 IF FOUND AND previous.id<>a.id THEN
  IF previous.user_id<>a.user_id OR previous.review_id<>a.review_id OR (previous.completed_at IS NOT NULL AND previous.result<>'client_cancelled') THEN
   RAISE EXCEPTION 'session_reused_after_completion'; END IF;
  UPDATE age_guard.attempts SET session_id=NULL,completed_at=now(),result='superseded' WHERE id=previous.id;
 END IF;
 UPDATE age_guard.attempts SET session_id=_session WHERE id=_attempt;
 UPDATE public.didit_verification_sessions SET progressive_attempt_id=_attempt WHERE session_id=_session;
END $$;
CREATE OR REPLACE FUNCTION public.cancel_progressive_age_attempt(_review uuid)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
BEGIN
 IF auth.uid() IS NULL OR NOT EXISTS(SELECT 1 FROM age_guard.reviews WHERE id=_review AND user_id=auth.uid() AND state='open') THEN
  RAISE EXCEPTION 'review_access_denied' USING errcode='42501'; END IF;
 PERFORM pg_advisory_xact_lock(hashtextextended(auth.uid()::text,20261008));
 UPDATE age_guard.attempts SET result='client_cancelled',completed_at=now()
  WHERE user_id=auth.uid() AND review_id=_review AND completed_at IS NULL;
 -- Cancellation releases a retry lease; it cannot clear suspicion or grant access.
END $$;

-- Learning is counted once per review and only for an Approved document with exact DOB.
CREATE OR REPLACE FUNCTION age_guard.learn(_review uuid,_outcome text)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE r age_guard.reviews; rule age_guard.rules; next_weight integer; BEGIN
 SELECT * INTO r FROM age_guard.reviews WHERE id=_review;
 INSERT INTO age_guard.feedback(review_id,user_id,outcome) VALUES(_review,r.user_id,_outcome) ON CONFLICT DO NOTHING;
 IF NOT FOUND THEN RETURN; END IF;
 FOR rule IN SELECT * FROM age_guard.rules WHERE r.rules_snapshot ? code ORDER BY code FOR UPDATE LOOP
  UPDATE age_guard.rules SET true_positives=true_positives+CASE WHEN _outcome='under13' THEN 1 ELSE 0 END,
   false_positives=false_positives+CASE WHEN _outcome='eligible' THEN 1 ELSE 0 END WHERE code=rule.code RETURNING * INTO rule;
  -- At least 20 independent outcomes and >=95% precision before increasing a strong rule.
  next_weight:=rule.base_weight;
  IF rule.strong AND rule.true_positives+rule.false_positives>=20 AND
    rule.true_positives::numeric/(rule.true_positives+rule.false_positives)>=0.95 THEN
   next_weight:=least(rule.max_weight,rule.base_weight+5*(rule.true_positives/20));
  END IF;
  IF next_weight<>rule.weight THEN
   INSERT INTO age_guard.weight_history(code,old_weight,new_weight,true_positives,false_positives)
    VALUES(rule.code,rule.weight,next_weight,rule.true_positives,rule.false_positives);
   UPDATE age_guard.rules SET weight=next_weight,version=version+1 WHERE code=rule.code;
  END IF;
 END LOOP;
END $$;
CREATE OR REPLACE FUNCTION age_guard.apply_document(_user uuid,_status text,_dob date,_session uuid)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE a age_guard.attempts; r age_guard.reviews; n integer; outcome text;
BEGIN
 IF NOT age_guard.enabled() THEN RETURN; END IF;
 PERFORM pg_advisory_xact_lock(hashtextextended(_user::text,20261008));
 SELECT * INTO a FROM age_guard.attempts WHERE session_id=_session AND user_id=_user;
 -- Old in-flight legacy sessions are reconciled only by the legacy function.
 IF NOT FOUND THEN RETURN; END IF;
 SELECT * INTO r FROM age_guard.reviews WHERE id=a.review_id FOR UPDATE;
 IF r.state<>'open' OR (a.completed_at IS NOT NULL AND lower(_status)<>'approved') THEN RETURN; END IF;
 -- A webhook from a superseded attempt must not decide the current review.
 IF EXISTS(SELECT 1 FROM age_guard.attempts WHERE review_id=r.id AND created_at>a.created_at) THEN RETURN; END IF;
 IF lower(_status)='approved' THEN
  n:=age_guard.years(_dob);
  IF n IS NULL OR n NOT BETWEEN 0 AND 125 THEN RAISE EXCEPTION 'approved_document_requires_valid_dob'; END IF;
  outcome:=CASE WHEN n<13 THEN 'under13' ELSE 'eligible' END;
  UPDATE public.account_age_assurance SET verified_birth_date=_dob,age=n,
   age_verification_status=CASE WHEN n<13 THEN 'banned_underage' ELSE 'document_verified' END,
   suspicion_score=0,age_verified_at=now(),last_suspicion_check=now(),
   age_band=CASE WHEN n<13 THEN 'under_13' WHEN n<18 THEN 'teen_13_17' ELSE 'adult_18_plus' END,
   ban_reason=CASE WHEN n<13 THEN 'document_confirmed_under13' ELSE NULL END WHERE user_id=_user;
  UPDATE age_guard.reviews SET state=CASE WHEN n<13 THEN 'under13' ELSE 'verified' END,resolved_at=now(),resolution_reason='approved_document' WHERE id=r.id;
  UPDATE age_guard.signals SET active=false WHERE user_id=_user;
  PERFORM age_guard.learn(r.id,outcome);
 ELSE
  -- Declined, expired, abandoned, refusal and selfie failures never prove age.
  UPDATE public.account_age_assurance SET last_suspicion_check=now() WHERE user_id=_user;
 END IF;
 IF lower(_status) IN ('approved','declined','expired','kyc expired','abandoned') THEN
  UPDATE age_guard.attempts SET result=lower(_status),completed_at=now() WHERE id=a.id;
 END IF;
 INSERT INTO age_guard.events(user_id,kind,detail) VALUES(_user,'document_result',jsonb_build_object('review_id',r.id,'session_id',_session,'provider_status',_status));
END $$;
CREATE OR REPLACE FUNCTION public.legacy_age_sessions_pending(_limit integer DEFAULT 20)
RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
BEGIN
 IF auth.role() IS DISTINCT FROM 'service_role' THEN RAISE EXCEPTION 'service_required' USING errcode='42501'; END IF;
 IF age_guard.enabled() THEN RAISE EXCEPTION 'reconcile_before_activation'; END IF;
 RETURN coalesce((SELECT jsonb_agg(to_jsonb(q)) FROM (
  SELECT DISTINCT ON(s.user_id) s.session_id,s.user_id FROM public.didit_verification_sessions s
  JOIN public.account_age_assurance a ON a.user_id=s.user_id
  WHERE lower(s.status)='approved' AND a.verified_birth_date IS NULL
  ORDER BY s.user_id,s.created_at DESC LIMIT least(greatest(_limit,1),20)
 ) q),'[]');
END $$;
CREATE OR REPLACE FUNCTION public.import_legacy_verified_age(_session uuid,_birth_date date)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE u uuid; n integer; BEGIN
 IF auth.role() IS DISTINCT FROM 'service_role' THEN RAISE EXCEPTION 'service_required' USING errcode='42501'; END IF;
 IF age_guard.enabled() THEN RAISE EXCEPTION 'reconcile_before_activation'; END IF;
 SELECT user_id INTO u FROM public.didit_verification_sessions WHERE session_id=_session AND lower(status)='approved';
 n:=age_guard.years(_birth_date);
 IF u IS NULL OR n IS NULL OR n NOT BETWEEN 0 AND 125 THEN RAISE EXCEPTION 'invalid_verified_legacy_age'; END IF;
 PERFORM pg_advisory_xact_lock(hashtextextended(u::text,20261008));
 UPDATE public.account_age_assurance SET verified_birth_date=_birth_date,age=n,age_verified_at=coalesce(age_verified_at,now()),
  age_verification_status=CASE WHEN n<13 THEN 'banned_underage' WHEN declared_birth_date IS NULL THEN 'pending_birth_date' ELSE 'document_verified' END,
  suspicion_score=0,ban_reason=CASE WHEN n<13 THEN 'document_confirmed_under13' ELSE NULL END WHERE user_id=u;
 INSERT INTO age_guard.events(user_id,kind,detail) VALUES(u,'legacy_age_imported',jsonb_build_object('session_id',_session));
END $$;

-- Integrate without changing the existing webhook RPC signature or return type.
DO $$ BEGIN
 IF to_regprocedure('age_guard.apply_legacy_didit(uuid,text,date,uuid)') IS NULL THEN
  ALTER FUNCTION public.apply_didit_age_assurance(uuid,text,date,uuid) SET SCHEMA age_guard;
  ALTER FUNCTION age_guard.apply_didit_age_assurance(uuid,text,date,uuid) RENAME TO apply_legacy_didit;
 END IF;
END $$;
CREATE OR REPLACE FUNCTION public.apply_didit_age_assurance(_user_id uuid,_didit_status text,_verified_birth_date date DEFAULT NULL,_session_id uuid DEFAULT NULL)
RETURNS text LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE result text; BEGIN
 IF auth.role() IS DISTINCT FROM 'service_role' THEN RAISE EXCEPTION 'service_required' USING errcode='42501'; END IF;
 PERFORM pg_advisory_xact_lock(hashtextextended(_user_id::text,20261008));
 IF NOT EXISTS(SELECT 1 FROM public.didit_verification_sessions WHERE session_id=_session_id AND user_id=_user_id) THEN
  RAISE EXCEPTION 'session_binding_invalid'; END IF;
 -- Preserve a completed progressive decision in both the old and new wire fields.
 IF age_guard.enabled() AND EXISTS(SELECT 1 FROM age_guard.attempts t JOIN age_guard.reviews r ON r.id=t.review_id
    WHERE t.session_id=_session_id AND (r.state<>'open' OR (t.completed_at IS NOT NULL AND lower(_didit_status)<>'approved') OR
    EXISTS(SELECT 1 FROM age_guard.attempts newer WHERE newer.review_id=r.id AND newer.created_at>t.created_at))) THEN
  RETURN (SELECT status FROM public.account_age_assurance WHERE user_id=_user_id);
 END IF;
 -- Existing RPC validates session ownership and stores legacy state. Same transaction.
 result:=age_guard.apply_legacy_didit(_user_id,_didit_status,_verified_birth_date,_session_id);
 IF NOT age_guard.enabled() AND lower(_didit_status)='approved' THEN
  PERFORM public.import_legacy_verified_age(_session_id,_verified_birth_date);
 ELSE PERFORM age_guard.apply_document(_user_id,_didit_status,_verified_birth_date,_session_id); END IF;
 RETURN result;
END $$;

-- Defense against SECURITY DEFINER write RPCs bypassing RLS.
CREATE OR REPLACE FUNCTION age_guard.enforce_write()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
BEGIN
 IF age_guard.enabled() AND auth.role() IN ('anon','authenticated') THEN
  -- Playback counters may change while an eligible user is in read-only review.
  IF TG_TABLE_NAME='social_videos' AND TG_OP='UPDATE' AND
   (to_jsonb(NEW)-ARRAY['likes_count','comments_count','saves_count','shares_count','views_count','updated_at','last_updated'])
    IS NOT DISTINCT FROM
   (to_jsonb(OLD)-ARRAY['likes_count','comments_count','saves_count','shares_count','views_count','updated_at','last_updated']) AND
   (auth.uid() IS NULL OR age_guard.allowed(auth.uid(),false,true)) THEN RETURN NEW; END IF;
  IF NOT age_guard.allowed(auth.uid(),TG_ARGV[0]='adult') THEN
   RAISE EXCEPTION 'age_access_denied' USING errcode='42501';
  END IF;
 END IF;
 RETURN CASE WHEN TG_OP='DELETE' THEN OLD ELSE NEW END;
END $$;
CREATE OR REPLACE FUNCTION age_guard.install_read_gate(_table text)
RETURNS void LANGUAGE plpgsql SET search_path='' AS $$
BEGIN
 IF NOT (SELECT relrowsecurity FROM pg_class WHERE oid=to_regclass('public.'||_table)) THEN
  -- Preserve the exact pre-existing GRANT behavior if this table had RLS disabled.
  EXECUTE format('DROP POLICY IF EXISTS progressive_preserve_existing_access ON public.%I',_table);
  EXECUTE format('CREATE POLICY progressive_preserve_existing_access ON public.%I FOR ALL TO PUBLIC USING(true) WITH CHECK(true)',_table);
 END IF;
 EXECUTE format('ALTER TABLE public.%I ENABLE ROW LEVEL SECURITY',_table);
 EXECUTE format('DROP POLICY IF EXISTS progressive_age_read ON public.%I',_table);
 EXECUTE format('CREATE POLICY progressive_age_read ON public.%I AS RESTRICTIVE FOR SELECT TO authenticated USING(public.progressive_age_read_allowed())',_table);
END $$;
DO $$ DECLARE t text; adult boolean; command text; pn text; BEGIN
 FOREACH t IN ARRAY ARRAY['video_likes','video_saves','video_comments','video_shares','video_comment_likes',
  'message_likes','product_comments','product_comment_likes','product_photo_likes','favorites','user_video_feedback',
  'user_follows','messages','conversations','social_videos','commercial_accounts','commercial_account_documents',
  'live_chat_messages','live_viewers','point_transactions','lives','live_gifts','creator_wallets','creator_payouts','user_points','user_subscriptions'] LOOP
  IF NOT EXISTS(SELECT 1 FROM pg_class WHERE oid=to_regclass('public.'||t) AND relkind IN ('r','p')) THEN CONTINUE; END IF;
  adult:=t IN ('commercial_accounts','commercial_account_documents','live_chat_messages','live_viewers','point_transactions','lives','live_gifts','creator_wallets','creator_payouts','user_points','user_subscriptions');
  EXECUTE format('DROP TRIGGER IF EXISTS age_guard_write ON public.%I',t);
  EXECUTE format('CREATE TRIGGER age_guard_write BEFORE INSERT OR UPDATE OR DELETE ON public.%I FOR EACH ROW EXECUTE FUNCTION age_guard.enforce_write(%L)',t,CASE WHEN adult THEN 'adult' ELSE 'social' END);
  -- Keep existing permissive/ownership policies; add age restrictions only.
  PERFORM age_guard.install_read_gate(t);
 END LOOP;
END $$;

-- Protect profile edits too, while allowing auth bootstrap and harmless activity counters.
CREATE OR REPLACE FUNCTION age_guard.enforce_profile_edit()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
BEGIN
 IF age_guard.enabled() AND auth.role() IN ('anon','authenticated') AND
  jsonb_build_array(to_jsonb(NEW)->'bio',to_jsonb(NEW)->'display_name',to_jsonb(NEW)->'username',to_jsonb(NEW)->'avatar_url')
  IS DISTINCT FROM jsonb_build_array(to_jsonb(OLD)->'bio',to_jsonb(OLD)->'display_name',to_jsonb(OLD)->'username',to_jsonb(OLD)->'avatar_url')
  AND NOT age_guard.allowed(auth.uid()) THEN RAISE EXCEPTION 'age_access_denied' USING errcode='42501'; END IF;
 RETURN NEW;
END $$;
DO $$ DECLARE t text; BEGIN
 IF EXISTS(SELECT 1 FROM pg_class WHERE oid=to_regclass('public.profiles') AND relkind IN ('r','p')) THEN
  DROP TRIGGER IF EXISTS age_guard_profile_edit ON public.profiles;
  CREATE TRIGGER age_guard_profile_edit BEFORE UPDATE ON public.profiles FOR EACH ROW EXECUTE FUNCTION age_guard.enforce_profile_edit();
 END IF;
 FOREACH t IN ARRAY ARRAY['user_points','notifications','notification_user_states','blocked_users','user_subscriptions'] LOOP
  IF NOT EXISTS(SELECT 1 FROM pg_class WHERE oid=to_regclass('public.'||t) AND relkind IN ('r','p')) THEN CONTINUE; END IF;
  PERFORM age_guard.install_read_gate(t);
 END LOOP;
END $$;

-- An older DOB RPC still works, but cannot bypass the progressive classification.
CREATE OR REPLACE FUNCTION age_guard.observe_birth()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
BEGIN
 IF age_guard.enabled() THEN PERFORM age_guard.refresh(NEW.user_id); END IF;
 RETURN NULL;
END $$;
DROP TRIGGER IF EXISTS age_guard_birth ON public.account_age_assurance;
CREATE TRIGGER age_guard_birth AFTER INSERT OR UPDATE OF declared_birth_date ON public.account_age_assurance
 FOR EACH ROW EXECUTE FUNCTION age_guard.observe_birth();

-- Install does not enable. SQL editor (database owner) activates after smoke tests.
CREATE OR REPLACE FUNCTION age_guard.set_enabled(_enabled boolean)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE u uuid; BEGIN
 IF _enabled THEN
  IF EXISTS(SELECT 1 FROM public.account_age_assurance a WHERE a.status='restricted_under_18'
    AND a.verification_provider='didit:approved' AND a.verified_birth_date IS NULL
    AND age_guard.years(a.declared_birth_date)>=13) THEN
   RAISE EXCEPTION 'legacy_documents_need_reconciliation'; END IF;
  FOR u IN SELECT user_id FROM public.account_age_assurance LOOP PERFORM age_guard.refresh(u); END LOOP;
 END IF;
 UPDATE age_guard.policy SET enabled=_enabled,version=version+1 WHERE singleton;
 INSERT INTO age_guard.events(kind,detail) VALUES('policy_enabled',jsonb_build_object('enabled',_enabled));
END $$;

REVOKE ALL ON ALL FUNCTIONS IN SCHEMA age_guard FROM PUBLIC,anon,authenticated,service_role;
REVOKE ALL ON FUNCTION public.progressive_age_snapshot(),public.progressive_declare_birth_date(date),
 public.report_underage_account(uuid,text),public.appeal_age_decision(text),public.social_features_allowed(uuid),
 public.adult_features_allowed(uuid),public.progressive_age_read_allowed(),
 public.moderate_age_report(uuid,boolean),public.record_age_signal(uuid,text,text,boolean),
 public.reserve_progressive_age_attempt(uuid),public.bind_progressive_age_session(uuid,uuid),
 public.apply_didit_age_assurance(uuid,text,date,uuid) FROM PUBLIC,anon,authenticated;
REVOKE ALL ON FUNCTION public.dismiss_age_review(uuid,text),public.resolve_age_appeal(uuid,boolean,text) FROM PUBLIC,anon,authenticated;
REVOKE ALL ON FUNCTION public.age_moderation_queue(),public.register_verified_age_identity(uuid,uuid,text) FROM PUBLIC,anon,authenticated;
REVOKE ALL ON FUNCTION public.legacy_age_sessions_pending(integer),public.import_legacy_verified_age(uuid,date) FROM PUBLIC,anon,authenticated;
REVOKE ALL ON FUNCTION public.cancel_progressive_age_attempt(uuid) FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.progressive_age_snapshot(),public.progressive_declare_birth_date(date),
 public.report_underage_account(uuid,text),public.appeal_age_decision(text),
 public.social_features_allowed(uuid),public.adult_features_allowed(uuid),public.progressive_age_read_allowed() TO authenticated,service_role;
GRANT EXECUTE ON FUNCTION public.moderate_age_report(uuid,boolean),public.record_age_signal(uuid,text,text,boolean),
 public.reserve_progressive_age_attempt(uuid),public.bind_progressive_age_session(uuid,uuid),
 public.apply_didit_age_assurance(uuid,text,date,uuid) TO service_role;
GRANT EXECUTE ON FUNCTION public.dismiss_age_review(uuid,text),public.resolve_age_appeal(uuid,boolean,text) TO service_role;
GRANT EXECUTE ON FUNCTION public.age_moderation_queue(),public.register_verified_age_identity(uuid,uuid,text) TO service_role;
GRANT EXECUTE ON FUNCTION public.legacy_age_sessions_pending(integer),public.import_legacy_verified_age(uuid,date) TO service_role;
GRANT EXECUTE ON FUNCTION public.cancel_progressive_age_attempt(uuid) TO authenticated;
NOTIFY pgrst,'reload schema';
COMMIT;

