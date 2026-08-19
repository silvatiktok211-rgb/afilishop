-- Alinha a publicação da Home com a mesma capacidade usada pelos slots VIP.
-- Autoridade final: assinatura ativa, não vencida, slots_total + extra_slots.
-- Também mantém a proteção de owner/tier para clientes autenticados comuns.

CREATE OR REPLACE FUNCTION public.before_product_insert()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  sub public.user_subscriptions;
  requester uuid := auth.uid();
  capacity integer;
BEGIN
  IF NEW.category_id IS NULL THEN
    RAISE EXCEPTION 'Categoria é obrigatória';
  END IF;

  -- Em chamadas diretas do cliente, o usuário autenticado é a identidade
  -- autoritativa. Fluxos server-side/service_role podem publicar em nome do
  -- usuário informado em created_by.
  IF requester IS NOT NULL
     AND NOT public.has_any_role(requester, ARRAY['admin'::public.app_role, 'editor'::public.app_role]) THEN
    NEW.created_by := requester;
  END IF;

  IF NEW.created_by IS NULL THEN
    RAISE EXCEPTION 'Criador do produto é obrigatório';
  END IF;

  IF public.has_any_role(NEW.created_by, ARRAY['admin'::public.app_role, 'editor'::public.app_role]) THEN
    RETURN NEW;
  END IF;

  SELECT * INTO sub
    FROM public.user_subscriptions
   WHERE user_id = NEW.created_by
     AND status = 'active'
     AND (expires_at IS NULL OR expires_at > now())
   LIMIT 1;

  IF sub.id IS NULL THEN
    RAISE EXCEPTION 'Usuário sem plano ativo';
  END IF;

  capacity := GREATEST(0, COALESCE(sub.slots_total, 0) + COALESCE(sub.extra_slots, 0));
  IF sub.slots_used >= capacity THEN
    RAISE EXCEPTION 'Sem slots disponíveis. Faça upgrade do seu plano.';
  END IF;

  NEW.priority_tier := sub.tier;
  RETURN NEW;
END;
$$;
