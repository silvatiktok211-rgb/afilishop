
-- 1. Plans catalog
CREATE TABLE public.subscription_plans (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  code text NOT NULL UNIQUE,
  name text NOT NULL,
  tier int NOT NULL,
  price_brl numeric NOT NULL DEFAULT 0,
  slots int NOT NULL DEFAULT 1,
  benefits jsonb NOT NULL DEFAULT '[]'::jsonb,
  duration_days int,
  is_active boolean NOT NULL DEFAULT true,
  sort_order int NOT NULL DEFAULT 0,
  created_at timestamptz NOT NULL DEFAULT now()
);

ALTER TABLE public.subscription_plans ENABLE ROW LEVEL SECURITY;
CREATE POLICY "Plans public read" ON public.subscription_plans FOR SELECT USING (true);
CREATE POLICY "Admins manage plans" ON public.subscription_plans FOR ALL USING (has_role(auth.uid(), 'admin'::app_role)) WITH CHECK (has_role(auth.uid(), 'admin'::app_role));

INSERT INTO public.subscription_plans (code, name, tier, price_brl, slots, duration_days, sort_order, benefits) VALUES
('free', 'Iniciante', 0, 0, 1, 15, 0, '["1 slot gratuito","Apenas links simples","Expira em 15 dias sem cliques"]'::jsonb),
('empreendedor', 'Empreendedor', 1, 49.90, 15, 90, 1, '["Selo Vendedor Verificado","Upload de thumbnail/imagem","Prioridade acima do FREE","Destaque leve"]'::jsonb),
('professional', 'Professional', 2, 97.00, 40, 90, 2, '["Prioridade alta no feed","Aparece acima dos planos inferiores","Boost automático nos novos produtos","Analytics de cliques","Destaque premium"]'::jsonb),
('dominante', 'Dominante', 3, 197.00, 100, 90, 3, '["Prioridade máxima","Destaque VIP","Máxima exposição","Badge exclusivo","1 push semanal patrocinado","Boost forte na home"]'::jsonb);

