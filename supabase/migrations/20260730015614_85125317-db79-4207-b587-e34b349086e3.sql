-- PROFILES: column-level protection for PII
REVOKE SELECT ON public.profiles FROM anon, authenticated;

GRANT SELECT (
  id, display_name, avatar_url, created_at, updated_at, locale, status,
  verification_type, is_admin, is_banned, role, ultimo_acesso, streak_atual,
  streak_maximo, beneficio_streak, live_permission, last_seen_at, bio,
  premium_tutorial_done, hide_last_seen, welcome_type, welcome_video_url,
  city, state, social_links, is_seller
) ON public.profiles TO authenticated;

GRANT SELECT (
  id, display_name, avatar_url, created_at, verification_type, is_banned,
  bio, city, state, social_links, is_seller, welcome_type, status
) ON public.profiles TO anon;

GRANT ALL ON public.profiles TO service_role;

-- STORES: hide contact info from anonymous visitors
REVOKE SELECT ON public.stores FROM anon;

GRANT SELECT (
  id, owner_id, name, slug, description, logo_url, banner_url, is_active,
  created_at, updated_at
) ON public.stores TO anon;

GRANT ALL ON public.stores TO service_role;