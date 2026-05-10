-- Update Delete User Account Function to also remove from auth.users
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
    DELETE FROM public.profiles WHERE id = curr_user_id;
    
    -- Delete from auth.users (requires security definer)
    DELETE FROM auth.users WHERE id = curr_user_id;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = public;