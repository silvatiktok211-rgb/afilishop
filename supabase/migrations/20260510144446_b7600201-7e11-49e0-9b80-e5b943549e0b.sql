-- Function to delete user account data
CREATE OR REPLACE FUNCTION public.delete_user_account()
RETURNS void AS $$
DECLARE
    target_user_id uuid;
BEGIN
    target_user_id := auth.uid();
    
    IF target_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authorized';
    END IF;

    -- Delete related data (order matters if there are FKs)
    DELETE FROM public.user_points WHERE user_id = target_user_id;
    DELETE FROM public.user_roles WHERE user_id = target_user_id;
    DELETE FROM public.favorites WHERE user_id = target_user_id;
    DELETE FROM public.notification_preferences WHERE user_id = target_user_id;
    DELETE FROM public.notifications WHERE user_id = target_user_id;
    
    -- Delete the profile
    DELETE FROM public.profiles WHERE id = target_user_id;

    -- Note: We cannot delete the record from auth.users directly without service role.
    -- However, deleting the profile is often sufficient for GDPRO/Privacy as it holds the PII.
    -- To fully delete the auth user, one would typically use a trigger on profile deletion
    -- or a more complex setup. For now, we ensure the profile and app data are gone.
END;
$$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = public;
