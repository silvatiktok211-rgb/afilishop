
ALTER TYPE public.notification_type ADD VALUE IF NOT EXISTS 'new_message';

-- Recreate after_message_insert to also fire a notification with a deep link
CREATE OR REPLACE FUNCTION public.after_message_insert()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  c public.conversations;
  preview text;
  recipient uuid;
  sender_name text;
BEGIN
  SELECT * INTO c FROM public.conversations WHERE id = NEW.conversation_id;
  preview := CASE
    WHEN NEW.attachment_url IS NOT NULL AND NEW.attachment_type = 'image' THEN '📷 Imagem'
    WHEN NEW.attachment_url IS NOT NULL AND NEW.attachment_type = 'audio' THEN '🎤 Áudio'
    WHEN NEW.attachment_url IS NOT NULL THEN '📎 Anexo'
    ELSE left(coalesce(NEW.content,''), 120)
  END;
  UPDATE public.conversations
  SET last_message_at = NEW.created_at,
      last_message_preview = preview,
      last_message_sender = NEW.sender_id,
      unread_a = CASE WHEN NEW.sender_id = c.user_a THEN unread_a ELSE unread_a + 1 END,
      unread_b = CASE WHEN NEW.sender_id = c.user_b THEN unread_b ELSE unread_b + 1 END
  WHERE id = NEW.conversation_id;

  recipient := CASE WHEN NEW.sender_id = c.user_a THEN c.user_b ELSE c.user_a END;
  SELECT COALESCE(display_name, 'Alguém') INTO sender_name FROM public.profiles WHERE id = NEW.sender_id;

  INSERT INTO public.notifications (user_id, title, body, type, link)
  VALUES (
    recipient,
    '💬 ' || sender_name,
    preview,
    'new_message',
    '/mensagens/' || NEW.conversation_id::text
  );

  RETURN NEW;
END $$;
