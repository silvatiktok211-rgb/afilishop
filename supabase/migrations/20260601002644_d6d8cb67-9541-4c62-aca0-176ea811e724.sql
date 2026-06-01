
-- 1. Adicionar colunas de streak em profiles
ALTER TABLE public.profiles
  ADD COLUMN IF NOT EXISTS ultimo_acesso date,
  ADD COLUMN IF NOT EXISTS streak_atual integer NOT NULL DEFAULT 0,
  ADD COLUMN IF NOT EXISTS streak_maximo integer NOT NULL DEFAULT 0,
  ADD COLUMN IF NOT EXISTS beneficio_streak text;

-- 2. Tabela de performance mensal
CREATE TABLE IF NOT EXISTS public.monthly_performance (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid NOT NULL,
  mes_referencia text NOT NULL,
  cliques_recebidos integer NOT NULL DEFAULT 0,
  cliques_perdidos integer NOT NULL DEFAULT 0,
  comissao_estimada numeric NOT NULL DEFAULT 0,
  comissao_perdida numeric NOT NULL DEFAULT 0,
  posicao_media numeric NOT NULL DEFAULT 0,
  updated_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (user_id, mes_referencia)
);

GRANT SELECT, INSERT, UPDATE ON public.monthly_performance TO authenticated;
GRANT ALL ON public.monthly_performance TO service_role;

ALTER TABLE public.monthly_performance ENABLE ROW LEVEL SECURITY;

CREATE POLICY "Users view own performance" ON public.monthly_performance
  FOR SELECT TO authenticated USING (auth.uid() = user_id OR has_role(auth.uid(), 'admin'::app_role));
CREATE POLICY "Admins manage performance" ON public.monthly_performance
  FOR ALL TO authenticated
  USING (has_role(auth.uid(), 'admin'::app_role))
  WITH CHECK (has_role(auth.uid(), 'admin'::app_role));

-- 3. Cache de cliques perdidos por produto/mês
CREATE TABLE IF NOT EXISTS public.lost_clicks_cache (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid NOT NULL,
  product_id uuid NOT NULL,
  cliques_perdidos integer NOT NULL DEFAULT 0,
  comissao_perdida numeric NOT NULL DEFAULT 0,
  mes_referencia text NOT NULL,
  updated_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (user_id, product_id, mes_referencia)
);

GRANT SELECT, INSERT, UPDATE ON public.lost_clicks_cache TO authenticated;
GRANT ALL ON public.lost_clicks_cache TO service_role;

ALTER TABLE public.lost_clicks_cache ENABLE ROW LEVEL SECURITY;

CREATE POLICY "Users view own lost clicks" ON public.lost_clicks_cache
  FOR SELECT TO authenticated USING (auth.uid() = user_id OR has_role(auth.uid(), 'admin'::app_role));
CREATE POLICY "Admins manage lost clicks" ON public.lost_clicks_cache
  FOR ALL TO authenticated
  USING (has_role(auth.uid(), 'admin'::app_role))
  WITH CHECK (has_role(auth.uid(), 'admin'::app_role));

-- 4. Função para atualizar streak no login
CREATE OR REPLACE FUNCTION public.touch_user_streak()
RETURNS TABLE(streak_atual integer, streak_maximo integer, beneficio_streak text)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  me uuid := auth.uid();
  hoje date := (now() at time zone 'America/Sao_Paulo')::date;
  prof public.profiles;
  novo_streak integer;
  novo_max integer;
  novo_beneficio text;
BEGIN
  IF me IS NULL THEN RAISE EXCEPTION 'Not authenticated'; END IF;

  SELECT * INTO prof FROM public.profiles WHERE id = me;
  IF prof.id IS NULL THEN
    RETURN QUERY SELECT 0, 0, NULL::text;
    RETURN;
  END IF;

  IF prof.ultimo_acesso = hoje THEN
    novo_streak := prof.streak_atual;
  ELSIF prof.ultimo_acesso = hoje - 1 THEN
    novo_streak := COALESCE(prof.streak_atual, 0) + 1;
  ELSE
    novo_streak := 1;
  END IF;

  novo_max := GREATEST(novo_streak, COALESCE(prof.streak_maximo, 0));

  novo_beneficio := CASE
    WHEN novo_streak >= 30 THEN 'slot_bonus'
    WHEN novo_streak >= 14 THEN 'destaque_leve'
    WHEN novo_streak >= 7  THEN 'no_expiry'
    WHEN novo_streak >= 3  THEN 'consistente'
    ELSE NULL
  END;

  UPDATE public.profiles
    SET ultimo_acesso = hoje,
        streak_atual = novo_streak,
        streak_maximo = novo_max,
        beneficio_streak = novo_beneficio
    WHERE id = me;

  RETURN QUERY SELECT novo_streak, novo_max, novo_beneficio;
END $$;

REVOKE EXECUTE ON FUNCTION public.touch_user_streak() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.touch_user_streak() TO authenticated;

-- 5. Posição de um usuário num produto + concorrentes de plano superior
CREATE OR REPLACE FUNCTION public.get_product_ranking_for_user(_product_id uuid, _user_id uuid)
RETURNS TABLE(posicao integer, total_vendedores integer, plano_atual integer, planos_acima_count integer, melhor_plano_acima integer)
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  me_tier integer;
BEGIN
  SELECT COALESCE(p.priority_tier, 0) INTO me_tier
  FROM public.products p WHERE p.id = _product_id AND p.created_by = _user_id;

  RETURN QUERY
  WITH ranked AS (
    SELECT p.created_by, p.priority_tier,
           ROW_NUMBER() OVER (ORDER BY p.priority_tier DESC, p.created_at ASC) AS pos
    FROM public.products p
    WHERE p.title IN (SELECT title FROM public.products WHERE id = _product_id)
  )
  SELECT
    (SELECT pos::integer FROM ranked WHERE created_by = _user_id LIMIT 1),
    (SELECT COUNT(*)::integer FROM ranked),
    me_tier,
    (SELECT COUNT(*)::integer FROM ranked WHERE priority_tier > me_tier),
    (SELECT MAX(priority_tier)::integer FROM ranked WHERE priority_tier > me_tier);
END $$;

REVOKE EXECUTE ON FUNCTION public.get_product_ranking_for_user(uuid, uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.get_product_ranking_for_user(uuid, uuid) TO authenticated;

-- 6. Ranking mensal global
CREATE OR REPLACE FUNCTION public.get_monthly_ranking(_mes text, _limit integer DEFAULT 20)
RETURNS TABLE(user_id uuid, display_name text, avatar_url text, tier integer, total_cliques bigint)
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
  SELECT
    pr.id,
    pr.display_name,
    pr.avatar_url,
    COALESCE(us.tier, 0)::integer,
    COUNT(pc.id)::bigint AS total_cliques
  FROM public.product_clicks pc
  JOIN public.products p ON p.id = pc.product_id
  JOIN public.profiles pr ON pr.id = p.created_by
  LEFT JOIN public.user_subscriptions us ON us.user_id = pr.id
  WHERE to_char(pc.clicked_at AT TIME ZONE 'America/Sao_Paulo', 'YYYY-MM') = _mes
    AND COALESCE(pr.is_banned, false) = false
  GROUP BY pr.id, pr.display_name, pr.avatar_url, us.tier
  ORDER BY total_cliques DESC
  LIMIT _limit;
$$;

REVOKE EXECUTE ON FUNCTION public.get_monthly_ranking(text, integer) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.get_monthly_ranking(text, integer) TO anon, authenticated;
