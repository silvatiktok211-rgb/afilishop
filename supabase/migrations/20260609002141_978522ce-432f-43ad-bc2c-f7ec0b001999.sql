
-- 2. parent_id para respostas
ALTER TABLE public.video_comments
  ADD COLUMN IF NOT EXISTS parent_id uuid
  REFERENCES public.video_comments(id) ON DELETE CASCADE;
CREATE INDEX IF NOT EXISTS idx_video_comments_parent
  ON public.video_comments(parent_id, created_at);

-- 3. Trigger: novo seguidor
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
  INSERT INTO public.notifications (user_id, title, body, type, link)
  VALUES (
    NEW.following_id,
    '👥 Novo seguidor',
    follower_name || ' começou a seguir você',
    'follow',
    '/perfil/' || NEW.follower_id::text
  );
  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_notify_on_follow ON public.user_follows;
CREATE TRIGGER trg_notify_on_follow
AFTER INSERT ON public.user_follows
FOR EACH ROW EXECUTE FUNCTION public.notify_on_follow();

-- 4. Trigger: like em vídeo
CREATE OR REPLACE FUNCTION public.notify_on_video_like()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  owner_id uuid;
  liker_name text;
BEGIN
  SELECT user_id INTO owner_id FROM public.social_videos WHERE id = NEW.video_id;
  IF owner_id IS NULL OR owner_id = NEW.user_id THEN RETURN NEW; END IF;
  SELECT COALESCE(display_name, 'Alguém') INTO liker_name
    FROM public.profiles WHERE id = NEW.user_id;
  INSERT INTO public.notifications (user_id, title, body, type, link)
  VALUES (
    owner_id,
    '❤️ Nova curtida',
    liker_name || ' curtiu seu vídeo',
    'video_like',
    '/videos?v=' || NEW.video_id::text
  );
  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_notify_on_video_like ON public.video_likes;
CREATE TRIGGER trg_notify_on_video_like
AFTER INSERT ON public.video_likes
FOR EACH ROW EXECUTE FUNCTION public.notify_on_video_like();

-- 5. Trigger: comentário ou resposta em vídeo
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
      INSERT INTO public.notifications (user_id, title, body, type, link)
      VALUES (
        parent_author,
        '💬 Nova resposta',
        who_name || ' respondeu seu comentário: ' || left(NEW.content, 80),
        'video_reply',
        '/videos?v=' || NEW.video_id::text
      );
    END IF;
  END IF;

  IF owner_id IS NOT NULL
     AND owner_id <> NEW.user_id
     AND (NEW.parent_id IS NULL OR owner_id <> COALESCE(parent_author, '00000000-0000-0000-0000-000000000000'::uuid))
  THEN
    INSERT INTO public.notifications (user_id, title, body, type, link)
    VALUES (
      owner_id,
      '💬 Novo comentário',
      who_name || ' comentou: ' || left(NEW.content, 80),
      'video_comment',
      '/videos?v=' || NEW.video_id::text
    );
  END IF;

  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_notify_on_video_comment ON public.video_comments;
CREATE TRIGGER trg_notify_on_video_comment
AFTER INSERT ON public.video_comments
FOR EACH ROW EXECUTE FUNCTION public.notify_on_video_comment();

-- 6. Gate de seguidores para Lives
CREATE OR REPLACE FUNCTION public.has_min_followers(_user_id uuid, _min integer)
RETURNS boolean
LANGUAGE sql
STABLE SECURITY DEFINER
SET search_path = public
AS $$
  SELECT (SELECT COUNT(*) FROM public.user_follows WHERE following_id = _user_id) >= _min;
$$;
