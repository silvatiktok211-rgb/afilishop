-- Professional: 35 slots, R$ 87,50/mês e 35 buscas/dia no Assistente VIP.
-- Mantém o banco como autoridade final para catálogo, assinaturas ativas e limite de buscas.

UPDATE public.subscription_plans
SET slots = 35,
    price_brl = 87.50,
    duration_days = 30
WHERE code = 'professional';

-- Atualiza imediatamente usuários que já estão no Professional.
-- Publicações existentes não são apagadas; apenas novas publicações passam a respeitar o novo teto.
UPDATE public.user_subscriptions us
SET slots_total = 35
FROM public.subscription_plans sp
WHERE us.plan_id = sp.id
  AND sp.code = 'professional'
  AND us.status = 'active';

-- A tela de detalhes dos planos lê plan_features diretamente do banco.
-- Alinha a exibição "IA PRO" ao novo limite comercial do Professional.
UPDATE public.plan_features
SET limit_value = 35,
    limit_period = 'day',
    updated_at = now()
WHERE key = 'ai_pro';

-- Reforça os limites no banco para que chamadas diretas também respeitem o plano.
CREATE OR REPLACE FUNCTION public.consume_vip_ai_search(
  _user_id uuid,
  _day date,
  _limit integer
)
RETURNS TABLE(allowed boolean, used integer)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  next_count integer;
  current_count integer;
  effective_limit integer;
  user_tier integer;
BEGIN
  IF _user_id IS NULL THEN
    RAISE EXCEPTION 'Usuário inválido';
  END IF;

  user_tier := public.effective_tier(_user_id);
  effective_limit := CASE
    WHEN user_tier >= 3 THEN 300
    WHEN user_tier = 2 THEN 35
    WHEN user_tier = 1 THEN 20
    ELSE 5
  END;

  -- Nunca aceita do chamador um limite superior ao permitido pelo plano.
  IF _limit IS NOT NULL AND _limit >= 0 THEN
    effective_limit := LEAST(effective_limit, _limit);
  END IF;

  INSERT INTO public.vip_ai_search_usage (user_id, day, count, updated_at)
  VALUES (_user_id, _day, 0, now())
  ON CONFLICT (user_id, day) DO NOTHING;

  UPDATE public.vip_ai_search_usage
     SET count = count + 1,
         updated_at = now()
   WHERE user_id = _user_id
     AND day = _day
     AND count < effective_limit
  RETURNING count INTO next_count;

  IF next_count IS NOT NULL THEN
    RETURN QUERY SELECT true, next_count;
    RETURN;
  END IF;

  SELECT count INTO current_count
    FROM public.vip_ai_search_usage
   WHERE user_id = _user_id
     AND day = _day;

  RETURN QUERY SELECT false, COALESCE(current_count, 0);
END;
$$;

REVOKE ALL ON FUNCTION public.consume_vip_ai_search(uuid, date, integer) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.consume_vip_ai_search(uuid, date, integer) TO service_role;
