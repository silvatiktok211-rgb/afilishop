-- Atomicidade para o Assistente VIP e publicação Mercado Livre.
-- As funções ficam restritas ao service_role, usado exclusivamente pelas server functions.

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
BEGIN
  IF _user_id IS NULL THEN
    RAISE EXCEPTION 'Usuário inválido';
  END IF;
  IF _limit < 0 THEN
    RAISE EXCEPTION 'Limite inválido';
  END IF;

  INSERT INTO public.vip_ai_search_usage (user_id, day, count, updated_at)
  VALUES (_user_id, _day, 0, now())
  ON CONFLICT (user_id, day) DO NOTHING;

  UPDATE public.vip_ai_search_usage
     SET count = count + 1,
         updated_at = now()
   WHERE user_id = _user_id
     AND day = _day
     AND count < _limit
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

CREATE OR REPLACE FUNCTION public.reserve_ml_product_slot(_user_id uuid)
RETURNS integer
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  capacity integer;
  used_slots integer;
  next_slot integer;
BEGIN
  IF _user_id IS NULL THEN
    RAISE EXCEPTION 'Usuário inválido';
  END IF;

  -- Serializa reservas do mesmo usuário. A inserção subsequente ainda trata
  -- conflito de unicidade, porque a reserva e a gravação ocorrem em requests
  -- separados no servidor de aplicação.
  PERFORM pg_advisory_xact_lock(hashtext('ml_products:' || _user_id::text));

  SELECT GREATEST(0, COALESCE(slots_total, 0) + COALESCE(extra_slots, 0))
    INTO capacity
    FROM public.user_subscriptions
   WHERE user_id = _user_id
     AND status = 'active'
     AND (expires_at IS NULL OR expires_at > now())
   LIMIT 1;

  IF capacity IS NULL OR capacity < 1 THEN
    RAISE EXCEPTION 'Sem plano ativo com slots de publicação disponíveis';
  END IF;

  SELECT count(*) INTO used_slots
    FROM public.ml_products
   WHERE user_id = _user_id;

  IF used_slots >= capacity THEN
    RAISE EXCEPTION 'Sem slots disponíveis. Faça upgrade do seu plano.';
  END IF;

  SELECT candidate INTO next_slot
    FROM generate_series(1, capacity) AS candidate
   WHERE NOT EXISTS (
     SELECT 1
       FROM public.ml_products p
      WHERE p.user_id = _user_id
        AND p.slot_number = candidate
   )
   ORDER BY candidate
   LIMIT 1;

  IF next_slot IS NULL THEN
    RAISE EXCEPTION 'Não foi possível reservar um slot de publicação';
  END IF;

  RETURN next_slot;
END;
$$;

REVOKE ALL ON FUNCTION public.reserve_ml_product_slot(uuid) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.reserve_ml_product_slot(uuid) TO service_role;
