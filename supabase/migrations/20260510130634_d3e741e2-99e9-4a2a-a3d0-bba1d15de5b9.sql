-- Atribuir role de admin para o e-mail principal
INSERT INTO public.user_roles (user_id, role)
SELECT id, 'admin'
FROM auth.users
WHERE email = 'silvatiktok211@gmail.com'
ON CONFLICT (user_id, role) DO NOTHING;