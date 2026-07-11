CREATE OR REPLACE FUNCTION public.update_user_app_preferences_updated_at()
RETURNS trigger
LANGUAGE plpgsql
SET search_path = public
AS $$
BEGIN
  NEW.updated_at = now();
  RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION public.update_user_app_preferences_updated_at() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.update_user_app_preferences_updated_at() TO service_role;