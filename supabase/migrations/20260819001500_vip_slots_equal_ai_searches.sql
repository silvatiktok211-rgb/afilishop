-- Regra global dos planos: quantidade de slots = quantidade de buscas diárias na IA.
-- Valores atuais:
-- Iniciante: 3 slots / 3 buscas
-- Empreendedor: 20 slots / 20 buscas
-- Professional: 35 slots / 35 buscas
-- Dominante: 45 slots / 45 buscas

UPDATE public.plan_features
SET limit_value = 3,
    limit_period = 'day',
    updated_at = now()
WHERE key = 'ai_basic';

UPDATE public.plan_features
SET limit_value = 20,
    limit_period = 'day',
    updated_at = now()
WHERE key = 'ai_sales';

UPDATE public.plan_features
SET limit_value = 35,
    limit_period = 'day',
    updated_at = now()
WHERE key = 'ai_pro';

UPDATE public.plan_features
SET limit_value = 45,
    limit_period = 'day',
    updated_at = now()
WHERE key = 'ai_dominante';

-- Mantém assinaturas ativas alinhadas ao catálogo de planos.
UPDATE public.user_subscriptions us
SET slots_total = sp.slots
FROM public.subscription_plans sp
WHERE us.plan_id = sp.id
  AND us.status = 'active';

-- Fonte única do limite diário da IA: os slots do plano efetivo do usuário.
CREATE OR REPLACE FUNCTION public.vip_ai_daily_limit(_user_id uuid)
RETURNS integer
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  user_tier integer;
  plan_limit integer;
BEGIN
  IF _user_id IS NULL THEN
    RETURN 0;
  END IF;

  user_tier := public.effective_tier(_user_id);

  SELECT sp.slots
    INTO plan_limit
    FROM public.subscription_plans sp
   WHERE sp.tier <= user_tier
   ORDER BY sp.tier DESC
   LIMIT 1;

  RETURN COALESCE(plan_limit, 0);
END;
$$;

REVOKE ALL ON FUNCTION public.vip_ai_daily_limit(uuid) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.vip_ai_daily_limit(uuid) TO service_role;

-- A função de consumo ignora qualquer limite maior vindo do cliente/backend
-- e usa sempre o valor calculado diretamente a partir dos slots do plano.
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
BEGIN
  IF _user_id IS NULL THEN
    RAISE EXCEPTION 'Usuário inválido';
  END IF;

  effective_limit := public.vip_ai_daily_limit(_user_id);

  IF effective_limit <= 0 THEN
    RETURN QUERY SELECT false, 0;
    RETURN;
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
