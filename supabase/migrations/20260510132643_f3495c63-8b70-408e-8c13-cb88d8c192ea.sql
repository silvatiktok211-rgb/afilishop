-- Revoke public execution for remaining sensitive functions
REVOKE EXECUTE ON FUNCTION public.has_role(uuid, public.app_role) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.has_role(uuid, public.app_role) TO authenticated;

REVOKE EXECUTE ON FUNCTION public.has_any_role(uuid, public.app_role[]) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.has_any_role(uuid, public.app_role[]) TO authenticated;

REVOKE EXECUTE ON FUNCTION public.handle_product_price_change() FROM PUBLIC;
-- This is a trigger function, usually doesn't need public execute

REVOKE EXECUTE ON FUNCTION public.handle_point_transaction() FROM PUBLIC;
-- This is a trigger function

REVOKE EXECUTE ON FUNCTION public.is_editor(uuid) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.is_editor(uuid) TO authenticated;

REVOKE EXECUTE ON FUNCTION public.is_admin(uuid) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.is_admin(uuid) TO authenticated;

-- Ensure handle_new_user exists and is secured (it's often used as an auth trigger)
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_proc WHERE proname = 'handle_new_user') THEN
        REVOKE EXECUTE ON FUNCTION public.handle_new_user() FROM PUBLIC;
    END IF;
END $$;
