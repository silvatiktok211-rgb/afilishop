-- 1) Saldo de créditos extras
CREATE TABLE public.vip_extra_search_credits (
  user_id uuid PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
  balance integer NOT NULL DEFAULT 0 CHECK (balance >= 0),
  total_purchased integer NOT NULL DEFAULT 0 CHECK (total_purchased >= 0),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

GRANT SELECT ON public.vip_extra_search_credits TO authenticated;
GRANT ALL ON public.vip_extra_search_credits TO service_role;
ALTER TABLE public.vip_extra_search_credits ENABLE ROW LEVEL SECURITY;

CREATE POLICY "Users read own extra credits"
  ON public.vip_extra_search_credits FOR SELECT TO authenticated
  USING (user_id = auth.uid() OR public.has_role(auth.uid(), 'admin'::public.app_role));

CREATE TRIGGER trg_vip_extra_search_credits_updated_at
  BEFORE UPDATE ON public.vip_extra_search_credits
  FOR EACH ROW EXECUTE FUNCTION public.update_updated_at_column();

-- 2) Solicitações de compra
CREATE TABLE public.vip_extra_search_purchases (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  quantity integer NOT NULL CHECK (quantity >= 1 AND quantity <= 100),
  unit_price_brl numeric(10,2) NOT NULL CHECK (unit_price_brl > 0),
  total_brl numeric(10,2) NOT NULL CHECK (total_brl > 0),
  provider text NOT NULL DEFAULT 'whatsapp' CHECK (provider IN ('whatsapp','google_play','manual')),
  status text NOT NULL DEFAULT 'pending' CHECK (status IN ('pending','approved','rejected')),
  notes text,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  resolved_at timestamptz,
  resolved_by uuid REFERENCES auth.users(id)
);

CREATE INDEX idx_vip_extra_purchases_status ON public.vip_extra_search_purchases (status, created_at DESC);
CREATE INDEX idx_vip_extra_purchases_user ON public.vip_extra_search_purchases (user_id, created_at DESC);

GRANT SELECT ON public.vip_extra_search_purchases TO authenticated;
GRANT ALL ON public.vip_extra_search_purchases TO service_role;
ALTER TABLE public.vip_extra_search_purchases ENABLE ROW LEVEL SECURITY;

CREATE POLICY "Users read own extra purchases"
  ON public.vip_extra_search_purchases FOR SELECT TO authenticated
  USING (user_id = auth.uid() OR public.has_role(auth.uid(), 'admin'::public.app_role));

CREATE POLICY "Admins manage extra purchases"
  ON public.vip_extra_search_purchases FOR UPDATE TO authenticated
  USING (public.has_role(auth.uid(), 'admin'::public.app_role))
  WITH CHECK (public.has_role(auth.uid(), 'admin'::public.app_role));

CREATE TRIGGER trg_vip_extra_search_purchases_updated_at
  BEFORE UPDATE ON public.vip_extra_search_purchases
  FOR EACH ROW EXECUTE FUNCTION public.update_updated_at_column();

-- 3) Preço unitário fixo, definido no servidor
CREATE OR REPLACE FUNCTION public.vip_extra_search_unit_price()
RETURNS numeric
LANGUAGE sql
IMMUTABLE
SET search_path TO 'public'
AS $$ SELECT 3.00::numeric $$;

-- 4) Criar solicitação apenas com a quantidade
CREATE OR REPLACE FUNCTION public.create_extra_search_request(_quantity integer, _provider text DEFAULT 'whatsapp')
RETURNS public.vip_extra_search_purchases
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path TO 'public'
AS $$
DECLARE
  me uuid := auth.uid();
  unit numeric := public.vip_extra_search_unit_price();
  row_out public.vip_extra_search_purchases;
BEGIN
  IF me IS NULL THEN RAISE EXCEPTION 'Não autenticado'; END IF;
  IF _quantity IS NULL OR _quantity < 1 OR _quantity > 100 THEN
    RAISE EXCEPTION 'Quantidade inválida (1 a 100)';
  END IF;
  IF _provider IS NULL OR _provider NOT IN ('whatsapp','google_play','manual') THEN
    _provider := 'whatsapp';
  END IF;

  INSERT INTO public.vip_extra_search_purchases (user_id, quantity, unit_price_brl, total_brl, provider, status)
  VALUES (me, _quantity, unit, (unit * _quantity)::numeric(10,2), _provider, 'pending')
  RETURNING * INTO row_out;

  RETURN row_out;
END;
$$;

