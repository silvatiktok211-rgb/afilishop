ALTER TABLE public.messages
  ADD COLUMN ai_prechecked boolean NOT NULL DEFAULT false;

ALTER TABLE public.ai_moderation_events
  ADD COLUMN conversation_id uuid REFERENCES public.conversations(id) ON DELETE CASCADE;

CREATE INDEX ai_moderation_events_conversation_created_idx
  ON public.ai_moderation_events (conversation_id, created_at DESC)
  WHERE conversation_id IS NOT NULL;

CREATE TABLE public.chat_user_moderation (
  user_id uuid PRIMARY KEY REFERENCES public.profiles(id) ON DELETE CASCADE,
  offense_count integer NOT NULL DEFAULT 0,
  cooldown_until timestamptz,
  last_offense_at timestamptz,
  updated_at timestamptz NOT NULL DEFAULT now()
);
GRANT SELECT ON public.chat_user_moderation TO authenticated;
GRANT ALL ON public.chat_user_moderation TO service_role;
ALTER TABLE public.chat_user_moderation ENABLE ROW LEVEL SECURITY;
CREATE POLICY "Users read own chat cooldown"
  ON public.chat_user_moderation FOR SELECT TO authenticated
  USING (user_id = auth.uid());

CREATE TABLE public.chat_conversation_moderation (
  conversation_id uuid PRIMARY KEY REFERENCES public.conversations(id) ON DELETE CASCADE,
  paused_until timestamptz,
  reason text,
  updated_at timestamptz NOT NULL DEFAULT now()
);
GRANT SELECT ON public.chat_conversation_moderation TO authenticated;
GRANT ALL ON public.chat_conversation_moderation TO service_role;
ALTER TABLE public.chat_conversation_moderation ENABLE ROW LEVEL SECURITY;
CREATE POLICY "Participants read conversation pause"
  ON public.chat_conversation_moderation FOR SELECT TO authenticated
  USING (EXISTS (
    SELECT 1 FROM public.conversations c
    WHERE c.id = conversation_id
      AND (c.user_a = auth.uid() OR c.user_b = auth.uid())
  ));

CREATE OR REPLACE FUNCTION public.ai_moderation_rate_limit()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = 'public'
AS $function$
DECLARE user_pause timestamptz; conversation_pause timestamptz; remaining text;
BEGIN
  SELECT cooldown_until INTO user_pause
  FROM public.chat_user_moderation
  WHERE user_id = NEW.sender_id;
  IF user_pause IS NOT NULL AND user_pause > now() THEN
    remaining := greatest(1, ceil(extract(epoch FROM (user_pause - now()))))::text;
    RAISE EXCEPTION 'Envio pausado por %s segundos para preservar uma conversa respeitosa.', remaining USING ERRCODE='P0001';
  END IF;

  SELECT paused_until INTO conversation_pause
  FROM public.chat_conversation_moderation
  WHERE conversation_id = NEW.conversation_id;
  IF conversation_pause IS NOT NULL AND conversation_pause > now() THEN
    remaining := greatest(1, ceil(extract(epoch FROM (conversation_pause - now()))))::text;
    RAISE EXCEPTION 'Conversa pausada por %s segundos para ambos os participantes.', remaining USING ERRCODE='P0001';
  END IF;
  RETURN NEW;
END;
$function$;

CREATE OR REPLACE FUNCTION public.ai_moderation_dispatch()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = 'public', 'extensions'
AS $function$
DECLARE cfg public.ai_moderation_settings; secret_val text; ctype text; author uuid; body text;
BEGIN
  SELECT * INTO cfg FROM public.ai_moderation_settings WHERE id = 1;
  IF cfg.enabled IS NOT TRUE OR coalesce(btrim(cfg.endpoint_url),'') = '' THEN RETURN NEW; END IF;
  IF TG_TABLE_NAME = 'messages' THEN
    IF NOT cfg.analyze_messages OR NEW.ai_prechecked THEN RETURN NEW; END IF;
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
END;
$function$;

COMMENT ON COLUMN public.messages.ai_prechecked IS 'Mensagem classificada antes do INSERT; não despachar nova análise automática.';
COMMENT ON TABLE public.chat_user_moderation IS 'Pausas educativas automáticas: 30s, 2min e 15min, sem bloqueio de conta.';
COMMENT ON TABLE public.chat_conversation_moderation IS 'Pausa mútua automática de 3min quando ambos os participantes se ofendem.';