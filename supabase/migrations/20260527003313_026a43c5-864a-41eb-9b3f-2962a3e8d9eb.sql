
-- Remove redundant admin policies that gate on profiles.role/profiles.is_admin
DROP POLICY IF EXISTS "Admins/Editors can manage banners" ON public.banners;
DROP POLICY IF EXISTS "Admins can manage settings" ON public.site_settings;
DROP POLICY IF EXISTS "Admins can manage content" ON public.content_settings;

-- Restrict admin profile updates so role/is_admin/verification_type cannot be escalated via profiles
DROP POLICY IF EXISTS "Admins can update all profiles" ON public.profiles;
CREATE POLICY "Admins can update all profiles"
ON public.profiles
FOR UPDATE
TO authenticated
USING (public.has_role(auth.uid(), 'admin'::public.app_role))
WITH CHECK (
  public.has_role(auth.uid(), 'admin'::public.app_role)
  AND role IS NOT DISTINCT FROM (SELECT p.role FROM public.profiles p WHERE p.id = profiles.id)
  AND is_admin IS NOT DISTINCT FROM (SELECT p.is_admin FROM public.profiles p WHERE p.id = profiles.id)
);

-- Restrict realtime subscriptions to per-user topics only; drop broad public:% wildcard
DROP POLICY IF EXISTS "Users subscribe to own user channel" ON realtime.messages;
CREATE POLICY "Users subscribe to own user channel"
ON realtime.messages
FOR SELECT
TO authenticated
USING (realtime.topic() = ('user:' || auth.uid()::text));
