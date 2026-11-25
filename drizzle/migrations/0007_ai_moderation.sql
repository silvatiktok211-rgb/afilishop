CREATE TABLE public.ai_moderation_settings (
  id int PRIMARY KEY DEFAULT 1 CHECK (id = 1),
  enabled boolean NOT NULL DEFAULT false,
  provider text NOT NULL DEFAULT 'openai',
  model text NOT NULL DEFAULT 'gpt-5-mini',
  analyze_comments boolean NOT NULL DEFAULT true,
  analyze_messages boolean NOT NULL DEFAULT true,
  hide_from_level text NOT NULL DEFAULT 'medium',
  alert_from_level text NOT NULL DEFAULT 'high',
  daily_request_limit int NOT NULL DEFAULT 2000,
  price_input_per_mtok numeric NOT NULL DEFAULT 0.25,
  price_output_per_mtok numeric NOT NULL DEFAULT 2.00,
  retention_days int NOT NULL DEFAULT 90,
  abuse_threshold int NOT NULL DEFAULT 3,
  endpoint_url text DEFAULT 'https://afilishop.lovable.app/api/public/ai-moderation',
  paused_reason text,
  updated_at timestamptz NOT NULL DEFAULT now()
);
INSERT INTO public.ai_moderation_settings (id) VALUES (1) ON CONFLICT DO NOTHING;
GRANT SELECT, UPDATE ON public.ai_moderation_settings TO authenticated;
GRANT ALL ON public.ai_moderation_settings TO service_role;
ALTER TABLE public.ai_moderation_settings ENABLE ROW LEVEL SECURITY;
CREATE POLICY "admins read ai settings" ON public.ai_moderation_settings FOR SELECT TO authenticated USING (public.has_role(auth.uid(),'admin'));
CREATE POLICY "admins update ai settings" ON public.ai_moderation_settings FOR UPDATE TO authenticated USING (public.has_role(auth.uid(),'admin')) WITH CHECK (public.has_role(auth.uid(),'admin'));

CREATE TABLE public.ai_moderation_events (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  content_type text NOT NULL,
  content_id uuid NOT NULL,
  author_id uuid,
  content_hash text NOT NULL,
  excerpt text,
  risk_level text,
  categories text[] NOT NULL DEFAULT '{}',
  reason text,
  confidence numeric,
  action text NOT NULL DEFAULT 'approved',
  status text NOT NULL DEFAULT 'ok',
  error text,
  provider text,
  model text,
  input_tokens int NOT NULL DEFAULT 0,
  output_tokens int NOT NULL DEFAULT 0,
  cost_usd numeric NOT NULL DEFAULT 0,
  reused_from uuid,
  reviewed_by uuid,
  reviewed_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (content_type, content_id)
);
CREATE INDEX ON public.ai_moderation_events (author_id, created_at DESC);
CREATE INDEX ON public.ai_moderation_events (action, created_at DESC);
CREATE INDEX ON public.ai_moderation_events (content_hash);
GRANT SELECT, UPDATE ON public.ai_moderation_events TO authenticated;
GRANT ALL ON public.ai_moderation_events TO service_role;
ALTER TABLE public.ai_moderation_events ENABLE ROW LEVEL SECURITY;
CREATE POLICY "admins read ai events" ON public.ai_moderation_events FOR SELECT TO authenticated USING (public.has_role(auth.uid(),'admin'));
CREATE POLICY "admins update ai events" ON public.ai_moderation_events FOR UPDATE TO authenticated USING (public.has_role(auth.uid(),'admin')) WITH CHECK (public.has_role(auth.uid(),'admin'));

ALTER TABLE public.product_comments ADD COLUMN IF NOT EXISTS ai_hidden boolean NOT NULL DEFAULT false;
ALTER TABLE public.video_comments ADD COLUMN IF NOT EXISTS ai_hidden boolean NOT NULL DEFAULT false;
CREATE POLICY "ai_hidden_restrict" ON public.product_comments AS RESTRICTIVE FOR SELECT
  USING (NOT ai_hidden OR user_id = auth.uid() OR public.has_role(auth.uid(),'admin'));
