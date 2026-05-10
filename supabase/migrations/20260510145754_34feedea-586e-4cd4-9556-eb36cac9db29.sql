-- 1. Ensure the user has the 'admin' role in the profiles table
UPDATE public.profiles 
SET role = 'admin', is_admin = true
WHERE id = '48883d13-bb16-4682-a38c-59f3fb75642e';

-- 2. Ensure the user has the 'admin' role in the user_roles table
INSERT INTO public.user_roles (user_id, role)
VALUES ('48883d13-bb16-4682-a38c-59f3fb75642e', 'admin')
ON CONFLICT (user_id, role) DO NOTHING;

-- Also update existing entries if they are not admin
UPDATE public.user_roles
SET role = 'admin'
WHERE user_id = '48883d13-bb16-4682-a38c-59f3fb75642e' AND role != 'admin';
