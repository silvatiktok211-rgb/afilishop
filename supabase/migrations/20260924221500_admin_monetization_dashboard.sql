-- Dashboard financeiro do ADM e base real para Conta Comercial / Anúncios.
-- Mantém a economia de pontos separada de valores em BRL.

-- 1) Snapshot do valor em solicitações manuais de plano para preservar histórico.
ALTER TABLE public.plan_purchase_requests
  ADD COLUMN IF NOT EXISTS amount_brl numeric(10,2);

CREATE OR REPLACE FUNCTION public.snapshot_plan_purchase_amount()
RETURNS trigger
LANGUAGE plpgsql
SET search_path = public
AS $$
BEGIN
  IF NEW.status = 'approved' AND NEW.amount_brl IS NULL THEN
    SELECT price_brl
      INTO NEW.amount_brl
      FROM public.subscription_plans
     WHERE id = NEW.plan_id
     LIMIT 1;
  END IF;
  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_snapshot_plan_purchase_amount
  ON public.plan_purchase_requests;
CREATE TRIGGER trg_snapshot_plan_purchase_amount
  BEFORE INSERT OR UPDATE ON public.plan_purchase_requests
  FOR EACH ROW
  EXECUTE FUNCTION public.snapshot_plan_purchase_amount();

UPDATE public.plan_purchase_requests req
   SET amount_brl = plan.price_brl
  FROM public.subscription_plans plan
 WHERE req.plan_id = plan.id
   AND req.status = 'approved'
   AND req.amount_brl IS NULL;

