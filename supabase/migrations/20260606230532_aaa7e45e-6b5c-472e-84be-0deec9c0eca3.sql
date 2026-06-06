CREATE POLICY "Users can update own push token"
ON public.profiles
FOR UPDATE
TO authenticated
USING (auth.uid() = id)
WITH CHECK (
  auth.uid() = id
  AND role IS NOT DISTINCT FROM (SELECT p.role FROM public.profiles p WHERE p.id = profiles.id)
  AND is_admin IS NOT DISTINCT FROM (SELECT p.is_admin FROM public.profiles p WHERE p.id = profiles.id)
  AND is_banned IS NOT DISTINCT FROM (SELECT p.is_banned FROM public.profiles p WHERE p.id = profiles.id)
  AND status IS NOT DISTINCT FROM (SELECT p.status FROM public.profiles p WHERE p.id = profiles.id)
  AND verification_type IS NOT DISTINCT FROM (SELECT p.verification_type FROM public.profiles p WHERE p.id = profiles.id)
);