
-- 1. Add aggregation columns
ALTER TABLE public.notifications
  ADD COLUMN IF NOT EXISTS group_key text,
  ADD COLUMN IF NOT EXISTS count integer NOT NULL DEFAULT 1;

CREATE INDEX IF NOT EXISTS notifications_user_group_unread_idx
  ON public.notifications (user_id, group_key)
  WHERE read_at IS NULL;

-- 2. Helper: upsert a grouped notification for a given user/group_key.
-- If an unread notification with same (user_id, group_key) exists, update it
-- (bump count, refresh title/body/link/created_at). Otherwise insert new.
CREATE OR REPLACE FUNCTION public.upsert_grouped_notification(
  _user_id uuid,
  _group_key text,
  _type public.notification_type,
  _title_template text,   -- may contain {count}
  _body text,
  _link text
)
RETURNS void
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  existing_id uuid;
  new_count integer;
  final_title text;
BEGIN
  SELECT id, count INTO existing_id, new_count
  FROM public.notifications
  WHERE user_id = _user_id
    AND group_key = _group_key
    AND read_at IS NULL
  ORDER BY created_at DESC
  LIMIT 1;

  IF existing_id IS NOT NULL THEN
    new_count := COALESCE(new_count, 1) + 1;
    final_title := replace(_title_template, '{count}', new_count::text);
    UPDATE public.notifications
    SET count = new_count,
        title = final_title,
        body  = _body,
        link  = COALESCE(_link, link),
        created_at = now()
    WHERE id = existing_id;
  ELSE
    final_title := replace(_title_template, '{count}', '1');
    INSERT INTO public.notifications (user_id, title, body, type, link, group_key, count)
    VALUES (_user_id, final_title, _body, _type, _link, _group_key, 1);
  END IF;
END $$;

-- 3. Rewrite triggers to aggregate

-- 3a. Video like
CREATE OR REPLACE FUNCTION public.notify_on_video_like()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  owner_id uuid;
  liker_name text;
  gkey text;
BEGIN
  SELECT user_id INTO owner_id FROM public.social_videos WHERE id = NEW.video_id;
  IF owner_id IS NULL OR owner_id = NEW.user_id THEN RETURN NEW; END IF;
  SELECT COALESCE(display_name, 'Alguém') INTO liker_name
    FROM public.profiles WHERE id = NEW.user_id;
  gkey := 'like:video:' || NEW.video_id::text;
  PERFORM public.upsert_grouped_notification(
    owner_id,
    gkey,
    'video_like'::public.notification_type,
    '❤️ {count} curtidas no seu vídeo',
    liker_name || ' e outras pessoas curtiram seu vídeo',
    '/videos?v=' || NEW.video_id::text
  );
  RETURN NEW;
END $$;

-- 3b. Video comment / reply
CREATE OR REPLACE FUNCTION public.notify_on_video_comment()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  owner_id uuid;
  parent_author uuid;
  who_name text;
BEGIN
  SELECT user_id INTO owner_id FROM public.social_videos WHERE id = NEW.video_id;
  SELECT COALESCE(display_name, 'Alguém') INTO who_name
    FROM public.profiles WHERE id = NEW.user_id;

  IF NEW.parent_id IS NOT NULL THEN
    SELECT user_id INTO parent_author
      FROM public.video_comments WHERE id = NEW.parent_id;
    IF parent_author IS NOT NULL AND parent_author <> NEW.user_id THEN
      PERFORM public.upsert_grouped_notification(
        parent_author,
        'reply:comment:' || NEW.parent_id::text,
        'video_reply'::public.notification_type,
        '💬 {count} novas respostas ao seu comentário',
        who_name || ': ' || left(NEW.content, 80),
        '/videos?v=' || NEW.video_id::text
      );
    END IF;
  END IF;

  IF owner_id IS NOT NULL
     AND owner_id <> NEW.user_id
     AND (NEW.parent_id IS NULL OR owner_id <> COALESCE(parent_author, '00000000-0000-0000-0000-000000000000'::uuid))
  THEN
    PERFORM public.upsert_grouped_notification(
      owner_id,
      'comment:video:' || NEW.video_id::text,
      'video_comment'::public.notification_type,
      '💬 {count} novos comentários no seu vídeo',
      who_name || ': ' || left(NEW.content, 80),
      '/videos?v=' || NEW.video_id::text
    );
  END IF;

  RETURN NEW;
END $$;

-- 3c. Follow
CREATE OR REPLACE FUNCTION public.notify_on_follow()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  follower_name text;
BEGIN
  IF NEW.follower_id = NEW.following_id THEN RETURN NEW; END IF;
  SELECT COALESCE(display_name, 'Alguém') INTO follower_name
    FROM public.profiles WHERE id = NEW.follower_id;
  PERFORM public.upsert_grouped_notification(
    NEW.following_id,
    'follow:' || NEW.following_id::text,
    'follow'::public.notification_type,
    '👥 {count} novos seguidores',
    follower_name || ' e outras pessoas começaram a te seguir',
    '/perfil/' || NEW.follower_id::text
  );
  RETURN NEW;
END $$;

-- 3d. Messages: aggregate per conversation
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
  SELECT COALESCE(display_name, 'Alguém') INTO sender_name
    FROM public.profiles WHERE id = NEW.sender_id;

  PERFORM public.upsert_grouped_notification(
    recipient,
    'msg:conv:' || NEW.conversation_id::text,
    'new_message'::public.notification_type,
    '💬 ' || sender_name || ' ({count} mensagens)',
    preview,
    '/mensagens/' || NEW.conversation_id::text
  );

  RETURN NEW;
END $$;
