
-- ============ ROLE POLICIES (admin + editor manage products/categories) ============

-- Helper: any-role check (security definer, search_path locked)
CREATE OR REPLACE FUNCTION public.has_any_role(_user_id uuid, _roles app_role[])
RETURNS boolean
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
  SELECT EXISTS (
    SELECT 1 FROM public.user_roles
    WHERE user_id = _user_id AND role = ANY(_roles)
  )
$$;

-- products: replace blanket admin policy with split rules
DROP POLICY IF EXISTS "Admins manage products" ON public.products;
CREATE POLICY "Staff insert products" ON public.products
  FOR INSERT TO authenticated
  WITH CHECK (public.has_any_role(auth.uid(), ARRAY['admin','editor']::app_role[]));
CREATE POLICY "Staff update products" ON public.products
  FOR UPDATE TO authenticated
  USING (public.has_any_role(auth.uid(), ARRAY['admin','editor']::app_role[]))
  WITH CHECK (public.has_any_role(auth.uid(), ARRAY['admin','editor']::app_role[]));
CREATE POLICY "Admins delete products" ON public.products
  FOR DELETE TO authenticated
  USING (public.has_role(auth.uid(), 'admin'));

-- categories: same split
DROP POLICY IF EXISTS "Admins manage categories" ON public.categories;
CREATE POLICY "Staff insert categories" ON public.categories
  FOR INSERT TO authenticated
  WITH CHECK (public.has_any_role(auth.uid(), ARRAY['admin','editor']::app_role[]));
CREATE POLICY "Staff update categories" ON public.categories
  FOR UPDATE TO authenticated
  USING (public.has_any_role(auth.uid(), ARRAY['admin','editor']::app_role[]))
  WITH CHECK (public.has_any_role(auth.uid(), ARRAY['admin','editor']::app_role[]));
CREATE POLICY "Admins delete categories" ON public.categories
  FOR DELETE TO authenticated
  USING (public.has_role(auth.uid(), 'admin'));

-- ============ NOTIFICATIONS ============
CREATE TYPE public.notification_type AS ENUM (
  'admin','promo','new_product','price_drop','price_up','product_back'
);

CREATE TABLE public.notifications (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid NULL, -- NULL = broadcast
  title text NOT NULL,
  body text,
  type public.notification_type NOT NULL DEFAULT 'admin',
  product_id uuid NULL,
  read_at timestamptz NULL,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_notifications_user ON public.notifications(user_id, created_at DESC);
CREATE INDEX idx_notifications_broadcast ON public.notifications(created_at DESC) WHERE user_id IS NULL;

ALTER TABLE public.notifications ENABLE ROW LEVEL SECURITY;

CREATE POLICY "Users view own or broadcast notifications" ON public.notifications
  FOR SELECT TO authenticated
  USING (user_id = auth.uid() OR user_id IS NULL OR public.has_role(auth.uid(),'admin'));

CREATE POLICY "Users update own notifications" ON public.notifications
  FOR UPDATE TO authenticated
  USING (user_id = auth.uid())
  WITH CHECK (user_id = auth.uid());

CREATE POLICY "Admins manage notifications" ON public.notifications
  FOR ALL TO authenticated
  USING (public.has_role(auth.uid(),'admin'))
  WITH CHECK (public.has_role(auth.uid(),'admin'));

-- ============ PRODUCT VIEWS ============
CREATE TABLE public.product_views (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid NOT NULL,
  product_id uuid NOT NULL,
  viewed_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_product_views_user ON public.product_views(user_id, viewed_at DESC);
CREATE INDEX idx_product_views_product ON public.product_views(product_id, viewed_at DESC);

ALTER TABLE public.product_views ENABLE ROW LEVEL SECURITY;
CREATE POLICY "Users view own product views" ON public.product_views
  FOR SELECT TO authenticated USING (auth.uid() = user_id);
CREATE POLICY "Users insert own product views" ON public.product_views
  FOR INSERT TO authenticated WITH CHECK (auth.uid() = user_id);

-- ============ PRICE HISTORY ============
CREATE TABLE public.price_history (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  product_id uuid NOT NULL,
  price numeric NOT NULL,
  recorded_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_price_history_product ON public.price_history(product_id, recorded_at DESC);

ALTER TABLE public.price_history ENABLE ROW LEVEL SECURITY;
CREATE POLICY "Price history public read" ON public.price_history
  FOR SELECT USING (true);

-- ============ NOTIFICATION PREFERENCES ============
CREATE TABLE public.notification_preferences (
  user_id uuid PRIMARY KEY,
  allow_promo boolean NOT NULL DEFAULT true,
  allow_price_alerts boolean NOT NULL DEFAULT true,
  updated_at timestamptz NOT NULL DEFAULT now()
);
ALTER TABLE public.notification_preferences ENABLE ROW LEVEL SECURITY;
CREATE POLICY "Users manage own preferences" ON public.notification_preferences
  FOR ALL TO authenticated
  USING (auth.uid() = user_id)
  WITH CHECK (auth.uid() = user_id);

-- ============ TRIGGER: price change -> history + notifications ============
CREATE OR REPLACE FUNCTION public.handle_product_price_change()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  notif_type public.notification_type;
  notif_title text;
  notif_body text;
BEGIN
  IF NEW.price IS DISTINCT FROM OLD.price AND NEW.price IS NOT NULL AND OLD.price IS NOT NULL THEN
    -- Record history
    INSERT INTO public.price_history(product_id, price) VALUES (NEW.id, NEW.price);

    IF NEW.price < OLD.price THEN
      notif_type := 'price_drop';
      notif_title := '📉 Preço baixou!';
      notif_body := 'O produto "' || NEW.title || '" baixou de preço. Aproveite!';
    ELSE
      notif_type := 'price_up';
      notif_title := '📈 Preço subiu';
      notif_body := 'O produto "' || NEW.title || '" subiu de preço.';
    END IF;

    -- Notify interested users (favorited OR viewed in last 30d), throttle 24h
    INSERT INTO public.notifications (user_id, title, body, type, product_id)
    SELECT DISTINCT u.user_id, notif_title, notif_body, notif_type, NEW.id
    FROM (
      SELECT user_id FROM public.favorites WHERE product_id = NEW.id
      UNION
      SELECT user_id FROM public.product_views
      WHERE product_id = NEW.id AND viewed_at > now() - interval '30 days'
    ) u
    LEFT JOIN public.notification_preferences p ON p.user_id = u.user_id
    WHERE COALESCE(p.allow_price_alerts, true) = true
      AND NOT EXISTS (
        SELECT 1 FROM public.notifications n
        WHERE n.user_id = u.user_id
          AND n.product_id = NEW.id
          AND n.type IN ('price_drop','price_up')
          AND n.created_at > now() - interval '24 hours'
      );
  END IF;
  RETURN NEW;
END;
$$;

CREATE TRIGGER products_price_change
AFTER UPDATE OF price ON public.products
FOR EACH ROW EXECUTE FUNCTION public.handle_product_price_change();

-- Realtime
ALTER PUBLICATION supabase_realtime ADD TABLE public.notifications;
