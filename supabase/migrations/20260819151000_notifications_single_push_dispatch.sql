-- Um único caminho de push de produção:
-- public.notifications -> trigger -> /api/public/send-push -> FCM.
--
-- A tabela abaixo fornece idempotência persistente para retries do pg_net e
-- evita que o mesmo evento de notificação seja entregue duas vezes.

CREATE TABLE IF NOT EXISTS public.push_dispatch_receipts (
  dispatch_key text PRIMARY KEY,
  notification_id uuid NULL REFERENCES public.notifications(id) ON DELETE CASCADE,
  status text NOT NULL DEFAULT 'processing' CHECK (status IN ('processing', 'done')),
  sent integer NOT NULL DEFAULT 0 CHECK (sent >= 0),
  failed integer NOT NULL DEFAULT 0 CHECK (failed >= 0),
  created_at timestamptz NOT NULL DEFAULT now(),
  completed_at timestamptz NULL
);

CREATE INDEX IF NOT EXISTS idx_push_dispatch_receipts_notification
  ON public.push_dispatch_receipts(notification_id);
CREATE INDEX IF NOT EXISTS idx_push_dispatch_receipts_created_at
  ON public.push_dispatch_receipts(created_at DESC);

ALTER TABLE public.push_dispatch_receipts ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON TABLE public.push_dispatch_receipts FROM PUBLIC;
REVOKE ALL ON TABLE public.push_dispatch_receipts FROM anon;
REVOKE ALL ON TABLE public.push_dispatch_receipts FROM authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.push_dispatch_receipts TO service_role;

-- Recria o despachante para suportar:
-- 1) usuário individual;
-- 2) broadcast (user_id NULL);
-- 3) atualizações reais de notificações agrupadas.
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
  IF cfg.endpoint_url IS NULL OR btrim(cfg.endpoint_url) = '' THEN
    RETURN NEW;
  END IF;

  SELECT (value #>> '{}') INTO secret_val
  FROM public.app_secrets
  WHERE key = 'PUSH_DISPATCH_SECRET'
  LIMIT 1;

  IF secret_val IS NULL OR btrim(secret_val) = '' THEN
    RETURN NEW;
  END IF;

  PERFORM net.http_post(
    url := cfg.endpoint_url,
    headers := jsonb_build_object(
      'Content-Type', 'application/json',
      'x-dispatch-secret', secret_val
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
  -- Nunca impedir a criação/atualização da notificação interna se o push falhar.
  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_dispatch_push_on_notification ON public.notifications;
CREATE TRIGGER trg_dispatch_push_on_notification
AFTER INSERT OR UPDATE OF count, title, body, link, created_at
ON public.notifications
FOR EACH ROW
EXECUTE FUNCTION public.dispatch_push_on_notification();
