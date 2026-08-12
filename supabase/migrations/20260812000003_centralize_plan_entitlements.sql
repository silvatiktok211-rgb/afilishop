-- Fonte única de verdade operacional para ativar, expirar e autorizar planos.
-- O catálogo em subscription_plans define slots e duração; plan_features define recursos.

CREATE OR REPLACE FUNCTION public.activate_subscription_plan(
  _user_id uuid,
  _plan_id uuid
)
RETURNS public.user_subscriptions
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  actor uuid := auth.uid();
  selected_plan public.subscription_plans%ROWTYPE;
  current_sub public.user_subscriptions%ROWTYPE;
  result public.user_subscriptions%ROWTYPE;
  plan_expiry timestamptz;
BEGIN
  IF actor IS NULL OR NOT public.has_role(actor, 'admin'::public.app_role) THEN
    RAISE EXCEPTION 'Apenas administradores podem ativar planos manualmente';
  END IF;

  SELECT * INTO selected_plan
    FROM public.subscription_plans
   WHERE id = _plan_id AND is_active
   LIMIT 1;
  IF selected_plan.id IS NULL THEN
    RAISE EXCEPTION 'Plano ativo não encontrado';
  END IF;

  SELECT * INTO current_sub
    FROM public.user_subscriptions
   WHERE user_id = _user_id
   FOR UPDATE;

  plan_expiry := CASE
    WHEN selected_plan.duration_days IS NULL THEN NULL
    ELSE now() + make_interval(days => selected_plan.duration_days)
  END;

  INSERT INTO public.user_subscriptions (
    user_id, plan_id, tier, slots_total, slots_used, status, activated_at, expires_at
  ) VALUES (
    _user_id,
    selected_plan.id,
    selected_plan.tier,
    selected_plan.slots,
    COALESCE(current_sub.slots_used, 0),
    'active',
    now(),
    plan_expiry
  )
  ON CONFLICT (user_id) DO UPDATE
    SET plan_id = EXCLUDED.plan_id,
        tier = EXCLUDED.tier,
        slots_total = EXCLUDED.slots_total,
        status = 'active',
        activated_at = EXCLUDED.activated_at,
        expires_at = EXCLUDED.expires_at
  RETURNING * INTO result;

  RETURN result;
END;
$$;

REVOKE ALL ON FUNCTION public.activate_subscription_plan(uuid, uuid) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.activate_subscription_plan(uuid, uuid) TO authenticated;

-- A política de vídeo permanece VIP 2+, mas usa a mesma autoridade que os
-- demais recursos, incluindo status, expiração e privilégios administrativos.
CREATE OR REPLACE FUNCTION public.is_vip_user(_user_id uuid)
RETURNS boolean
LANGUAGE sql
STABLE SECURITY DEFINER
SET search_path = public
AS $$
  SELECT public.effective_tier(_user_id) >= 2;
$$;

-- Uma assinatura paga expirada retorna ao catálogo FREE ativo. O usuário
-- mantém publicações existentes, mas não pode publicar além da capacidade FREE.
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
  SELECT * INTO free_plan
    FROM public.subscription_plans
   WHERE code = 'free' AND is_active
   LIMIT 1;
  IF free_plan.id IS NULL THEN
    RAISE EXCEPTION 'Plano FREE ativo não encontrado';
  END IF;

  WITH expired AS (
    UPDATE public.user_subscriptions us
       SET status = 'active',
           tier = free_plan.tier,
           plan_id = free_plan.id,
           slots_total = free_plan.slots,
           expires_at = NULL,
           activated_at = now()
     WHERE us.status = 'active'
       AND us.tier > free_plan.tier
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
