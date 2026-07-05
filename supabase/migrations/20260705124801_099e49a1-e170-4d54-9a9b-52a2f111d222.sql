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

  SELECT (value #>> '{}') INTO secret_val
    FROM public.app_secrets WHERE key = 'PUSH_DISPATCH_SECRET' LIMIT 1;

  PERFORM net.http_post(
    url := cfg.endpoint_url,
    headers := jsonb_build_object(
      'Content-Type', 'application/json',
      'x-dispatch-secret', COALESCE(secret_val, '')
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
  RETURN NEW;
END;
$$;