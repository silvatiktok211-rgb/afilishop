
-- 1) Perfil: novos campos
ALTER TABLE public.profiles
  ADD COLUMN IF NOT EXISTS city text,
  ADD COLUMN IF NOT EXISTS state text,
  ADD COLUMN IF NOT EXISTS social_links jsonb NOT NULL DEFAULT '{}'::jsonb,
  ADD COLUMN IF NOT EXISTS is_seller boolean NOT NULL DEFAULT false;

-- 2) Enums
DO $$ BEGIN
  CREATE TYPE public.seller_application_status AS ENUM (
    'submitted','under_review','needs_correction','approved','rejected'
  );
EXCEPTION WHEN duplicate_object THEN NULL; END $$;

DO $$ BEGIN
  CREATE TYPE public.seller_document_type AS ENUM ('cpf','cnpj');
EXCEPTION WHEN duplicate_object THEN NULL; END $$;

-- 3) seller_applications
CREATE TABLE IF NOT EXISTS public.seller_applications (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  full_name text NOT NULL,
  document_type public.seller_document_type NOT NULL,
  document_number text NOT NULL,
  document_url text,
  selfie_url text,
  address_proof_url text,
  bank_data jsonb NOT NULL DEFAULT '{}'::jsonb,
  payout_data jsonb NOT NULL DEFAULT '{}'::jsonb,
  status public.seller_application_status NOT NULL DEFAULT 'submitted',
  rejection_reason text,
  admin_notes text,
  reviewed_by uuid REFERENCES auth.users(id) ON DELETE SET NULL,
  submitted_at timestamptz NOT NULL DEFAULT now(),
  reviewed_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS seller_applications_user_idx ON public.seller_applications(user_id);
CREATE INDEX IF NOT EXISTS seller_applications_status_idx ON public.seller_applications(status);

GRANT SELECT, INSERT, UPDATE ON public.seller_applications TO authenticated;
GRANT ALL ON public.seller_applications TO service_role;

ALTER TABLE public.seller_applications ENABLE ROW LEVEL SECURITY;

CREATE POLICY "own applications - select"
  ON public.seller_applications FOR SELECT TO authenticated
  USING (user_id = auth.uid() OR public.has_role(auth.uid(), 'admin'::public.app_role));

CREATE POLICY "own applications - insert"
  ON public.seller_applications FOR INSERT TO authenticated
  WITH CHECK (user_id = auth.uid());

CREATE POLICY "own applications - update while pending"
  ON public.seller_applications FOR UPDATE TO authenticated
  USING (
    (user_id = auth.uid() AND status IN ('submitted','needs_correction'))
    OR public.has_role(auth.uid(), 'admin'::public.app_role)
  )
  WITH CHECK (
    (user_id = auth.uid() AND status IN ('submitted','needs_correction'))
    OR public.has_role(auth.uid(), 'admin'::public.app_role)
  );

CREATE TRIGGER seller_applications_updated_at
  BEFORE UPDATE ON public.seller_applications
  FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();

-- 4) stores
CREATE TABLE IF NOT EXISTS public.stores (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  owner_id uuid NOT NULL UNIQUE REFERENCES auth.users(id) ON DELETE CASCADE,
  name text NOT NULL,
  slug text NOT NULL UNIQUE,
  logo_url text,
  banner_url text,
  description text,
  policy text,
  contact_email text,
  contact_phone text,
  rating_avg numeric(3,2) NOT NULL DEFAULT 0,
  rating_count integer NOT NULL DEFAULT 0,
  is_verified boolean NOT NULL DEFAULT false,
  is_active boolean NOT NULL DEFAULT true,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS stores_owner_idx ON public.stores(owner_id);
CREATE INDEX IF NOT EXISTS stores_slug_idx ON public.stores(slug);

GRANT SELECT ON public.stores TO anon;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.stores TO authenticated;
GRANT ALL ON public.stores TO service_role;

ALTER TABLE public.stores ENABLE ROW LEVEL SECURITY;

CREATE POLICY "public can view active stores"
  ON public.stores FOR SELECT TO anon, authenticated
  USING (is_active = true OR owner_id = auth.uid() OR public.has_role(auth.uid(), 'admin'::public.app_role));

CREATE POLICY "owner manages store"
  ON public.stores FOR ALL TO authenticated
  USING (owner_id = auth.uid() OR public.has_role(auth.uid(), 'admin'::public.app_role))
  WITH CHECK (owner_id = auth.uid() OR public.has_role(auth.uid(), 'admin'::public.app_role));

CREATE TRIGGER stores_updated_at
  BEFORE UPDATE ON public.stores
  FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();

-- 5) Função utilitária para admin aprovar solicitação e criar loja
CREATE OR REPLACE FUNCTION public.admin_approve_seller_application(_application_id uuid, _store_name text, _store_slug text)
RETURNS uuid
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  app public.seller_applications;
  new_store_id uuid;
BEGIN
  IF NOT public.has_role(auth.uid(), 'admin'::public.app_role) THEN
    RAISE EXCEPTION 'Only admins can approve seller applications';
  END IF;

  SELECT * INTO app FROM public.seller_applications WHERE id = _application_id;
  IF app.id IS NULL THEN RAISE EXCEPTION 'Application not found'; END IF;

  UPDATE public.seller_applications
     SET status = 'approved',
         reviewed_by = auth.uid(),
         reviewed_at = now(),
         rejection_reason = NULL
   WHERE id = _application_id;

  UPDATE public.profiles SET is_seller = true WHERE id = app.user_id;

  INSERT INTO public.stores (owner_id, name, slug)
  VALUES (app.user_id, _store_name, _store_slug)
  ON CONFLICT (owner_id) DO UPDATE SET name = EXCLUDED.name, is_active = true
  RETURNING id INTO new_store_id;

  RETURN new_store_id;
END $$;
