-- Keep the sender identity on grouped private-message notifications so the UI
-- can render the same public avatar/frame used in profile and comments.

CREATE OR REPLACE FUNCTION public.after_message_insert()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  c public.conversations;
  preview text;
  recipient uuid;
  sender_name text;
BEGIN
  SELECT * INTO c
  FROM public.conversations
  WHERE id = NEW.conversation_id;

  IF c.id IS NULL THEN
    RETURN NEW;
  END IF;

  preview := CASE
    WHEN NEW.attachment_url IS NOT NULL AND NEW.attachment_type = 'image' THEN '📷 Imagem'
    WHEN NEW.attachment_url IS NOT NULL AND NEW.attachment_type = 'audio' THEN '🎤 Áudio'
    WHEN NEW.attachment_url IS NOT NULL THEN '📎 Anexo'
    ELSE left(coalesce(NEW.content, ''), 120)
  END;

  UPDATE public.conversations
  SET last_message_at = NEW.created_at,
      last_message_preview = preview,
      last_message_sender = NEW.sender_id,
      unread_a = CASE WHEN NEW.sender_id = c.user_a THEN unread_a ELSE unread_a + 1 END,
      unread_b = CASE WHEN NEW.sender_id = c.user_b THEN unread_b ELSE unread_b + 1 END
  WHERE id = NEW.conversation_id;

  recipient := CASE
    WHEN NEW.sender_id = c.user_a THEN c.user_b
    ELSE c.user_a
  END;

  SELECT COALESCE(NULLIF(trim(display_name), ''), 'Alguém')
  INTO sender_name
  FROM public.profiles
  WHERE id = NEW.sender_id;

  sender_name := COALESCE(sender_name, 'Alguém');

  PERFORM public.upsert_social_notification(
    recipient,
    'msg:conv:' || NEW.conversation_id::text,
    'new_message'::public.notification_type,
    NEW.sender_id,
    sender_name || ' enviou uma mensagem',
    sender_name || ' enviou {count} mensagens',
    preview,
    '/mensagens/' || NEW.conversation_id::text
  );

  RETURN NEW;
END;
$$;