-- 2. User subscriptions
CREATE TABLE public.user_subscriptions (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid NOT NULL UNIQUE,
  plan_id uuid NOT NULL REFERENCES public.subscription_plans(id),
  tier int NOT NULL DEFAULT 0,
  slots_total int NOT NULL DEFAULT 1,
  slots_used int NOT NULL DEFAULT 0,
  status text NOT NULL DEFAULT 'active',
  activated_at timestamptz NOT NULL DEFAULT now(),
  expires_at timestamptz,
  activated_by uuid,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TRIGGER user_subscriptions_updated_at BEFORE UPDATE ON public.user_subscriptions FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();

ALTER TABLE public.user_subscriptions ENABLE ROW LEVEL SECURITY;
CREATE POLICY "Users view own subscription" ON public.user_subscriptions FOR SELECT USING (auth.uid() = user_id);
CREATE POLICY "Admins view all subscriptions" ON public.user_subscriptions FOR SELECT USING (has_role(auth.uid(), 'admin'::app_role));
CREATE POLICY "Admins manage subscriptions" ON public.user_subscriptions FOR ALL USING (has_role(auth.uid(), 'admin'::app_role)) WITH CHECK (has_role(auth.uid(), 'admin'::app_role));

-- 3. Purchase requests
CREATE TABLE public.plan_purchase_requests (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid NOT NULL,
  plan_id uuid NOT NULL REFERENCES public.subscription_plans(id),
  status text NOT NULL DEFAULT 'pending',
  notes text,
  created_at timestamptz NOT NULL DEFAULT now(),
  resolved_at timestamptz,
  resolved_by uuid
);

ALTER TABLE public.plan_purchase_requests ENABLE ROW LEVEL SECURITY;
CREATE POLICY "Users view own requests" ON public.plan_purchase_requests FOR SELECT USING (auth.uid() = user_id);
CREATE POLICY "Users create own requests" ON public.plan_purchase_requests FOR INSERT WITH CHECK (auth.uid() = user_id);
CREATE POLICY "Admins view all requests" ON public.plan_purchase_requests FOR SELECT USING (has_role(auth.uid(), 'admin'::app_role));
CREATE POLICY "Admins manage requests" ON public.plan_purchase_requests FOR ALL USING (has_role(auth.uid(), 'admin'::app_role)) WITH CHECK (has_role(auth.uid(), 'admin'::app_role));

-- 4. Products: priority + obrigar categoria
ALTER TABLE public.products ADD COLUMN IF NOT EXISTS priority_tier int NOT NULL DEFAULT 0;
CREATE INDEX IF NOT EXISTS products_priority_idx ON public.products (priority_tier DESC, created_at DESC);

-- 5. Auto-attribuir plano FREE em handle_new_user
CREATE OR REPLACE FUNCTION public.handle_new_user()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path TO 'public'
AS $function$
DECLARE
  free_plan public.subscription_plans;
BEGIN
  INSERT INTO public.profiles (id, display_name, avatar_url, role, status)
  VALUES (NEW.id, NEW.raw_user_meta_data->>'full_name', NEW.raw_user_meta_data->>'avatar_url', 'user', 'active')
  ON CONFLICT (id) DO NOTHING;

  SELECT * INTO free_plan FROM public.subscription_plans WHERE code = 'free' LIMIT 1;
  IF free_plan.id IS NOT NULL THEN
    INSERT INTO public.user_subscriptions (user_id, plan_id, tier, slots_total, slots_used, status, expires_at)
    VALUES (NEW.id, free_plan.id, 0, free_plan.slots, 0, 'active', now() + interval '15 days')
    ON CONFLICT (user_id) DO NOTHING;
  END IF;
  RETURN NEW;
END;
$function$;

-- Backfill: assina FREE para todos os profiles existentes sem subscription
INSERT INTO public.user_subscriptions (user_id, plan_id, tier, slots_total, slots_used, status, expires_at)
SELECT p.id, sp.id, 0, sp.slots, 0, 'active', now() + interval '15 days'
FROM public.profiles p
CROSS JOIN public.subscription_plans sp
WHERE sp.code = 'free'
  AND NOT EXISTS (SELECT 1 FROM public.user_subscriptions us WHERE us.user_id = p.id);

-- 6. Trigger ao publicar produto: validar slots, copiar tier, incrementar uso
CREATE OR REPLACE FUNCTION public.before_product_insert()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path TO 'public'
AS $$
DECLARE
  sub public.user_subscriptions;
BEGIN
  IF NEW.category_id IS NULL THEN
    RAISE EXCEPTION 'Categoria é obrigatória';
  END IF;

  -- Admins/editors bypass slot check
  IF has_any_role(NEW.created_by, ARRAY['admin'::app_role, 'editor'::app_role]) THEN
    RETURN NEW;
  END IF;

  SELECT * INTO sub FROM public.user_subscriptions WHERE user_id = NEW.created_by;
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

CREATE TRIGGER trg_before_product_insert
BEFORE INSERT ON public.products
FOR EACH ROW EXECUTE FUNCTION public.before_product_insert();

CREATE OR REPLACE FUNCTION public.after_product_insert()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path TO 'public'
AS $$
BEGIN
  IF NOT has_any_role(NEW.created_by, ARRAY['admin'::app_role, 'editor'::app_role]) THEN
    UPDATE public.user_subscriptions
    SET slots_used = slots_used + 1
    WHERE user_id = NEW.created_by;
  END IF;
  RETURN NEW;
END;
$$;

CREATE TRIGGER trg_after_product_insert
AFTER INSERT ON public.products
FOR EACH ROW EXECUTE FUNCTION public.after_product_insert();

CREATE OR REPLACE FUNCTION public.after_product_delete()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path TO 'public'
AS $$
BEGIN
  IF OLD.created_by IS NOT NULL AND NOT has_any_role(OLD.created_by, ARRAY['admin'::app_role, 'editor'::app_role]) THEN
    UPDATE public.user_subscriptions
    SET slots_used = GREATEST(slots_used - 1, 0)
    WHERE user_id = OLD.created_by;
  END IF;
  RETURN OLD;
END;
$$;

CREATE TRIGGER trg_after_product_delete
AFTER DELETE ON public.products
FOR EACH ROW EXECUTE FUNCTION public.after_product_delete();

-- 7. Categorias oficiais
INSERT INTO public.categories (slug, name, icon) VALUES
('eletronicos','Eletrônicos','📱'),
('smartphones','Smartphones','📱'),
('informatica','Informática','💻'),
('games','Games','🎮'),
('casa-cozinha','Casa e Cozinha','🍳'),
('moda-masculina','Moda Masculina','👔'),
('moda-feminina','Moda Feminina','👗'),
('beleza','Beleza','💄'),
('saude','Saúde','🩺'),
('material-escolar','Material Escolar','🎒'),
('papelaria','Papelaria','✏️'),
('ferramentas','Ferramentas','🔧'),
('automotivo','Automotivo','🚗'),
('bebes','Bebês','🍼'),
('pet-shop','Pet Shop','🐾'),
('esportes','Esportes','⚽'),
('livros','Livros','📚'),
('promocoes','Promoções','🔥'),
('ofertas-do-dia','Ofertas do Dia','⚡'),
('outros','Outros','📦')
ON CONFLICT (slug) DO NOTHING;

-- 8. WhatsApp config
INSERT INTO public.site_settings (key, value)
VALUES ('whatsapp_config', '{"number":"","enabled":true}'::jsonb)
ON CONFLICT (key) DO NOTHING;
