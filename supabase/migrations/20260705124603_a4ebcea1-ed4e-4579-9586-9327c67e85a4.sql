-- Enable pg_net for HTTP calls from DB
CREATE EXTENSION IF NOT EXISTS pg_net WITH SCHEMA extensions;

-- Table for FCM tokens
CREATE TABLE IF NOT EXISTS public.user_push_tokens (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  token text NOT NULL UNIQUE,
  platform text NOT NULL DEFAULT 'web',
  user_agent text,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_user_push_tokens_user_id ON public.user_push_tokens(user_id);

GRANT SELECT, INSERT, UPDATE, DELETE ON public.user_push_tokens TO authenticated;
GRANT ALL ON public.user_push_tokens TO service_role;

ALTER TABLE public.user_push_tokens ENABLE ROW LEVEL SECURITY;

CREATE POLICY "Users manage own push tokens"
  ON public.user_push_tokens
  FOR ALL
  TO authenticated
  USING (auth.uid() = user_id)
  WITH CHECK (auth.uid() = user_id);

CREATE TRIGGER update_user_push_tokens_updated_at
  BEFORE UPDATE ON public.user_push_tokens
  FOR EACH ROW EXECUTE FUNCTION public.update_updated_at_column();

-- Store the push endpoint config
CREATE TABLE IF NOT EXISTS public.push_config (
  id integer PRIMARY KEY DEFAULT 1,
  endpoint_url text NOT NULL,
  cron_secret text NOT NULL,
  CONSTRAINT single_row CHECK (id = 1)
);

GRANT SELECT ON public.push_config TO service_role;
ALTER TABLE public.push_config ENABLE ROW LEVEL SECURITY;

-- Insert stable published URL + placeholder for cron secret (updated below via app_secrets pattern)
INSERT INTO public.push_config (id, endpoint_url, cron_secret)
VALUES (
  1,
  'https://project--b92a42d1-b635-4475-ae65-af655ceeada6.lovable.app/api/public/send-push',
  ''
)
ON CONFLICT (id) DO NOTHING;

-- Trigger function: call our HTTP endpoint after notification insert
CREATE OR REPLACE FUNCTION public.dispatch_push_on_notification()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
  cfg public.push_config;
  secret_val text;
BEGIN
  SELECT * INTO cfg FROM public.push_config WHERE id = 1;
  IF cfg.endpoint_url IS NULL THEN RETURN NEW; END IF;

  -- Pull cron secret from app_secrets if present, fallback to cfg
  SELECT value INTO secret_val FROM public.app_secrets WHERE key = 'CRON_SECRET' LIMIT 1;
  IF secret_val IS NULL OR secret_val = '' THEN secret_val := cfg.cron_secret; END IF;

  PERFORM net.http_post(
    url := cfg.endpoint_url,
    headers := jsonb_build_object(
      'Content-Type', 'application/json',
      'x-cron-secret', COALESCE(secret_val, '')
    ),
    body := jsonb_build_object(
      'user_id', NEW.user_id,
      'title', NEW.title,
      'body', NEW.body,
      'link', NEW.link,
      'type', NEW.type::text,
      'notification_id', NEW.id
    )
  );

  RETURN NEW;
EXCEPTION WHEN OTHERS THEN
  -- Never break notification insert if HTTP fails
  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_dispatch_push_on_notification ON public.notifications;
CREATE TRIGGER trg_dispatch_push_on_notification
  AFTER INSERT ON public.notifications
  FOR EACH ROW EXECUTE FUNCTION public.dispatch_push_on_notification();