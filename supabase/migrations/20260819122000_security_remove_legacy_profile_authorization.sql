-- Remove legacy authorization paths that trusted profiles.role/is_admin.
-- The secure policies created in the previous migration rely only on user_roles.

DROP POLICY IF EXISTS "site_settings_admin_manage" ON public.site_settings;
DROP POLICY IF EXISTS "Admin manage site_settings" ON public.site_settings;
DROP POLICY IF EXISTS "Admins can manage settings" ON public.site_settings;

DROP POLICY IF EXISTS "Admin manage content_settings" ON public.content_settings;
DROP POLICY IF EXISTS "Admins can manage content" ON public.content_settings;
DROP POLICY IF EXISTS "Admins can manage content settings" ON public.content_settings;
DROP POLICY IF EXISTS "Admins manage content settings" ON public.content_settings;
DROP POLICY IF EXISTS "Admins and editors manage content settings" ON public.content_settings;

-- Recreate explicit staff policies in case a previous deployment had a
-- different legacy policy set.
DROP POLICY IF EXISTS "Staff manage site settings secure" ON public.site_settings;
CREATE POLICY "Staff manage site settings secure" ON public.site_settings
FOR ALL TO authenticated
USING (public.has_any_role(auth.uid(), ARRAY['admin','editor']::public.app_role[]))
WITH CHECK (public.has_any_role(auth.uid(), ARRAY['admin','editor']::public.app_role[]));

DROP POLICY IF EXISTS "Staff manage content settings secure" ON public.content_settings;
CREATE POLICY "Staff manage content settings secure" ON public.content_settings
FOR ALL TO authenticated
USING (public.has_any_role(auth.uid(), ARRAY['admin','editor']::public.app_role[]))
WITH CHECK (public.has_any_role(auth.uid(), ARRAY['admin','editor']::public.app_role[]));