-- 5) Consultar o próprio saldo
CREATE OR REPLACE FUNCTION public.get_my_extra_search_credits()
RETURNS integer
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path TO 'public'
AS $$
  SELECT COALESCE((
    SELECT balance FROM public.vip_extra_search_credits WHERE user_id = auth.uid()
  ), 0);
$$;

-- 6) Aprovar / rejeitar (admin), idempotente
CREATE OR REPLACE FUNCTION public.admin_approve_extra_search_request(_request_id uuid)
RETURNS public.vip_extra_search_purchases
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path TO 'public'
AS $$
DECLARE
  me uuid := auth.uid();
  req public.vip_extra_search_purchases;
BEGIN
  IF me IS NULL OR NOT public.has_role(me, 'admin'::public.app_role) THEN
    RAISE EXCEPTION 'Somente administradores podem aprovar compras';
  END IF;

  SELECT * INTO req FROM public.vip_extra_search_purchases WHERE id = _request_id FOR UPDATE;
  IF req.id IS NULL THEN RAISE EXCEPTION 'Solicitação não encontrada'; END IF;
  IF req.status = 'approved' THEN RETURN req; END IF;
  IF req.status <> 'pending' THEN RAISE EXCEPTION 'Solicitação já resolvida'; END IF;

  UPDATE public.vip_extra_search_purchases
     SET status = 'approved', resolved_at = now(), resolved_by = me
   WHERE id = _request_id
  RETURNING * INTO req;

  INSERT INTO public.vip_extra_search_credits (user_id, balance, total_purchased)
  VALUES (req.user_id, req.quantity, req.quantity)
  ON CONFLICT (user_id) DO UPDATE
    SET balance = public.vip_extra_search_credits.balance + EXCLUDED.balance,
        total_purchased = public.vip_extra_search_credits.total_purchased + EXCLUDED.total_purchased,
        updated_at = now();

  INSERT INTO public.notifications (user_id, title, body, type)
  VALUES (
    req.user_id,
    '⚡ ' || req.quantity || ' buscas extras liberadas',
    'Suas buscas extras já estão disponíveis no Assistente VIP.',
    'admin'::public.notification_type
  );

  RETURN req;
END;
$$;

CREATE OR REPLACE FUNCTION public.admin_reject_extra_search_request(_request_id uuid, _notes text DEFAULT NULL)
RETURNS public.vip_extra_search_purchases
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path TO 'public'
AS $$
DECLARE
  me uuid := auth.uid();
  req public.vip_extra_search_purchases;
BEGIN
  IF me IS NULL OR NOT public.has_role(me, 'admin'::public.app_role) THEN
    RAISE EXCEPTION 'Somente administradores podem rejeitar compras';
  END IF;

  UPDATE public.vip_extra_search_purchases
     SET status = 'rejected', resolved_at = now(), resolved_by = me,
         notes = COALESCE(_notes, notes)
   WHERE id = _request_id AND status = 'pending'
  RETURNING * INTO req;

  IF req.id IS NULL THEN
    SELECT * INTO req FROM public.vip_extra_search_purchases WHERE id = _request_id;
    IF req.id IS NULL THEN RAISE EXCEPTION 'Solicitação não encontrada'; END IF;
  END IF;

  RETURN req;
END;
$$;

-- 7) Consumo: primeiro plano diário, depois créditos extras (atômico)
CREATE OR REPLACE FUNCTION public.consume_vip_ai_search(_user_id uuid, _day date, _limit integer)
RETURNS TABLE(allowed boolean, used integer)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path TO 'public'
AS $$
DECLARE
  next_count integer;
  current_count integer;
  effective_limit integer;
  extra_left integer;
BEGIN
  IF _user_id IS NULL THEN
    RAISE EXCEPTION 'Usuário inválido';
  END IF;

  effective_limit := public.vip_ai_daily_limit(_user_id);

  INSERT INTO public.vip_ai_search_usage (user_id, day, count, updated_at)
  VALUES (_user_id, _day, 0, now())
  ON CONFLICT (user_id, day) DO NOTHING;

  IF effective_limit > 0 THEN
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
  END IF;

  -- Limite normal esgotado: tenta consumir 1 crédito extra atomicamente.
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
     WHERE user_id = _user_id AND day = _day
    RETURNING count INTO next_count;
    RETURN QUERY SELECT true, COALESCE(next_count, 0);
    RETURN;
  END IF;

  SELECT count INTO current_count
    FROM public.vip_ai_search_usage
   WHERE user_id = _user_id AND day = _day;

  RETURN QUERY SELECT false, COALESCE(current_count, 0);
END;
$$;