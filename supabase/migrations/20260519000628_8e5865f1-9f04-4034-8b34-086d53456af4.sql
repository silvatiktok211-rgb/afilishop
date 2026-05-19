
-- Enable extensions for cron jobs
CREATE EXTENSION IF NOT EXISTS pg_cron;
CREATE EXTENSION IF NOT EXISTS pg_net;

-- New OAuth integration table (PKCE flow)
CREATE TABLE IF NOT EXISTS public.ml_integration (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  access_token text,
  refresh_token text,
  expires_at timestamptz,
  connected_at timestamptz,
  ml_user_id text,
  ml_nickname text,
  status text NOT NULL DEFAULT 'disconnected',
  last_error text,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

ALTER TABLE public.ml_integration ENABLE ROW LEVEL SECURITY;

CREATE POLICY "Admins manage ml_integration"
  ON public.ml_integration
  FOR ALL
  TO authenticated
  USING (has_role(auth.uid(), 'admin'::app_role))
  WITH CHECK (has_role(auth.uid(), 'admin'::app_role));

CREATE TRIGGER set_updated_at_ml_integration
  BEFORE UPDATE ON public.ml_integration
  FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();

-- Ensure singleton row
INSERT INTO public.ml_integration (status) VALUES ('disconnected')
  ON CONFLICT DO NOTHING;
