CREATE TABLE IF NOT EXISTS public.notification_user_states (
  notification_id uuid NOT NULL REFERENCES public.notifications(id) ON DELETE CASCADE,
  user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  read_at timestamptz,
  dismissed_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (notification_id, user_id)
);

GRANT SELECT, INSERT, UPDATE, DELETE ON public.notification_user_states TO authenticated;
GRANT ALL ON public.notification_user_states TO service_role;

ALTER TABLE public.notification_user_states ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "Users read own notification states" ON public.notification_user_states;
CREATE POLICY "Users read own notification states"
ON public.notification_user_states FOR SELECT TO authenticated
USING (auth.uid() = user_id);

DROP POLICY IF EXISTS "Users insert own notification states" ON public.notification_user_states;
CREATE POLICY "Users insert own notification states"
ON public.notification_user_states FOR INSERT TO authenticated
WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS "Users update own notification states" ON public.notification_user_states;
CREATE POLICY "Users update own notification states"
ON public.notification_user_states FOR UPDATE TO authenticated
USING (auth.uid() = user_id) WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS "Users delete own notification states" ON public.notification_user_states;
CREATE POLICY "Users delete own notification states"
ON public.notification_user_states FOR DELETE TO authenticated
USING (auth.uid() = user_id);

CREATE INDEX IF NOT EXISTS idx_notification_user_states_user ON public.notification_user_states(user_id);