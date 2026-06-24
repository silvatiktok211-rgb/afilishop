
-- 1. video_shares: restrict to authenticated; user_id must match
DROP POLICY IF EXISTS "Anyone can insert shares" ON public.video_shares;
DROP POLICY IF EXISTS "Shares public read" ON public.video_shares;
CREATE POLICY "Authenticated can insert own shares" ON public.video_shares
  FOR INSERT TO authenticated
  WITH CHECK (auth.uid() = user_id);
CREATE POLICY "Authenticated can read shares" ON public.video_shares
  FOR SELECT TO authenticated
  USING (true);
REVOKE INSERT, SELECT ON public.video_shares FROM anon;

-- 2. live_gift_sends: restrict SELECT to authenticated only
DROP POLICY IF EXISTS "Anyone can view gift sends" ON public.live_gift_sends;
CREATE POLICY "Authenticated can view gift sends" ON public.live_gift_sends
  FOR SELECT TO authenticated
  USING (true);
REVOKE SELECT ON public.live_gift_sends FROM anon;

-- 3. conversations: explicit INSERT policy for participants (defense-in-depth alongside start_conversation SECURITY DEFINER)
CREATE POLICY "Participants can insert conversations" ON public.conversations
  FOR INSERT TO authenticated
  WITH CHECK (
    auth.uid() = requested_by
    AND (auth.uid() = user_a OR auth.uid() = user_b)
  );

-- 4. profiles: allow authenticated users to read basic profile data, but revoke sensitive columns from anon/authenticated
CREATE POLICY "Authenticated can view basic profiles" ON public.profiles
  FOR SELECT TO authenticated
  USING (true);

-- Column-level: hide phone, cep, fcm_token from clients. Only service_role keeps full access.
REVOKE SELECT ON public.profiles FROM anon, authenticated;
GRANT SELECT (
  id, display_name, avatar_url, created_at, updated_at, locale, status,
  verification_type, is_admin, is_banned, role, ultimo_acesso, streak_atual,
  streak_maximo, beneficio_streak, live_permission, last_seen_at, bio
) ON public.profiles TO authenticated;
-- Users still need to read their own sensitive columns; SECURITY DEFINER funcs or service_role handle that path.
GRANT SELECT (id, display_name, avatar_url, verification_type) ON public.profiles TO anon;
