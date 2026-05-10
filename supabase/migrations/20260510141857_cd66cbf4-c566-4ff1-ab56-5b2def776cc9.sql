
-- 1. Restrict profile reads to own row (admins still covered by "Admins can update any profile" ALL policy)
DROP POLICY IF EXISTS "Authenticated users can view profiles" ON public.profiles;

CREATE POLICY "Users view own profile or admins view all"
  ON public.profiles FOR SELECT
  TO authenticated
  USING (auth.uid() = id OR public.has_role(auth.uid(), 'admin'::public.app_role));

-- 2. Public-safe profile view for displaying authors (comments, etc.)
CREATE OR REPLACE VIEW public.profiles_public
WITH (security_invoker = true)
AS
SELECT id, display_name, avatar_url, verification_type
FROM public.profiles;

GRANT SELECT ON public.profiles_public TO anon, authenticated;

-- The view uses security_invoker so it respects the caller's RLS. Add a permissive
-- SELECT policy that only exposes the safe-column subset via this view path is not
-- straightforward, so instead grant column-level SELECT on safe columns to enable view access.
-- Simpler: a dedicated policy that authorizes SELECT on profiles when accessed via the view.
-- Postgres views with security_invoker check RLS as the calling role; we add a policy
-- that allows reading these specific columns through any path. To keep PII protected, we
-- accept that the policy applies to the table — but readers querying SELECT * would still
-- get blocked because the existing policy already restricts to own/admin. To support the
-- view, we add an additional SELECT policy gated by a session GUC isn't possible; so we
-- expose the public projection by switching the view to security_definer and granting only
-- the safe columns.

DROP VIEW IF EXISTS public.profiles_public;

CREATE VIEW public.profiles_public
WITH (security_invoker = false)
AS
SELECT id, display_name, avatar_url, verification_type
FROM public.profiles;

REVOKE ALL ON public.profiles_public FROM PUBLIC;
GRANT SELECT ON public.profiles_public TO anon, authenticated;

-- 3. Hardcode role in handle_new_user (no longer trust raw_user_meta_data->>'role')
CREATE OR REPLACE FUNCTION public.handle_new_user()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $function$
BEGIN
  INSERT INTO public.profiles (id, display_name, avatar_url, role, status)
  VALUES (
    NEW.id,
    NEW.raw_user_meta_data->>'full_name',
    NEW.raw_user_meta_data->>'avatar_url',
    'user',
    'active'
  )
  ON CONFLICT (id) DO NOTHING;
  RETURN NEW;
END;
$function$;
