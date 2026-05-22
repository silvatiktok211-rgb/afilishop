-- Migration: Add AI API keys to site_settings
-- Keys are stored as JSONB with admin-only read/write via RLS
-- The 'ai_keys' row holds Gemini and Groq API keys

-- Insert default empty ai_keys row (will be updated by admin)
INSERT INTO public.site_settings (key, value)
VALUES ('ai_keys', '{"gemini_api_key": "", "groq_api_key": ""}'::jsonb)
ON CONFLICT (key) DO NOTHING;

-- Restrict read of ai_keys to admins only (override the public read policy for this key)
-- We achieve this by adding a separate restrictive policy for the ai_keys row.
-- The existing "Allow public read access to site_settings" policy allows SELECT for all.
-- We need to ensure ai_keys is NOT readable by non-admins.
-- Strategy: Drop the broad public read policy, replace with one that excludes ai_keys for non-admins.

DROP POLICY IF EXISTS "Allow public read access to site_settings" ON public.site_settings;

CREATE POLICY "Allow public read non_sensitive site_settings"
ON public.site_settings
FOR SELECT
USING (
  key != 'ai_keys'
  OR EXISTS (
    SELECT 1 FROM public.user_roles
    WHERE user_id = auth.uid() AND role = 'admin'
  )
);
