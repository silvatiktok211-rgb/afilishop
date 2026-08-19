-- Security hardening: user_roles is the only authorization source.
-- Legacy profiles.role / profiles.is_admin remain for UI compatibility only.

-- Normalize legacy profile flags from the protected user_roles table so an
-- old self-edited profile cannot retain elevated authorization state.
UPDATE public.profiles p
SET
  role = CASE
    WHEN EXISTS (
      SELECT 1 FROM public.user_roles ur
      WHERE ur.user_id = p.id AND ur.role = 'admin'::public.app_role
    ) THEN 'admin'
    WHEN EXISTS (
      SELECT 1 FROM public.user_roles ur
      WHERE ur.user_id = p.id AND ur.role = 'editor'::public.app_role
    ) THEN 'editor'
    ELSE 'user'
  END,
  is_admin = EXISTS (
    SELECT 1 FROM public.user_roles ur
    WHERE ur.user_id = p.id AND ur.role = 'admin'::public.app_role
  );

-- A normal user may edit display information, but cannot mutate authorization,
-- suspension or live-permission fields through the generic profile UPDATE RLS.
CREATE OR REPLACE FUNCTION public.protect_profile_privileged_fields()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
  IF auth.uid() = OLD.id
     AND NOT public.has_role(auth.uid(), 'admin'::public.app_role) THEN
    NEW.role := OLD.role;
    NEW.is_admin := OLD.is_admin;
    NEW.status := OLD.status;
    NEW.live_permission := OLD.live_permission;
  END IF;
  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS protect_profile_privileged_fields ON public.profiles;
CREATE TRIGGER protect_profile_privileged_fields
BEFORE UPDATE ON public.profiles
FOR EACH ROW EXECUTE FUNCTION public.protect_profile_privileged_fields();

-- Legacy helper must consult the protected role table, never an editable
-- profile column.
CREATE OR REPLACE FUNCTION public.is_admin()
RETURNS boolean
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
  SELECT public.has_role(auth.uid(), 'admin'::public.app_role)
$$;

-- Replace legacy authorization policies that trusted profiles.role/is_admin.
DROP POLICY IF EXISTS "Admin manage site_settings" ON public.site_settings;
DROP POLICY IF EXISTS "Admins can manage settings" ON public.site_settings;
DROP POLICY IF EXISTS "Admins and editors manage site settings" ON public.site_settings;
CREATE POLICY "Staff manage site settings secure" ON public.site_settings
FOR ALL TO authenticated
USING (public.has_any_role(auth.uid(), ARRAY['admin','editor']::public.app_role[]))
WITH CHECK (public.has_any_role(auth.uid(), ARRAY['admin','editor']::public.app_role[]));

DROP POLICY IF EXISTS "Admin manage content_settings" ON public.content_settings;
DROP POLICY IF EXISTS "Admins can manage content" ON public.content_settings;
DROP POLICY IF EXISTS "Admins and editors manage content settings" ON public.content_settings;
DROP POLICY IF EXISTS "Admins can manage content settings" ON public.content_settings;
DROP POLICY IF EXISTS "Admins manage content settings" ON public.content_settings;
CREATE POLICY "Staff manage content settings secure" ON public.content_settings
FOR ALL TO authenticated
USING (public.has_any_role(auth.uid(), ARRAY['admin','editor']::public.app_role[]))
WITH CHECK (public.has_any_role(auth.uid(), ARRAY['admin','editor']::public.app_role[]));

-- Keep category writes authoritative through user_roles as well.
DROP POLICY IF EXISTS "Admins can manage categories" ON public.categories;
DROP POLICY IF EXISTS "Admins manage categories" ON public.categories;
DROP POLICY IF EXISTS "Staff insert categories" ON public.categories;
DROP POLICY IF EXISTS "Staff update categories" ON public.categories;
DROP POLICY IF EXISTS "Admins delete categories" ON public.categories;
CREATE POLICY "Staff insert categories secure" ON public.categories
FOR INSERT TO authenticated
WITH CHECK (public.has_any_role(auth.uid(), ARRAY['admin','editor']::public.app_role[]));
CREATE POLICY "Staff update categories secure" ON public.categories
FOR UPDATE TO authenticated
USING (public.has_any_role(auth.uid(), ARRAY['admin','editor']::public.app_role[]))
WITH CHECK (public.has_any_role(auth.uid(), ARRAY['admin','editor']::public.app_role[]));
CREATE POLICY "Admins delete categories secure" ON public.categories
FOR DELETE TO authenticated
USING (public.has_role(auth.uid(), 'admin'::public.app_role));
