-- AfiliShop / ETAPA 1: estrutura segura de idade (banco original).
-- NAO aplica as migrations grandes de idade nem RLS em outras tabelas.
-- NAO altera status dos usuarios existentes ou data de nascimento anterior.
-- 13-17 usa teen_13_17, conforme o app Android.
-- A ETAPA 1 sozinha NAO faz o bloqueio completo de todas as RPCs sociais.
BEGIN;

DO $precheck$
BEGIN
  IF to_regclass('auth.users') IS NULL THEN
    RAISE EXCEPTION 'Abortado: auth.users nao existe (projeto incorreto)';
  END IF;
  IF to_regclass('public.social_videos') IS NULL THEN
    RAISE EXCEPTION 'Abortado: social_videos nao existe (projeto incorreto)';
  END IF;
  IF to_regclass('public.products') IS NULL
     OR to_regclass('public.categories') IS NULL THEN
    RAISE EXCEPTION 'Abortado: banco nao possui catalogo AfiliShop (products/categories)';
  END IF;
  IF to_regclass('public.account_age_assurance') IS NOT NULL THEN
    RAISE EXCEPTION 'Abortado: account_age_assurance ja existe; revisar antes de atualizar';
  END IF;
  IF to_regprocedure('public.set_declared_birth_date(date)') IS NOT NULL
     OR to_regprocedure('public.apply_play_age_assurance(uuid,text,integer,integer,text,text)') IS NOT NULL THEN
    RAISE EXCEPTION 'Abortado: RPC de idade ja existe; revisar antes de atualizar';
  END IF;
  IF to_regprocedure('public.social_features_allowed(uuid)') IS NOT NULL
     OR to_regprocedure('public.play_age_band(integer,integer)') IS NOT NULL
     OR to_regprocedure('public.initialize_age_assurance()') IS NOT NULL
     OR to_regprocedure('public.age_band_from_birth_date(date)') IS NOT NULL THEN
    RAISE EXCEPTION 'Abortado: outras funcoes de idade preexistentes; revisar antes';
  END IF;
  IF EXISTS (
    SELECT 1 FROM pg_trigger
    WHERE tgrelid='auth.users'::regclass
      AND tgname='trg_initialize_age_assurance' AND NOT tgisinternal
  ) THEN
    RAISE EXCEPTION 'Abortado: trigger de idade ja existe em auth.users';
  END IF;
END
$precheck$;

CREATE TABLE public.account_age_assurance (
  user_id uuid PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
  declared_birth_date date,
  age_band text NOT NULL DEFAULT 'unknown'
    CHECK (age_band IN ('unknown','under_13','teen_13_17','adult_18_plus')),
  status text NOT NULL DEFAULT 'age_unverified'
    CHECK (status IN ('age_unverified','verification_required','restricted_under_18','verified_18_plus')),
  verification_provider text,
  age_lower integer,
  age_upper integer,
  install_id_hash text,
  verified_at timestamptz,
  last_checked_at timestamptz,
  updated_at timestamptz NOT NULL DEFAULT now()
);

ALTER TABLE public.account_age_assurance ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.account_age_assurance FROM PUBLIC, anon, authenticated;
GRANT SELECT ON public.account_age_assurance TO authenticated;
GRANT ALL ON public.account_age_assurance TO service_role;

CREATE POLICY account_age_assurance_owner_select
ON public.account_age_assurance FOR SELECT TO authenticated
USING (user_id = auth.uid());

CREATE FUNCTION public.age_band_from_birth_date(_birth_date date)
RETURNS text LANGUAGE sql STABLE SET search_path = ''
AS $fn$
  SELECT CASE
    WHEN _birth_date IS NULL
      OR _birth_date > current_date
      OR _birth_date < (current_date - interval '125 years') THEN 'unknown'
    WHEN _birth_date > (current_date - interval '13 years') THEN 'under_13'
    WHEN _birth_date > (current_date - interval '18 years') THEN 'teen_13_17'
    ELSE 'adult_18_plus'
  END
$fn$;
REVOKE ALL ON FUNCTION public.age_band_from_birth_date(date) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.age_band_from_birth_date(date) TO authenticated, service_role;

