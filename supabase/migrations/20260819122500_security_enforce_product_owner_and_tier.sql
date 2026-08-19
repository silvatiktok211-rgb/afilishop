-- Defense in depth for product publishing.
-- A normal authenticated client can never choose another creator identity.
-- Staff/service-role flows remain able to publish on behalf of users.

CREATE OR REPLACE FUNCTION public.before_product_insert()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  sub public.user_subscriptions;
  requester uuid := auth.uid();
BEGIN
  IF NEW.category_id IS NULL THEN
    RAISE EXCEPTION 'Categoria é obrigatória';
  END IF;

  -- For a direct authenticated request, the actor is authoritative. Never
  -- trust created_by supplied by an ordinary client.
  IF requester IS NOT NULL
     AND NOT public.has_any_role(requester, ARRAY['admin'::public.app_role, 'editor'::public.app_role]) THEN
    NEW.created_by := requester;
  END IF;

  IF NEW.created_by IS NULL THEN
    RAISE EXCEPTION 'Criador do produto é obrigatório';
  END IF;

  -- Staff can publish without slot limits, but regular users always receive
  -- priority from the server-side subscription record.
  IF public.has_any_role(NEW.created_by, ARRAY['admin'::public.app_role, 'editor'::public.app_role]) THEN
    RETURN NEW;
  END IF;

  SELECT * INTO sub
  FROM public.user_subscriptions
  WHERE user_id = NEW.created_by
    AND status = 'active'
    AND (expires_at IS NULL OR expires_at > now());

  IF sub.id IS NULL THEN
    RAISE EXCEPTION 'Usuário sem plano ativo';
  END IF;
  IF sub.slots_used >= sub.slots_total THEN
    RAISE EXCEPTION 'Sem slots disponíveis. Faça upgrade do seu plano.';
  END IF;

  NEW.priority_tier := sub.tier;
  RETURN NEW;
END;
$$;

-- Prevent a normal authenticated client from transferring ownership or
-- forging priority after creation.
CREATE OR REPLACE FUNCTION public.protect_product_privileged_fields()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  requester uuid := auth.uid();
BEGIN
  IF requester IS NOT NULL
     AND NOT public.has_any_role(requester, ARRAY['admin'::public.app_role, 'editor'::public.app_role]) THEN
    NEW.created_by := OLD.created_by;
    NEW.priority_tier := OLD.priority_tier;
  END IF;
  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS protect_product_privileged_fields ON public.products;
CREATE TRIGGER protect_product_privileged_fields
BEFORE UPDATE ON public.products
FOR EACH ROW EXECUTE FUNCTION public.protect_product_privileged_fields();
