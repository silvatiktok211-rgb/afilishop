-- SQL 10: upgrade after SQL 1–9; does not activate or create a Didit session.
BEGIN;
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
REVOKE ALL ON FUNCTION age_guard.observe_usage(uuid),age_guard.observation_ready(uuid),age_guard.recompute(uuid) FROM PUBLIC,anon,authenticated,service_role;
REVOKE ALL ON FUNCTION public.progressive_age_snapshot() FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.progressive_age_snapshot() TO authenticated,service_role;
NOTIFY pgrst,'reload schema';
COMMIT;
SELECT enabled,min_observation_days,min_active_days,threshold,'SQL 10 concluído' AS resultado FROM age_guard.policy WHERE singleton;
