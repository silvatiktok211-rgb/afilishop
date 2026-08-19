REVOKE EXECUTE ON FUNCTION public.create_extra_search_request(integer, text) FROM anon, public;
REVOKE EXECUTE ON FUNCTION public.get_my_extra_search_credits() FROM anon, public;
REVOKE EXECUTE ON FUNCTION public.admin_approve_extra_search_request(uuid) FROM anon, public;
REVOKE EXECUTE ON FUNCTION public.admin_reject_extra_search_request(uuid, text) FROM anon, public;
GRANT EXECUTE ON FUNCTION public.create_extra_search_request(integer, text) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_my_extra_search_credits() TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.admin_approve_extra_search_request(uuid) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.admin_reject_extra_search_request(uuid, text) TO authenticated, service_role;