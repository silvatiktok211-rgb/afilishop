
-- 1) profiles: consolidate UPDATE policies (fix privilege escalation)
DROP POLICY IF EXISTS "Users can update own basic profile" ON public.profiles;
DROP POLICY IF EXISTS "Users can update own push token" ON public.profiles;

CREATE POLICY "Users can update own profile"
ON public.profiles
FOR UPDATE
TO authenticated
USING (auth.uid() = id)
WITH CHECK (
  auth.uid() = id
  AND NOT (role IS DISTINCT FROM (SELECT p.role FROM public.profiles p WHERE p.id = profiles.id))
  AND NOT (is_admin IS DISTINCT FROM (SELECT p.is_admin FROM public.profiles p WHERE p.id = profiles.id))
  AND NOT (is_banned IS DISTINCT FROM (SELECT p.is_banned FROM public.profiles p WHERE p.id = profiles.id))
  AND NOT (status IS DISTINCT FROM (SELECT p.status FROM public.profiles p WHERE p.id = profiles.id))
  AND NOT (verification_type IS DISTINCT FROM (SELECT p.verification_type FROM public.profiles p WHERE p.id = profiles.id))
);

-- 2) profiles: hide sensitive columns from other authenticated users via column privileges.
-- Owner and admin reads go through a SECURITY DEFINER RPC.
REVOKE SELECT (phone, cep, fcm_token) ON public.profiles FROM authenticated;
REVOKE SELECT (phone, cep, fcm_token) ON public.profiles FROM anon;

CREATE OR REPLACE FUNCTION public.get_my_private_profile()
RETURNS TABLE(phone text, cep text)
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
  SELECT phone, cep FROM public.profiles WHERE id = auth.uid();
$$;

GRANT EXECUTE ON FUNCTION public.get_my_private_profile() TO authenticated;

-- 3) live_gift_sends: restrict SELECT to host of the live or the sender
DROP POLICY IF EXISTS "Authenticated can view gift sends" ON public.live_gift_sends;

CREATE POLICY "Participants can view gift sends"
ON public.live_gift_sends
FOR SELECT
TO authenticated
USING (
  sender_id = auth.uid()
  OR EXISTS (
    SELECT 1 FROM public.lives l
    WHERE l.id = live_gift_sends.live_id AND l.host_id = auth.uid()
  )
);

-- 4) user_follows: restrict SELECT to authenticated
DROP POLICY IF EXISTS "Follows public read" ON public.user_follows;

CREATE POLICY "Authenticated can read follows"
ON public.user_follows
FOR SELECT
TO authenticated
USING (true);

-- 5) video_view_events: replace WITH CHECK (true) with owner/anon check
DROP POLICY IF EXISTS "Anyone can insert view events" ON public.video_view_events;

CREATE POLICY "Insert own or anonymous view events"
ON public.video_view_events
FOR INSERT
TO anon, authenticated
WITH CHECK (user_id IS NULL OR user_id = auth.uid());