-- 2) Conta comercial.
CREATE TABLE IF NOT EXISTS public.commercial_accounts (
  user_id uuid PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
  account_type text NOT NULL DEFAULT 'company',
  company_name text NOT NULL,
  cnpj text,
  website text,
  segment text,
  status text NOT NULL DEFAULT 'pending'
    CHECK (status IN ('pending','approved','rejected','suspended')),
  approved_at timestamptz,
  approved_by uuid REFERENCES auth.users(id),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS public.commercial_wallets (
  user_id uuid PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
  available_balance_brl numeric(12,2) NOT NULL DEFAULT 0 CHECK (available_balance_brl >= 0),
  reserved_balance_brl numeric(12,2) NOT NULL DEFAULT 0 CHECK (reserved_balance_brl >= 0),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS public.commercial_ad_campaigns (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  video_id uuid REFERENCES public.social_videos(id) ON DELETE SET NULL,
  title text NOT NULL,
  objective text NOT NULL DEFAULT 'views'
    CHECK (objective IN ('views','clicks','sales')),
  budget_brl numeric(12,2) NOT NULL CHECK (budget_brl > 0),
  reserved_brl numeric(12,2) NOT NULL DEFAULT 0 CHECK (reserved_brl >= 0),
  spent_brl numeric(12,2) NOT NULL DEFAULT 0 CHECK (spent_brl >= 0),
  qualified_views bigint NOT NULL DEFAULT 0 CHECK (qualified_views >= 0),
  clicks bigint NOT NULL DEFAULT 0 CHECK (clicks >= 0),
  conversions bigint NOT NULL DEFAULT 0 CHECK (conversions >= 0),
  status text NOT NULL DEFAULT 'draft'
    CHECK (status IN ('draft','active','paused','completed','cancelled')),
  starts_at timestamptz,
  ends_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS public.commercial_ad_transactions (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  campaign_id uuid REFERENCES public.commercial_ad_campaigns(id) ON DELETE SET NULL,
  kind text NOT NULL CHECK (
    kind IN (
      'commercial_subscription',
      'commercial_slot',
      'ad_recharge',
      'refund',
      'adjustment'
    )
  ),
  amount_brl numeric(12,2) NOT NULL CHECK (amount_brl <> 0),
  provider text NOT NULL DEFAULT 'manual'
    CHECK (provider IN ('manual','pix','google_play')),
  status text NOT NULL DEFAULT 'pending'
    CHECK (status IN ('pending','paid','settled','refunded','cancelled')),
  external_id text,
  description text,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS commercial_accounts_status_idx
  ON public.commercial_accounts(status, created_at DESC);
CREATE INDEX IF NOT EXISTS commercial_campaigns_user_idx
  ON public.commercial_ad_campaigns(user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS commercial_campaigns_status_idx
  ON public.commercial_ad_campaigns(status, created_at DESC);
CREATE INDEX IF NOT EXISTS commercial_transactions_user_idx
  ON public.commercial_ad_transactions(user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS commercial_transactions_status_idx
  ON public.commercial_ad_transactions(status, created_at DESC);

ALTER TABLE public.commercial_accounts ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.commercial_wallets ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.commercial_ad_campaigns ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.commercial_ad_transactions ENABLE ROW LEVEL SECURITY;

GRANT SELECT ON public.commercial_accounts,
  public.commercial_wallets,
  public.commercial_ad_campaigns,
  public.commercial_ad_transactions
TO authenticated;

GRANT ALL ON public.commercial_accounts,
  public.commercial_wallets,
  public.commercial_ad_campaigns,
  public.commercial_ad_transactions
TO service_role;

DROP POLICY IF EXISTS "commercial_accounts_read_own_or_admin"
  ON public.commercial_accounts;
CREATE POLICY "commercial_accounts_read_own_or_admin"
  ON public.commercial_accounts
  FOR SELECT TO authenticated
  USING (
    user_id = auth.uid()
    OR public.has_role(auth.uid(), 'admin'::public.app_role)
  );

DROP POLICY IF EXISTS "commercial_accounts_admin_all"
  ON public.commercial_accounts;
CREATE POLICY "commercial_accounts_admin_all"
  ON public.commercial_accounts
  FOR ALL TO authenticated
  USING (public.has_role(auth.uid(), 'admin'::public.app_role))
  WITH CHECK (public.has_role(auth.uid(), 'admin'::public.app_role));

DROP POLICY IF EXISTS "commercial_wallets_read_own_or_admin"
  ON public.commercial_wallets;
CREATE POLICY "commercial_wallets_read_own_or_admin"
  ON public.commercial_wallets
  FOR SELECT TO authenticated
  USING (
    user_id = auth.uid()
    OR public.has_role(auth.uid(), 'admin'::public.app_role)
  );

DROP POLICY IF EXISTS "commercial_wallets_admin_all"
  ON public.commercial_wallets;
CREATE POLICY "commercial_wallets_admin_all"
  ON public.commercial_wallets
  FOR ALL TO authenticated
  USING (public.has_role(auth.uid(), 'admin'::public.app_role))
  WITH CHECK (public.has_role(auth.uid(), 'admin'::public.app_role));

DROP POLICY IF EXISTS "commercial_campaigns_read_own_or_admin"
  ON public.commercial_ad_campaigns;
CREATE POLICY "commercial_campaigns_read_own_or_admin"
  ON public.commercial_ad_campaigns
  FOR SELECT TO authenticated
  USING (
    user_id = auth.uid()
    OR public.has_role(auth.uid(), 'admin'::public.app_role)
  );

DROP POLICY IF EXISTS "commercial_campaigns_admin_all"
  ON public.commercial_ad_campaigns;
CREATE POLICY "commercial_campaigns_admin_all"
  ON public.commercial_ad_campaigns
  FOR ALL TO authenticated
  USING (public.has_role(auth.uid(), 'admin'::public.app_role))
  WITH CHECK (public.has_role(auth.uid(), 'admin'::public.app_role));

DROP POLICY IF EXISTS "commercial_transactions_read_own_or_admin"
  ON public.commercial_ad_transactions;
CREATE POLICY "commercial_transactions_read_own_or_admin"
  ON public.commercial_ad_transactions
  FOR SELECT TO authenticated
  USING (
    user_id = auth.uid()
    OR public.has_role(auth.uid(), 'admin'::public.app_role)
  );

DROP POLICY IF EXISTS "commercial_transactions_admin_all"
  ON public.commercial_ad_transactions;
CREATE POLICY "commercial_transactions_admin_all"
  ON public.commercial_ad_transactions
  FOR ALL TO authenticated
  USING (public.has_role(auth.uid(), 'admin'::public.app_role))
  WITH CHECK (public.has_role(auth.uid(), 'admin'::public.app_role));

DROP TRIGGER IF EXISTS trg_commercial_accounts_updated_at
  ON public.commercial_accounts;
CREATE TRIGGER trg_commercial_accounts_updated_at
  BEFORE UPDATE ON public.commercial_accounts
  FOR EACH ROW EXECUTE FUNCTION public.update_updated_at_column();

DROP TRIGGER IF EXISTS trg_commercial_wallets_updated_at
  ON public.commercial_wallets;
CREATE TRIGGER trg_commercial_wallets_updated_at
  BEFORE UPDATE ON public.commercial_wallets
  FOR EACH ROW EXECUTE FUNCTION public.update_updated_at_column();

DROP TRIGGER IF EXISTS trg_commercial_campaigns_updated_at
  ON public.commercial_ad_campaigns;
CREATE TRIGGER trg_commercial_campaigns_updated_at
  BEFORE UPDATE ON public.commercial_ad_campaigns
  FOR EACH ROW EXECUTE FUNCTION public.update_updated_at_column();

DROP TRIGGER IF EXISTS trg_commercial_transactions_updated_at
  ON public.commercial_ad_transactions;
CREATE TRIGGER trg_commercial_transactions_updated_at
  BEFORE UPDATE ON public.commercial_ad_transactions
  FOR EACH ROW EXECUTE FUNCTION public.update_updated_at_column();

-- 3) Recompensa por vídeo também passa a ser configurável no painel ADM.
INSERT INTO public.site_settings(key, value)
VALUES
  ('video_watch_reward_points', to_jsonb(1::integer)),
  ('video_watch_daily_cap', to_jsonb(20::integer))
ON CONFLICT (key) DO NOTHING;

CREATE OR REPLACE FUNCTION public.native_reward_video_watch(
  _video_id uuid
) RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
  _user_id uuid := auth.uid();
  current_balance integer := 0;
  rewarded_today integer := 0;
  inserted_id uuid;
  video_owner uuid;
  daily_cap integer := 20;
  reward_points integer := 1;
BEGIN
  IF _user_id IS NULL THEN
    RAISE EXCEPTION 'promotion_unauthorized';
  END IF;

  SELECT COALESCE(
    (
      SELECT NULLIF(trim(both '"' from value::text), '')::integer
      FROM public.site_settings
      WHERE key = 'video_watch_daily_cap'
      LIMIT 1
    ),
    20
  )
  INTO daily_cap;

  SELECT COALESCE(
    (
      SELECT NULLIF(trim(both '"' from value::text), '')::integer
      FROM public.site_settings
      WHERE key = 'video_watch_reward_points'
      LIMIT 1
    ),
    1
  )
  INTO reward_points;

  daily_cap := GREATEST(COALESCE(daily_cap, 20), 1);
  reward_points := GREATEST(COALESCE(reward_points, 1), 1);

  IF _video_id IS NULL THEN
    RETURN jsonb_build_object(
      'ok', true,
      'credited', false,
      'delta', 0,
      'pointsBalance', 0,
      'dailyRemaining', 0
    );
  END IF;

  SELECT user_id
  INTO video_owner
  FROM public.social_videos
  WHERE id = _video_id
    AND is_active = true;

  SELECT COALESCE(balance,0)
  INTO current_balance
  FROM public.user_points
  WHERE user_id = _user_id;

  IF video_owner IS NULL OR video_owner = _user_id THEN
    RETURN jsonb_build_object(
      'ok', true,
      'credited', false,
      'delta', 0,
      'pointsBalance', COALESCE(current_balance,0),
      'dailyRemaining', 0
    );
  END IF;

  PERFORM pg_advisory_xact_lock(hashtext('watch-reward|' || _user_id::text)::bigint);

  SELECT COUNT(*)
  INTO rewarded_today
  FROM public.video_watch_rewards
  WHERE user_id = _user_id
    AND reward_day = current_date;

  IF rewarded_today >= daily_cap THEN
    RETURN jsonb_build_object(
      'ok', true,
      'credited', false,
      'delta', 0,
      'pointsBalance', COALESCE(current_balance,0),
      'dailyRemaining', 0
    );
  END IF;

  INSERT INTO public.video_watch_rewards(user_id, video_id)
  VALUES (_user_id, _video_id)
  ON CONFLICT(user_id, video_id, reward_day) DO NOTHING
  RETURNING id INTO inserted_id;

  IF inserted_id IS NULL THEN
    RETURN jsonb_build_object(
      'ok', true,
      'credited', false,
      'delta', 0,
      'pointsBalance', COALESCE(current_balance,0),
      'dailyRemaining', GREATEST(daily_cap - rewarded_today, 0)
    );
  END IF;

  INSERT INTO public.point_transactions(user_id, delta, reason, ref_id)
  VALUES (_user_id, reward_points, 'video_watch', _video_id);

  RETURN jsonb_build_object(
    'ok', true,
    'credited', true,
    'delta', reward_points,
    'pointsBalance', COALESCE(current_balance,0) + reward_points,
    'dailyRemaining', GREATEST(daily_cap - rewarded_today - 1, 0)
  );
END;
$$;

REVOKE ALL ON FUNCTION public.native_reward_video_watch(uuid)
FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.native_reward_video_watch(uuid)
TO authenticated, service_role;
