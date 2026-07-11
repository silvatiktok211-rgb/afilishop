CREATE TABLE IF NOT EXISTS public.user_app_preferences (
  user_id uuid PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
  vip_affiliate_help_enabled boolean NOT NULL DEFAULT true,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

GRANT SELECT, INSERT, UPDATE, DELETE ON public.user_app_preferences TO authenticated;
GRANT ALL ON public.user_app_preferences TO service_role;

ALTER TABLE public.user_app_preferences ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "Users manage own app preferences" ON public.user_app_preferences;
CREATE POLICY "Users manage own app preferences"
  ON public.user_app_preferences
  FOR ALL
  TO authenticated
  USING (auth.uid() = user_id)
  WITH CHECK (auth.uid() = user_id);

CREATE OR REPLACE FUNCTION public.update_user_app_preferences_updated_at()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
  NEW.updated_at = now();
  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_user_app_preferences_updated_at ON public.user_app_preferences;
CREATE TRIGGER trg_user_app_preferences_updated_at
  BEFORE UPDATE ON public.user_app_preferences
  FOR EACH ROW
  EXECUTE FUNCTION public.update_user_app_preferences_updated_at();