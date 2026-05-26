
-- 1. Admin-only secrets table
CREATE TABLE IF NOT EXISTS public.app_secrets (
  key text PRIMARY KEY,
  value jsonb NOT NULL,
  updated_at timestamptz NOT NULL DEFAULT now()
);

ALTER TABLE public.app_secrets ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "Admins manage app_secrets" ON public.app_secrets;
CREATE POLICY "Admins manage app_secrets"
ON public.app_secrets
FOR ALL
TO authenticated
USING (has_role(auth.uid(), 'admin'::app_role))
WITH CHECK (has_role(auth.uid(), 'admin'::app_role));

-- 2. Migrate AI keys from public site_settings to admin-only app_secrets
INSERT INTO public.app_secrets (key, value)
SELECT 'ai_keys', value FROM public.site_settings WHERE key = 'ai_keys'
ON CONFLICT (key) DO UPDATE SET value = EXCLUDED.value, updated_at = now();

DELETE FROM public.site_settings WHERE key = 'ai_keys';

-- 3. Recreate pg_net in extensions schema
CREATE SCHEMA IF NOT EXISTS extensions;
DROP EXTENSION IF EXISTS pg_net;
CREATE EXTENSION IF NOT EXISTS pg_net WITH SCHEMA extensions;

-- 4. Remove overly permissive product_clicks insert policy
DROP POLICY IF EXISTS "Anyone can insert clicks" ON public.product_clicks;
