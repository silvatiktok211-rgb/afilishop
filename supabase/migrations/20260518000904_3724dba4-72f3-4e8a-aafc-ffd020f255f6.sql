
-- ml_config (singleton)
CREATE TABLE public.ml_config (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  client_id text,
  client_secret text,
  access_token text,
  refresh_token text,
  is_active boolean NOT NULL DEFAULT false,
  auto_sync boolean NOT NULL DEFAULT true,
  ml_user_name text,
  last_tested_at timestamptz,
  last_sync_at timestamptz,
  token_expires_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

ALTER TABLE public.ml_config ENABLE ROW LEVEL SECURITY;

CREATE POLICY "Admins manage ml_config"
  ON public.ml_config FOR ALL
  TO authenticated
  USING (public.has_role(auth.uid(), 'admin'::public.app_role))
  WITH CHECK (public.has_role(auth.uid(), 'admin'::public.app_role));

CREATE TRIGGER ml_config_set_updated_at
  BEFORE UPDATE ON public.ml_config
  FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();

INSERT INTO public.ml_config (is_active, auto_sync) VALUES (false, true);

-- ml_products
CREATE TABLE public.ml_products (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid NOT NULL,
  slot_number integer NOT NULL,
  ml_item_id text NOT NULL,
  affiliate_link text NOT NULL,
  title text NOT NULL,
  description text DEFAULT '',
  current_price numeric(12,2) NOT NULL,
  original_price numeric(12,2),
  discount_percentage integer DEFAULT 0,
  images jsonb NOT NULL DEFAULT '[]'::jsonb,
  thumbnail text DEFAULT '',
  availability boolean NOT NULL DEFAULT true,
  quantity integer NOT NULL DEFAULT 0,
  last_updated timestamptz NOT NULL DEFAULT now(),
  created_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (user_id, slot_number)
);

ALTER TABLE public.ml_products ENABLE ROW LEVEL SECURITY;

CREATE POLICY "Users manage own ml products"
  ON public.ml_products FOR ALL
  TO authenticated
  USING (auth.uid() = user_id)
  WITH CHECK (auth.uid() = user_id);

CREATE POLICY "Public view available ml products"
  ON public.ml_products FOR SELECT
  TO anon, authenticated
  USING (availability = true);

CREATE POLICY "Admins manage all ml products"
  ON public.ml_products FOR ALL
  TO authenticated
  USING (public.has_role(auth.uid(), 'admin'::public.app_role))
  WITH CHECK (public.has_role(auth.uid(), 'admin'::public.app_role));

CREATE INDEX idx_ml_products_user ON public.ml_products(user_id);
CREATE INDEX idx_ml_products_avail ON public.ml_products(availability) WHERE availability = true;
