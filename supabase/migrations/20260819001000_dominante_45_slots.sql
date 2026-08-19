-- Dominante: alinha capacidade de publicação ao limite da IA VIP.
-- Resultado final: R$ 112,50/mês, 45 slots, 45 buscas/dia.

UPDATE public.subscription_plans
SET slots = 45,
    price_brl = 112.50,
    duration_days = 30
WHERE code = 'dominante';

-- Atualiza assinaturas Dominante já ativas sem apagar produtos existentes.
UPDATE public.user_subscriptions us
SET slots_total = 45
FROM public.subscription_plans sp
WHERE us.plan_id = sp.id
  AND sp.code = 'dominante'
  AND us.status = 'active';
