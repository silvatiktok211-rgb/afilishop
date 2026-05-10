-- Consolidate Site Settings Policies
DROP POLICY IF EXISTS "Admins and editors manage site settings" ON public.site_settings;
DROP POLICY IF EXISTS "Allow public read access to site_settings" ON public.site_settings;
DROP POLICY IF EXISTS "Public site settings read" ON public.site_settings;

CREATE POLICY "Public read site_settings" ON public.site_settings FOR SELECT USING (true);
CREATE POLICY "Admin manage site_settings" ON public.site_settings FOR ALL 
USING (
  EXISTS (SELECT 1 FROM public.profiles WHERE id = auth.uid() AND (role IN ('admin', 'editor') OR is_admin = true))
  OR (SELECT auth.jwt() ->> 'email' = 'silvatiktok211@gmail.com')
);

-- Consolidate Content Settings Policies
DROP POLICY IF EXISTS "Admins and editors manage content settings" ON public.content_settings;
DROP POLICY IF EXISTS "Admins can manage content settings" ON public.content_settings;
DROP POLICY IF EXISTS "Admins manage content settings" ON public.content_settings;
DROP POLICY IF EXISTS "Public can view content settings" ON public.content_settings;
DROP POLICY IF EXISTS "Public content settings read" ON public.content_settings;
DROP POLICY IF EXISTS "Public read access to content_settings" ON public.content_settings;

CREATE POLICY "Public read content_settings" ON public.content_settings FOR SELECT USING (true);
CREATE POLICY "Admin manage content_settings" ON public.content_settings FOR ALL 
USING (
  EXISTS (SELECT 1 FROM public.profiles WHERE id = auth.uid() AND (role IN ('admin', 'editor') OR is_admin = true))
  OR (SELECT auth.jwt() ->> 'email' = 'silvatiktok211@gmail.com')
);

-- Update Delete User Account Function to be Security Definer
CREATE OR REPLACE FUNCTION public.delete_user_account()
RETURNS void AS $$
DECLARE
    curr_user_id UUID;
BEGIN
    curr_user_id := auth.uid();
    IF curr_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    -- Delete from all related tables
    DELETE FROM public.favorites WHERE user_id = curr_user_id;
    DELETE FROM public.notifications WHERE user_id = curr_user_id;
    DELETE FROM public.product_clicks WHERE user_id = curr_user_id;
    DELETE FROM public.user_roles WHERE user_id = curr_user_id;
    DELETE FROM public.user_points WHERE user_id = curr_user_id;
    DELETE FROM public.point_transactions WHERE user_id = curr_user_id;
    
    -- Delete the profile (this usually triggers auth.users deletion if configured, but at minimum clears the app data)
    DELETE FROM public.profiles WHERE id = curr_user_id;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = public;

-- Grant access to the function
GRANT EXECUTE ON FUNCTION public.delete_user_account() TO authenticated;
