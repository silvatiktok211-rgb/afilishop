-- Create a function to clear all user data for account deletion
CREATE OR REPLACE FUNCTION public.delete_user_account()
RETURNS void AS $$
DECLARE
    curr_user_id UUID;
BEGIN
    curr_user_id := auth.uid();
    IF curr_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    -- Delete from application tables
    DELETE FROM public.favorites WHERE user_id = curr_user_id;
    DELETE FROM public.notifications WHERE user_id = curr_user_id;
    DELETE FROM public.points_history WHERE user_id = curr_user_id;
    DELETE FROM public.user_roles WHERE user_id = curr_user_id;
    DELETE FROM public.profiles WHERE id = curr_user_id;

    -- Delete the user from auth.users (requires service role, so we rely on RLS/Triggers if needed, 
    -- but here we assume the edge function/server code will call auth.admin.deleteUser)
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

-- Ensure RLS allows admins to see all notifications
CREATE POLICY "Admins can view all notifications" 
ON public.notifications 
FOR SELECT 
USING (
  EXISTS (
    SELECT 1 FROM public.user_roles 
    WHERE user_id = auth.uid() AND role = 'admin'
  )
);

-- Ensure profiles has is_banned column (it might already exist based on hooks/useAuth.tsx)
DO $$ 
BEGIN 
  IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='profiles' AND column_name='is_banned') THEN
    ALTER TABLE public.profiles ADD COLUMN is_banned BOOLEAN DEFAULT false;
  END IF;
END $$;