CREATE POLICY "ai_hidden_restrict" ON public.video_comments AS RESTRICTIVE FOR SELECT
  USING (NOT ai_hidden OR user_id = auth.uid() OR public.has_role(auth.uid(),'admin'));

INSERT INTO public.app_secrets (key, value)
SELECT 'AI_MODERATION_SECRET', to_jsonb(encode(extensions.gen_random_bytes(32),'hex'))
WHERE NOT EXISTS (SELECT 1 FROM public.app_secrets WHERE key='AI_MODERATION_SECRET');

CREATE OR REPLACE FUNCTION public.ai_moderation_dispatch()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = public, extensions AS $$
DECLARE cfg public.ai_moderation_settings; secret_val text; ctype text; author uuid; body text;
BEGIN
  SELECT * INTO cfg FROM public.ai_moderation_settings WHERE id = 1;
  IF cfg.enabled IS NOT TRUE OR coalesce(btrim(cfg.endpoint_url),'') = '' THEN RETURN NEW; END IF;
  IF TG_TABLE_NAME = 'messages' THEN
    IF NOT cfg.analyze_messages THEN RETURN NEW; END IF;
    ctype := 'message'; author := NEW.sender_id;
  ELSE
    IF NOT cfg.analyze_comments THEN RETURN NEW; END IF;
    ctype := CASE TG_TABLE_NAME WHEN 'product_comments' THEN 'product_comment' ELSE 'video_comment' END;
    author := NEW.user_id;
  END IF;
  body := NEW.content;
  IF coalesce(btrim(body),'') = '' THEN RETURN NEW; END IF;
  SELECT (value #>> '{}') INTO secret_val FROM public.app_secrets WHERE key='AI_MODERATION_SECRET';
  PERFORM net.http_post(url := cfg.endpoint_url,
    headers := jsonb_build_object('Content-Type','application/json','x-moderation-secret',secret_val),
    body := jsonb_build_object('content_type',ctype,'content_id',NEW.id,'author_id',author));
  RETURN NEW;
EXCEPTION WHEN OTHERS THEN RETURN NEW;
END $$;
REVOKE ALL ON FUNCTION public.ai_moderation_dispatch() FROM PUBLIC, anon, authenticated;

CREATE TRIGGER ai_moderation_dispatch AFTER INSERT ON public.product_comments FOR EACH ROW EXECUTE FUNCTION public.ai_moderation_dispatch();
CREATE TRIGGER ai_moderation_dispatch AFTER INSERT ON public.video_comments FOR EACH ROW EXECUTE FUNCTION public.ai_moderation_dispatch();
CREATE TRIGGER ai_moderation_dispatch AFTER INSERT ON public.messages FOR EACH ROW EXECUTE FUNCTION public.ai_moderation_dispatch();

-- Send limit (not a block): senders with several recent high/critical messages are throttled.
CREATE OR REPLACE FUNCTION public.ai_moderation_rate_limit()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE thr int; risky int; recent int;
BEGIN
  SELECT abuse_threshold INTO thr FROM public.ai_moderation_settings WHERE id=1 AND enabled;
  IF thr IS NULL OR thr <= 0 THEN RETURN NEW; END IF;
  SELECT count(*) INTO risky FROM public.ai_moderation_events
   WHERE author_id = NEW.sender_id AND content_type='message' AND risk_level IN ('high','critical')
     AND action <> 'released' AND created_at > now() - interval '1 hour';
  IF risky < thr THEN RETURN NEW; END IF;
  SELECT count(*) INTO recent FROM public.messages WHERE sender_id = NEW.sender_id AND created_at > now() - interval '10 minutes';
  IF recent >= 5 THEN
    RAISE EXCEPTION 'Limite de envio temporário: aguarde alguns minutos' USING ERRCODE='P0001';
  END IF;
  RETURN NEW;
END $$;
REVOKE ALL ON FUNCTION public.ai_moderation_rate_limit() FROM PUBLIC, anon, authenticated;
CREATE TRIGGER ai_moderation_rate_limit BEFORE INSERT ON public.messages FOR EACH ROW EXECUTE FUNCTION public.ai_moderation_rate_limit();