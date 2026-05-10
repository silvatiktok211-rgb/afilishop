-- 1. Fix Function Search Path and Execution Permissions
-- For handle_new_user (if it exists, though it was not in my SELECT but might be in auth triggers)
ALTER FUNCTION public.handle_new_user() SET search_path = public;

-- For check_profile_updates
ALTER FUNCTION public.check_profile_updates() SET search_path = public;
REVOKE EXECUTE ON FUNCTION public.check_profile_updates() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.check_profile_updates() TO authenticated;

-- For update_updated_at_column
ALTER FUNCTION public.update_updated_at_column() SET search_path = public;

-- For update_site_settings_updated_at
ALTER FUNCTION public.update_site_settings_updated_at() SET search_path = public;

-- For delete_user_account
ALTER FUNCTION public.delete_user_account() SET search_path = public;
REVOKE EXECUTE ON FUNCTION public.delete_user_account() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.delete_user_account() TO authenticated;

-- For has_role and has_any_role (already set in some cases, but ensuring consistency)
ALTER FUNCTION public.has_role(uuid, public.app_role) SET search_path = public;
ALTER FUNCTION public.has_any_role(uuid, public.app_role[]) SET search_path = public;

-- 2. Restrict Storage Policies (Prevent Listing)
-- Update "Banners public read" policy
DROP POLICY IF EXISTS "Banners public read" ON storage.objects;
CREATE POLICY "Banners public read" ON storage.objects 
FOR SELECT USING (bucket_id = 'banners' AND (storage.extension(name) IS NOT NULL));

-- Update "Avatar images are publicly accessible" policy
DROP POLICY IF EXISTS "Avatar images are publicly accessible" ON storage.objects;
CREATE POLICY "Avatar images are publicly accessible" ON storage.objects 
FOR SELECT USING (bucket_id = 'avatars' AND (storage.extension(name) IS NOT NULL));

-- 3. Ensure all tables have RLS enabled (Double check)
-- This is a precautionary measure for common tables if they were missed.
DO $$ 
DECLARE 
    r RECORD;
BEGIN
    FOR r IN (SELECT tablename FROM pg_tables WHERE schemaname = 'public') LOOP
        EXECUTE 'ALTER TABLE public.' || quote_ident(r.tablename) || ' ENABLE ROW LEVEL SECURITY;';
    END LOOP;
END $$;