CREATE FUNCTION public.play_age_band(_age_lower integer, _age_upper integer)
RETURNS text LANGUAGE sql IMMUTABLE SET search_path = ''
AS $fn$
  SELECT CASE
    WHEN (_age_lower IS NOT NULL AND _age_lower NOT BETWEEN 0 AND 125)
      OR (_age_upper IS NOT NULL AND _age_upper NOT BETWEEN 0 AND 125)
      OR (_age_lower IS NOT NULL AND _age_upper IS NOT NULL AND _age_lower > _age_upper)
      THEN 'unknown'
    WHEN _age_lower >= 18 THEN 'adult_18_plus'
    WHEN _age_upper < 13 THEN 'under_13'
    WHEN _age_lower >= 13 AND _age_upper < 18 THEN 'teen_13_17'
    WHEN _age_upper < 18 THEN 'under_18'
    ELSE 'unknown'
  END
$fn$;
REVOKE ALL ON FUNCTION public.play_age_band(integer,integer) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.play_age_band(integer,integer) TO service_role;

CREATE FUNCTION public.prevent_declared_birth_date_change()
RETURNS trigger LANGUAGE plpgsql SET search_path = ''
AS $fn$
BEGIN
  IF OLD.declared_birth_date IS NOT NULL
     AND NEW.declared_birth_date IS DISTINCT FROM OLD.declared_birth_date THEN
    RAISE EXCEPTION 'birth_date_immutable' USING errcode='22023';
  END IF;
  RETURN NEW;
END
$fn$;
REVOKE ALL ON FUNCTION public.prevent_declared_birth_date_change() FROM PUBLIC;

CREATE TRIGGER trg_immutable_declared_birth_date
BEFORE UPDATE OF declared_birth_date ON public.account_age_assurance
FOR EACH ROW EXECUTE FUNCTION public.prevent_declared_birth_date_change();

-- Nao usa metadata editavel pelo usuario como prova de idade.
CREATE FUNCTION public.initialize_age_assurance()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = ''
AS $fn$
BEGIN
  INSERT INTO public.account_age_assurance(user_id, age_band, status)
  VALUES (NEW.id, 'unknown', 'age_unverified')
  ON CONFLICT (user_id) DO NOTHING;
  RETURN NEW;
END
$fn$;
REVOKE ALL ON FUNCTION public.initialize_age_assurance() FROM PUBLIC;

CREATE TRIGGER trg_initialize_age_assurance
AFTER INSERT ON auth.users
FOR EACH ROW EXECUTE FUNCTION public.initialize_age_assurance();

-- DOB inicial definitiva; declaracao adulta NAO libera recursos sociais.
CREATE FUNCTION public.set_declared_birth_date(_birth_date date)
RETURNS text LANGUAGE plpgsql SECURITY DEFINER SET search_path = ''
AS $fn$
DECLARE
  me uuid := auth.uid();
  band text;
  previous_birth date;
  previous_status text;
  previous_band text;
  next_status text;
  next_band text;
BEGIN
  IF me IS NULL THEN
    RAISE EXCEPTION 'Authentication required' USING errcode='42501';
  END IF;
  band := public.age_band_from_birth_date(_birth_date);
  IF band = 'unknown' THEN
    RAISE EXCEPTION 'Invalid birth date' USING errcode='22023';
  END IF;

  PERFORM pg_advisory_xact_lock(hashtextextended(me::text, 20261008));
  SELECT declared_birth_date, status, age_band
  INTO previous_birth, previous_status, previous_band
  FROM public.account_age_assurance
  WHERE user_id=me FOR UPDATE;

  IF previous_birth IS NOT NULL THEN
    IF previous_birth IS DISTINCT FROM _birth_date THEN
      RAISE EXCEPTION 'birth_date_immutable' USING errcode='22023';
    END IF;
    RETURN previous_status;
  END IF;

  next_status := CASE
    WHEN band IN ('under_13','teen_13_17')
      OR previous_status='restricted_under_18' THEN 'restricted_under_18'
    ELSE 'age_unverified'
  END;
  next_band := CASE
    WHEN previous_status='restricted_under_18'
     AND previous_band IN ('under_13','teen_13_17') THEN previous_band
    ELSE band
  END;

  INSERT INTO public.account_age_assurance(
    user_id, declared_birth_date, age_band, status, last_checked_at, updated_at
  ) VALUES (me, _birth_date, next_band, next_status, now(), now())
  ON CONFLICT (user_id) DO UPDATE SET
    declared_birth_date=EXCLUDED.declared_birth_date,
    age_band=EXCLUDED.age_band,
    status=EXCLUDED.status,
    verified_at=NULL,
    last_checked_at=now(),
    updated_at=now();
  RETURN next_status;
