-- Fix function search path and security
ALTER FUNCTION public.is_admin(user_id uuid) SET search_path = public;
ALTER FUNCTION public.is_editor(user_id uuid) SET search_path = public;

-- Revoke public execution of security functions to satisfy linter
REVOKE EXECUTE ON FUNCTION public.is_admin(uuid) FROM public;
REVOKE EXECUTE ON FUNCTION public.is_editor(uuid) FROM public;

-- Grant execution to authenticated users
GRANT EXECUTE ON FUNCTION public.is_admin(uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION public.is_editor(uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION public.is_admin(uuid) TO service_role;
GRANT EXECUTE ON FUNCTION public.is_editor(uuid) TO service_role;
