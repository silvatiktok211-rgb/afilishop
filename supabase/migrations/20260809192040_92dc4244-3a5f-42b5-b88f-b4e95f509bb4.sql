-- =========================================================
-- 1. Catálogo central de recursos por plano
-- =========================================================
CREATE TABLE public.plan_features (
  key text PRIMARY KEY,
  name text NOT NULL,
  description text,
  min_tier integer NOT NULL DEFAULT 0,
  limit_value integer,
  limit_period text,
  is_active boolean NOT NULL DEFAULT true,
  sort_order integer NOT NULL DEFAULT 0,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

GRANT SELECT ON public.plan_features TO anon;
GRANT SELECT ON public.plan_features TO authenticated;
GRANT ALL ON public.plan_features TO service_role;

ALTER TABLE public.plan_features ENABLE ROW LEVEL SECURITY;

CREATE POLICY "plan_features_public_read" ON public.plan_features
  FOR SELECT USING (true);
CREATE POLICY "plan_features_admin_write" ON public.plan_features
  FOR ALL TO authenticated
  USING (public.has_role(auth.uid(), 'admin'::public.app_role))
  WITH CHECK (public.has_role(auth.uid(), 'admin'::public.app_role));

CREATE TRIGGER trg_plan_features_updated
  BEFORE UPDATE ON public.plan_features
  FOR EACH ROW EXECUTE FUNCTION public.update_updated_at_column();

-- =========================================================
-- 2. Controle real de utilização de benefícios
-- =========================================================
CREATE TABLE public.feature_usage (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  feature_key text NOT NULL,
  period_start date NOT NULL,
  used_count integer NOT NULL DEFAULT 0,
  last_used_at timestamptz,
  ref_id uuid,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (user_id, feature_key, period_start)
);

GRANT SELECT ON public.feature_usage TO authenticated;
GRANT ALL ON public.feature_usage TO service_role;

ALTER TABLE public.feature_usage ENABLE ROW LEVEL SECURITY;

CREATE POLICY "feature_usage_own_read" ON public.feature_usage
  FOR SELECT TO authenticated USING (user_id = auth.uid());
CREATE POLICY "feature_usage_admin_read" ON public.feature_usage
  FOR SELECT TO authenticated USING (public.has_role(auth.uid(), 'admin'::public.app_role));

CREATE TRIGGER trg_feature_usage_updated
  BEFORE UPDATE ON public.feature_usage
  FOR EACH ROW EXECUTE FUNCTION public.update_updated_at_column();

-- =========================================================
-- 3. Boosts de produto
-- =========================================================
CREATE TABLE public.product_boosts (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  product_id uuid NOT NULL REFERENCES public.products(id) ON DELETE CASCADE,
  user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  kind text NOT NULL DEFAULT 'auto',
  weight integer NOT NULL DEFAULT 1,
  source text NOT NULL DEFAULT 'plan',
  starts_at timestamptz NOT NULL DEFAULT now(),
  ends_at timestamptz NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX idx_product_boosts_active ON public.product_boosts (product_id, ends_at DESC);
CREATE INDEX idx_product_boosts_user ON public.product_boosts (user_id, created_at DESC);

GRANT SELECT ON public.product_boosts TO anon;
GRANT SELECT ON public.product_boosts TO authenticated;
GRANT ALL ON public.product_boosts TO service_role;

ALTER TABLE public.product_boosts ENABLE ROW LEVEL SECURITY;

CREATE POLICY "product_boosts_public_read_active" ON public.product_boosts
  FOR SELECT USING (ends_at > now());
CREATE POLICY "product_boosts_own_read" ON public.product_boosts
  FOR SELECT TO authenticated USING (user_id = auth.uid());
CREATE POLICY "product_boosts_admin_all" ON public.product_boosts
  FOR ALL TO authenticated
  USING (public.has_role(auth.uid(), 'admin'::public.app_role))
  WITH CHECK (public.has_role(auth.uid(), 'admin'::public.app_role));

CREATE TRIGGER trg_product_boosts_updated
  BEFORE UPDATE ON public.product_boosts
  FOR EACH ROW EXECUTE FUNCTION public.update_updated_at_column();

-- =========================================================
-- 4. Transações de assinatura
-- =========================================================
CREATE TABLE public.subscription_transactions (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  plan_id uuid NOT NULL REFERENCES public.subscription_plans(id),
  provider text NOT NULL DEFAULT 'manual',
  transaction_id text,
  purchase_token text,
  amount_brl numeric NOT NULL DEFAULT 0,
  currency text NOT NULL DEFAULT 'BRL',
  status text NOT NULL DEFAULT 'pending',
  auto_renewing boolean NOT NULL DEFAULT false,
  period_start timestamptz,
  period_end timestamptz,
  cancelled_at timestamptz,
  last_validated_at timestamptz,
  raw jsonb NOT NULL DEFAULT '{}'::jsonb,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX idx_subscription_tx_token
  ON public.subscription_transactions (provider, purchase_token)
  WHERE purchase_token IS NOT NULL;

GRANT SELECT ON public.subscription_transactions TO authenticated;
GRANT ALL ON public.subscription_transactions TO service_role;

ALTER TABLE public.subscription_transactions ENABLE ROW LEVEL SECURITY;

CREATE POLICY "subscription_tx_own_read" ON public.subscription_transactions
  FOR SELECT TO authenticated USING (user_id = auth.uid());
CREATE POLICY "subscription_tx_admin_all" ON public.subscription_transactions
  FOR ALL TO authenticated
  USING (public.has_role(auth.uid(), 'admin'::public.app_role))
  WITH CHECK (public.has_role(auth.uid(), 'admin'::public.app_role));

CREATE TRIGGER trg_subscription_tx_updated
  BEFORE UPDATE ON public.subscription_transactions
  FOR EACH ROW EXECUTE FUNCTION public.update_updated_at_column();

-- =========================================================
-- 5. Funções centrais de entitlements
-- =========================================================
CREATE OR REPLACE FUNCTION public.effective_tier(_user_id uuid)
RETURNS integer
LANGUAGE sql
STABLE SECURITY DEFINER
SET search_path = public
AS $$
  SELECT CASE
    WHEN public.has_any_role(_user_id, ARRAY['admin'::public.app_role,'editor'::public.app_role]) THEN 3
    ELSE COALESCE((
      SELECT us.tier FROM public.user_subscriptions us
      WHERE us.user_id = _user_id
        AND us.status = 'active'
        AND (us.expires_at IS NULL OR us.expires_at > now())
      LIMIT 1
    ), 0)
  END;
$$;

CREATE OR REPLACE FUNCTION public.has_feature(_user_id uuid, _feature_key text)
RETURNS boolean
LANGUAGE sql
STABLE SECURITY DEFINER
SET search_path = public
AS $$
  SELECT EXISTS (
    SELECT 1 FROM public.plan_features f
    WHERE f.key = _feature_key
      AND f.is_active
      AND public.effective_tier(_user_id) >= f.min_tier
  );
$$;

-- Consome um benefício com limite por período. Retorna o uso restante.
CREATE OR REPLACE FUNCTION public.consume_feature(_feature_key text, _ref_id uuid DEFAULT NULL)
RETURNS TABLE(allowed boolean, used integer, limit_value integer, period_start date)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  me uuid := auth.uid();
  f public.plan_features%ROWTYPE;
  pstart date;
  cur integer := 0;
BEGIN
  IF me IS NULL THEN RAISE EXCEPTION 'Não autenticado'; END IF;

  SELECT * INTO f FROM public.plan_features WHERE key = _feature_key AND is_active;
  IF f.key IS NULL THEN RAISE EXCEPTION 'Recurso indisponível'; END IF;

  IF public.effective_tier(me) < f.min_tier THEN
    RAISE EXCEPTION 'Seu plano atual não inclui este recurso';
  END IF;

  pstart := CASE
    WHEN f.limit_period = 'day'   THEN (now() AT TIME ZONE 'America/Sao_Paulo')::date
    WHEN f.limit_period = 'week'  THEN date_trunc('week', now() AT TIME ZONE 'America/Sao_Paulo')::date
    WHEN f.limit_period = 'month' THEN date_trunc('month', now() AT TIME ZONE 'America/Sao_Paulo')::date
    ELSE '1970-01-01'::date
  END;

  INSERT INTO public.feature_usage (user_id, feature_key, period_start, used_count, last_used_at, ref_id)
  VALUES (me, _feature_key, pstart, 0, NULL, _ref_id)
  ON CONFLICT (user_id, feature_key, period_start) DO NOTHING;

  SELECT used_count INTO cur FROM public.feature_usage
   WHERE user_id = me AND feature_key = _feature_key AND period_start = pstart;

  IF f.limit_value IS NOT NULL AND cur >= f.limit_value THEN
    RAISE EXCEPTION 'Limite do período já utilizado (% de %)', cur, f.limit_value;
  END IF;

  UPDATE public.feature_usage
     SET used_count = used_count + 1,
         last_used_at = now(),
         ref_id = COALESCE(_ref_id, ref_id)
   WHERE user_id = me AND feature_key = _feature_key AND period_start = pstart
   RETURNING used_count INTO cur;

  RETURN QUERY SELECT true, cur, f.limit_value, pstart;
END;
$$;

-- Impulsiona um produto do próprio usuário respeitando o plano
CREATE OR REPLACE FUNCTION public.boost_product(_product_id uuid, _kind text DEFAULT 'auto')
RETURNS uuid
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  me uuid := auth.uid();
  owner uuid;
  t integer;
  fkey text;
  hours integer;
  w integer;
  new_id uuid;
BEGIN
  IF me IS NULL THEN RAISE EXCEPTION 'Não autenticado'; END IF;

  SELECT created_by INTO owner FROM public.products WHERE id = _product_id;
  IF owner IS NULL THEN RAISE EXCEPTION 'Produto não encontrado'; END IF;
  IF owner <> me AND NOT public.has_role(me, 'admin'::public.app_role) THEN
    RAISE EXCEPTION 'Você só pode impulsionar seus próprios produtos';
  END IF;

  t := public.effective_tier(me);

  IF _kind = 'weekly_promotion' THEN
    fkey := 'weekly_promotion'; hours := 168; w := 30;
  ELSIF t >= 3 THEN
    fkey := 'boost_premium'; hours := 72; w := 20;
  ELSE
    fkey := 'boost_auto'; hours := 24; w := 10;
  END IF;

  PERFORM public.consume_feature(fkey, _product_id);

  INSERT INTO public.product_boosts (product_id, user_id, kind, weight, source, ends_at)
  VALUES (_product_id, owner, fkey, w, 'plan', now() + make_interval(hours => hours))
  RETURNING id INTO new_id;

  RETURN new_id;
END;
$$;

-- Expira assinaturas vencidas sem apagar produtos
CREATE OR REPLACE FUNCTION public.expire_subscriptions()
RETURNS integer
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  free_plan public.subscription_plans%ROWTYPE;
  n integer := 0;
BEGIN
  SELECT * INTO free_plan FROM public.subscription_plans WHERE code = 'free' LIMIT 1;

  WITH expired AS (
    UPDATE public.user_subscriptions us
       SET status = 'expired',
           tier = 0,
           plan_id = COALESCE(free_plan.id, us.plan_id),
           slots_total = COALESCE(free_plan.slots, 1)
     WHERE us.status = 'active'
       AND us.expires_at IS NOT NULL
       AND us.expires_at <= now()
    RETURNING us.user_id
  )
  SELECT count(*) INTO n FROM expired;

  UPDATE public.subscription_transactions
     SET status = 'expired'
   WHERE status = 'active' AND period_end IS NOT NULL AND period_end <= now();

  RETURN n;
END;
$$;

-- =========================================================
-- 6. Impedir que o usuário altere o próprio plano pelo frontend
-- =========================================================
CREATE OR REPLACE FUNCTION public.protect_subscription_fields()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
  IF auth.uid() IS NOT NULL AND NOT public.has_role(auth.uid(), 'admin'::public.app_role) THEN
    IF NEW.plan_id IS DISTINCT FROM OLD.plan_id
       OR NEW.tier IS DISTINCT FROM OLD.tier
       OR NEW.slots_total IS DISTINCT FROM OLD.slots_total
       OR NEW.extra_slots IS DISTINCT FROM OLD.extra_slots
       OR NEW.status IS DISTINCT FROM OLD.status
       OR NEW.expires_at IS DISTINCT FROM OLD.expires_at THEN
      RAISE EXCEPTION 'Somente o sistema pode alterar dados do plano';
    END IF;
  END IF;
  RETURN NEW;
END;
$$;

CREATE TRIGGER trg_protect_subscription_fields
  BEFORE UPDATE ON public.user_subscriptions
  FOR EACH ROW EXECUTE FUNCTION public.protect_subscription_fields();

-- =========================================================
-- 7. Catálogo inicial de recursos
-- =========================================================
INSERT INTO public.plan_features (key, name, description, min_tier, limit_value, limit_period, sort_order) VALUES
  ('products_basic',      'Criar produtos',              'Publicar produtos de afiliado',                 0, NULL,  NULL,   10),
  ('ai_basic',            'IA básica',                   'Assistente de IA com limite diário',            0, 5,     'day',  20),
  ('analytics_basic',     'Analytics básico',            'Visualizações e cliques',                       0, NULL,  NULL,   30),
  ('verified_badge',      'Selo verificado',             'Selo de vendedor verificado',                   1, NULL,  NULL,   40),
  ('ai_sales',            'IA de vendas',                'Títulos, descrições, CTA e hashtags',           1, 30,    'day',  50),
  ('analytics_full',      'Analytics completo',          'CTR, período e ranking de produtos',            1, NULL,  NULL,   60),
  ('pro_showcase',        'Vitrine profissional',        'Layout profissional da vitrine',                1, NULL,  NULL,   70),
  ('smart_thumbnail',     'Thumbnail inteligente',       'Otimização da apresentação do produto',         1, NULL,  NULL,   80),
  ('auto_insights',       'Insights automáticos',        'Recomendações baseadas em dados reais',         1, NULL,  NULL,   90),
  ('priority_basic',      'Prioridade básica',           'Exposição acima do plano gratuito',             1, NULL,  NULL,  100),
  ('ai_pro',              'IA PRO',                      'Estratégia, argumentos e roteiros',             2, 100,   'day', 110),
  ('how_to_sell',         'Como vender este produto',    'Análise completa de venda pela IA',             2, 50,    'day', 120),
  ('video_script',        'Roteiro de vídeo IA',         'Roteiros para vídeos curtos',                   2, 50,    'day', 130),
  ('boost_auto',          'Boost automático',            'Impulsionamento de produtos',                   2, 3,     'day', 140),
  ('analytics_advanced',  'Analytics avançado',          'Evolução, comparações e tendências',            2, NULL,  NULL,  150),
  ('auto_recommendations','Recomendações automáticas',   'Alertas de desempenho por produto',             2, NULL,  NULL,  160),
  ('priority_high',       'Prioridade alta',             'Exposição acima dos planos inferiores',         2, NULL,  NULL,  170),
  ('priority_max',        'Prioridade máxima',           'Maior prioridade de exposição',                 3, NULL,  NULL,  180),
  ('vip_showcase',        'Vitrine VIP',                 'Apresentação diferenciada dos produtos',        3, NULL,  NULL,  190),
  ('ai_dominante',        'IA Dominante',                'Todos os recursos avançados de IA',             3, 300,   'day', 200),
  ('ai_consultant',       'Consultor IA',                'Assistente consultivo no painel',               3, 100,   'day', 210),
  ('boost_premium',       'Boost premium',               'Impulsionamento premium de produtos',           3, 5,     'day', 220),
  ('weekly_promotion',    'Promoção semanal',            '1 promoção patrocinada por semana',             3, 1,     'week',230);