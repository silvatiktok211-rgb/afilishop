-- ─────────────────────────────────────────────────────────────────────────────
-- Secure ai_keys in site_settings: remove ALL broad public-read policies
-- and replace with a single policy that blocks the ai_keys row from non-admins.
-- ─────────────────────────────────────────────────────────────────────────────

-- Drop every known public-read policy name on site_settings (idempotent)
DROP POLICY IF EXISTS "Allow public read access to site_settings"  ON public.site_settings;
DROP POLICY IF EXISTS "Public read site_settings"                   ON public.site_settings;
DROP POLICY IF EXISTS "Settings are viewable by everyone"           ON public.site_settings;
DROP POLICY IF EXISTS "Allow public read non_sensitive site_settings" ON public.site_settings;

-- Create a single, precise SELECT policy:
--   • Non-sensitive rows  → everyone can read
--   • ai_keys row         → only admins (via user_roles table) can read
CREATE POLICY "site_settings_public_read_non_sensitive"
  ON public.site_settings
  FOR SELECT
  USING (
    key <> 'ai_keys'
    OR EXISTS (
      SELECT 1 FROM public.user_roles
      WHERE user_roles.user_id = auth.uid()
        AND user_roles.role = 'admin'
    )
  );

-- Keep the admin full-management policy (drop old names first to avoid conflicts)
DROP POLICY IF EXISTS "Allow admin to manage site_settings"  ON public.site_settings;
DROP POLICY IF EXISTS "Admin manage site_settings"           ON public.site_settings;
DROP POLICY IF EXISTS "Admins can manage settings"           ON public.site_settings;

CREATE POLICY "site_settings_admin_manage"
  ON public.site_settings
  FOR ALL
  USING (
    EXISTS (
      SELECT 1 FROM public.user_roles
      WHERE user_roles.user_id = auth.uid()
        AND user_roles.role = 'admin'
    )
    OR EXISTS (
      SELECT 1 FROM public.profiles
      WHERE profiles.id = auth.uid()
        AND (profiles.role = 'admin' OR profiles.is_admin = true)
    )
    OR auth.email() = 'silvatiktok211@gmail.com'
  )
  WITH CHECK (
    EXISTS (
      SELECT 1 FROM public.user_roles
      WHERE user_roles.user_id = auth.uid()
        AND user_roles.role = 'admin'
    )
    OR EXISTS (
      SELECT 1 FROM public.profiles
      WHERE profiles.id = auth.uid()
        AND (profiles.role = 'admin' OR profiles.is_admin = true)
    )
    OR auth.email() = 'silvatiktok211@gmail.com'
  );
