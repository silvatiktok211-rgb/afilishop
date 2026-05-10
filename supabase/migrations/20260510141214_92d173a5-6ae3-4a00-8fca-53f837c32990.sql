
-- 1. Profiles: drop overly permissive public-read policies, replace with authenticated-only
DROP POLICY IF EXISTS "Profiles are viewable by everyone" ON public.profiles;
DROP POLICY IF EXISTS "Public profiles are viewable by everyone" ON public.profiles;
DROP POLICY IF EXISTS "Perfis visíveis por todos" ON public.profiles;

CREATE POLICY "Authenticated users can view profiles"
  ON public.profiles FOR SELECT
  TO authenticated
  USING (true);

-- 2. Notifications: restrict DELETE policies to authenticated role only
DROP POLICY IF EXISTS "Users can delete their own non-protected notifications" ON public.notifications;
DROP POLICY IF EXISTS "Users can delete their own notifications" ON public.notifications;
DROP POLICY IF EXISTS "Admins can delete any notification" ON public.notifications;

CREATE POLICY "Users delete own non-protected notifications"
  ON public.notifications FOR DELETE
  TO authenticated
  USING (auth.uid() = user_id AND is_system_protected = false);

CREATE POLICY "Admins delete any notification"
  ON public.notifications FOR DELETE
  TO authenticated
  USING (public.has_role(auth.uid(), 'admin'::public.app_role));

-- 3. Notifications: prevent users from changing is_system_protected to bypass delete protection
CREATE OR REPLACE FUNCTION public.prevent_notification_protection_bypass()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
  IF OLD.is_system_protected IS DISTINCT FROM NEW.is_system_protected
     AND NOT public.has_role(auth.uid(), 'admin'::public.app_role) THEN
    RAISE EXCEPTION 'Only admins can change is_system_protected';
  END IF;
  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_prevent_notif_protection_bypass ON public.notifications;
CREATE TRIGGER trg_prevent_notif_protection_bypass
  BEFORE UPDATE ON public.notifications
  FOR EACH ROW
  EXECUTE FUNCTION public.prevent_notification_protection_bypass();

-- 4. Point transactions: remove direct user insert. Server function uses service role.
DROP POLICY IF EXISTS "Users insert own tx" ON public.point_transactions;

-- 5. Fix function search_path
CREATE OR REPLACE FUNCTION public.handle_new_user()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $function$
BEGIN
  INSERT INTO public.profiles (id, display_name, avatar_url, role, status)
  VALUES (
    NEW.id,
    NEW.raw_user_meta_data->>'full_name',
    NEW.raw_user_meta_data->>'avatar_url',
    COALESCE(NEW.raw_user_meta_data->>'role', 'usuario'),
    'active'
  )
  ON CONFLICT (id) DO NOTHING;
  RETURN NEW;
END;
$function$;

CREATE OR REPLACE FUNCTION public.is_admin()
RETURNS boolean
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $function$
BEGIN
  RETURN EXISTS (
    SELECT 1 FROM public.profiles
    WHERE id = auth.uid() AND role = 'admin'
  );
END;
$function$;

-- 6. Realtime authorization: users can only subscribe to their own user-scoped channels
-- Channel naming convention: "user:<uid>" for per-user notifications
ALTER TABLE IF EXISTS realtime.messages ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "Users subscribe to own user channel" ON realtime.messages;
CREATE POLICY "Users subscribe to own user channel"
  ON realtime.messages FOR SELECT
  TO authenticated
  USING (
    realtime.topic() = ('user:' || auth.uid()::text)
    OR realtime.topic() LIKE 'public:%'
  );
