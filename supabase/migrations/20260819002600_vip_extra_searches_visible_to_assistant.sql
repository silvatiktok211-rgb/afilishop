-- Mantém separado o limite normal do plano e o total disponível no Assistente.
-- Isso permite ao frontend legado usar remaining sem bloquear créditos extras.

CREATE OR REPLACE FUNCTION public.vip_ai_plan_daily_limit(_user_id uuid)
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

-- Retorna o total de buscas ainda utilizáveis hoje pelo contador atual:
-- limite normal + créditos extras já usados hoje + saldo extra ainda disponível.
CREATE OR REPLACE FUNCTION public.vip_ai_daily_limit(_user_id uuid)
RETURNS integer
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  base_limit integer;
  current_count integer;
  extra_balance integer;
  extra_spent_today integer;
BEGIN
  IF _user_id IS NULL THEN
    RETURN 0;
  END IF;

  base_limit := public.vip_ai_plan_daily_limit(_user_id);

  SELECT COALESCE(v.count, 0)
    INTO current_count
    FROM public.vip_ai_search_usage v
   WHERE v.user_id = _user_id
     AND v.day = CURRENT_DATE;
  current_count := COALESCE(current_count, 0);

  SELECT COALESCE(c.balance, 0)
    INTO extra_balance
    FROM public.vip_extra_search_credits c
   WHERE c.user_id = _user_id;
  extra_balance := COALESCE(extra_balance, 0);

  extra_spent_today := GREATEST(current_count - base_limit, 0);
  RETURN base_limit + extra_spent_today + extra_balance;
END;
$$;

-- Consome primeiro o limite normal do plano. Só depois debita 1 crédito extra.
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
  base_limit integer;
  extra_left integer;
BEGIN
  IF _user_id IS NULL THEN
    RAISE EXCEPTION 'Usuário inválido';
  END IF;

  base_limit := public.vip_ai_plan_daily_limit(_user_id);

  INSERT INTO public.vip_ai_search_usage (user_id, day, count, updated_at)
  VALUES (_user_id, _day, 0, now())
  ON CONFLICT (user_id, day) DO NOTHING;

  IF base_limit > 0 THEN
    UPDATE public.vip_ai_search_usage
       SET count = count + 1,
           updated_at = now()
     WHERE user_id = _user_id
       AND day = _day
       AND count < base_limit
    RETURNING count INTO next_count;

    IF next_count IS NOT NULL THEN
      RETURN QUERY SELECT true, next_count;
      RETURN;
    END IF;
  END IF;

  UPDATE public.vip_extra_search_credits
     SET balance = balance - 1,
         updated_at = now()
   WHERE user_id = _user_id
     AND balance > 0
  RETURNING balance INTO extra_left;

  IF extra_left IS NOT NULL THEN
    UPDATE public.vip_ai_search_usage
       SET count = count + 1,
           updated_at = now()
     WHERE user_id = _user_id
       AND day = _day
    RETURNING count INTO next_count;

    RETURN QUERY SELECT true, COALESCE(next_count, 0);
    RETURN;
  END IF;

  SELECT count INTO current_count
    FROM public.vip_ai_search_usage
   WHERE user_id = _user_id
     AND day = _day;

  RETURN QUERY SELECT false, COALESCE(current_count, 0);
END;
$$;

REVOKE ALL ON FUNCTION public.vip_ai_plan_daily_limit(uuid) FROM PUBLIC;
REVOKE ALL ON FUNCTION public.vip_ai_daily_limit(uuid) FROM PUBLIC;
REVOKE ALL ON FUNCTION public.consume_vip_ai_search(uuid, date, integer) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.vip_ai_plan_daily_limit(uuid) TO service_role;
GRANT EXECUTE ON FUNCTION public.vip_ai_daily_limit(uuid) TO service_role;
GRANT EXECUTE ON FUNCTION public.consume_vip_ai_search(uuid, date, integer) TO service_role;