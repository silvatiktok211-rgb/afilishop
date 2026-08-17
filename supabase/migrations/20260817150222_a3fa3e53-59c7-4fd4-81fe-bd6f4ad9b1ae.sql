-- 1) profiles: column-level restriction of private fields
REVOKE SELECT ON public.profiles FROM anon, authenticated;
GRANT SELECT (
  id, display_name, avatar_url, bio, created_at, updated_at, locale, status,
  verification_type, is_admin, is_banned, role, ultimo_acesso, streak_atual,
  streak_maximo, beneficio_streak, live_permission, last_seen_at,
  premium_tutorial_done, hide_last_seen, welcome_type, welcome_video_url,
  city, state, is_seller
) ON public.profiles TO authenticated;
GRANT ALL ON public.profiles TO service_role;

-- 2) stores: hide contact info from public reads
REVOKE SELECT ON public.stores FROM anon, authenticated;
GRANT SELECT (
  id, owner_id, name, slug, logo_url, banner_url, description, policy,
  rating_avg, rating_count, is_verified, is_active, created_at, updated_at
) ON public.stores TO anon, authenticated;
GRANT ALL ON public.stores TO service_role;

CREATE OR REPLACE FUNCTION public.get_store_contact(_store_id uuid)
RETURNS TABLE(contact_email text, contact_phone text)
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
  SELECT s.contact_email, s.contact_phone
  FROM public.stores s
  WHERE s.id = _store_id
    AND (s.owner_id = auth.uid() OR public.has_role(auth.uid(), 'admin'::app_role));
$$;

GRANT EXECUTE ON FUNCTION public.get_store_contact(uuid) TO authenticated;