END
$fn$;
REVOKE ALL ON FUNCTION public.set_declared_birth_date(date) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.set_declared_birth_date(date) TO authenticated;

-- Somente backend com credencial service_role pode confirmar sinal Play
-- apos verificacao Play Integrity na API; nunca diretamente pelo Android.
CREATE FUNCTION public.apply_play_age_assurance(
  _user_id uuid, _play_status text, _age_lower integer DEFAULT NULL,
  _age_upper integer DEFAULT NULL, _age_range_source text DEFAULT NULL,
  _install_id_hash text DEFAULT NULL
)
RETURNS text LANGUAGE plpgsql SECURITY DEFINER SET search_path = ''
AS $fn$
DECLARE
  dob date;
  birth_band text;
  play_band text;
  result_band text;
  result_status text;
  previous_status text;
  previous_band text;
  play_status text := lower(btrim(coalesce(_play_status,'')));
BEGIN
  IF auth.role() IS DISTINCT FROM 'service_role' THEN
    RAISE EXCEPTION 'Service role required' USING errcode='42501';
  END IF;
  IF _user_id IS NULL THEN
    RAISE EXCEPTION 'user_id required';
  END IF;

  PERFORM pg_advisory_xact_lock(hashtextextended(_user_id::text, 20261008));
  SELECT declared_birth_date, status, age_band
  INTO dob, previous_status, previous_band
  FROM public.account_age_assurance WHERE user_id=_user_id FOR UPDATE;
  birth_band := public.age_band_from_birth_date(dob);
  play_band := public.play_age_band(_age_lower,_age_upper);

  result_status := CASE
    WHEN birth_band IN ('under_13','teen_13_17') THEN 'restricted_under_18'
    WHEN play_status='shared' AND play_band IN ('under_13','teen_13_17','under_18')
      THEN 'restricted_under_18'
    WHEN birth_band='adult_18_plus' AND play_status='shared'
         AND play_band='adult_18_plus' THEN 'verified_18_plus'
    WHEN previous_status='restricted_under_18'
      THEN 'restricted_under_18'
    WHEN play_status='verification_required' THEN 'verification_required'
    ELSE 'age_unverified'
  END;
  result_band := CASE
    WHEN birth_band IN ('under_13','teen_13_17') THEN birth_band
    WHEN result_status='restricted_under_18'
      AND previous_band IN ('under_13','teen_13_17') THEN previous_band
    WHEN result_status='restricted_under_18'
         AND play_band IN ('under_13','teen_13_17') THEN play_band
    ELSE birth_band
  END;

  INSERT INTO public.account_age_assurance(
    user_id, age_band, status, verification_provider,
    age_lower, age_upper, install_id_hash,
    verified_at, last_checked_at, updated_at
  ) VALUES (
    _user_id, result_band, result_status,
    'google_play:'||coalesce(nullif(play_status,''),'unknown'),
    NULL, NULL, NULL,
    CASE WHEN result_status='verified_18_plus' THEN now() ELSE NULL END,
    now(), now()
  )
  ON CONFLICT (user_id) DO UPDATE SET
    age_band=EXCLUDED.age_band,
    status=EXCLUDED.status,
    verification_provider=EXCLUDED.verification_provider,
    age_lower=NULL, age_upper=NULL, install_id_hash=NULL,
    verified_at=EXCLUDED.verified_at,
    last_checked_at=now(), updated_at=now();

  RETURN result_status;
END
$fn$;
REVOKE ALL ON FUNCTION
  public.apply_play_age_assurance(uuid,text,integer,integer,text,text)
FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION
  public.apply_play_age_assurance(uuid,text,integer,integer,text,text)
TO service_role;

-- Funcao de leitura para regras futuras; esta etapa NAO altera as regras
-- existentes das tabelas de mensagens, videos, carteira e comunidade.
CREATE FUNCTION public.social_features_allowed(_user_id uuid)
RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER SET search_path = ''
AS $fn$
  SELECT coalesce(
    _user_id IS NOT NULL AND
    (auth.role()='service_role'
      OR (auth.uid() IS NOT NULL AND auth.uid()=_user_id))
    AND EXISTS (
      SELECT 1 FROM public.account_age_assurance a
      WHERE a.user_id=_user_id
        AND a.status='verified_18_plus'
        AND a.age_band='adult_18_plus'
    ), false)
$fn$;
REVOKE ALL ON FUNCTION public.social_features_allowed(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.social_features_allowed(uuid)
TO authenticated, service_role;

NOTIFY pgrst, 'reload schema';
COMMIT;
