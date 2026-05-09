-- Add ads configuration to site_settings
ALTER TABLE public.site_settings 
ADD COLUMN IF NOT EXISTS ads_enabled BOOLEAN DEFAULT true,
ADD COLUMN IF NOT EXISTS disabled_regions TEXT[] DEFAULT '{}';

-- Create a function to handle user account deletion
-- We use a function because we might want to clean up related data in a transaction
CREATE OR REPLACE FUNCTION public.delete_user_account()
RETURNS void AS $$
DECLARE
  target_user_id UUID;
BEGIN
  target_user_id := auth.uid();
  
  IF target_user_id IS NULL THEN
    RAISE EXCEPTION 'Not authenticated';
  END IF;

  -- Delete from profiles (should cascade to other tables if foreign keys are set to CASCADE)
  DELETE FROM public.profiles WHERE id = target_user_id;
  
  -- The actual auth.users deletion needs to be handled via a trigger or a more privileged function if we wanted it fully automated,
  -- but for Lovable Cloud / Supabase, deleting the profile and letting the user know is the standard flow if we don't have service_role access in a simple RPC.
  -- However, we can use a trigger on public.profiles or just trust the RLS and application logic.
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;
