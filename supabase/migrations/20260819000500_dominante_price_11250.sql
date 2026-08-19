-- Dominante: atualiza somente o preço mensal para R$ 112,50.
-- Mantém 100 slots, 30 dias e 45 buscas/dia na IA VIP.

UPDATE public.subscription_plans
SET price_brl = 112.50,
    duration_days = 30
WHERE code = 'dominante';
