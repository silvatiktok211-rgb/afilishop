-- TikTok-style social notifications: group activity by actor and expose the
-- actor profile to the UI without changing existing read/delete semantics.

ALTER TABLE public.notifications
  ADD COLUMN IF NOT EXISTS actor_id uuid REFERENCES public.profiles(id) ON DELETE SET NULL;

CREATE INDEX IF NOT EXISTS notifications_actor_id_idx
  ON public.notifications(actor_id);

CREATE OR REPLACE FUNCTION public.upsert_social_notification(
  _user_id uuid,
  _group_key text,
  _type public.notification_type,
  _actor_id uuid,
  _singular_title text,
  _plural_title text,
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
  next_count integer;
BEGIN
  PERFORM pg_advisory_xact_lock(hashtext(_user_id::text || ':' || _group_key));

  SELECT id, COALESCE(count, 1) + 1
    INTO existing_id, next_count
    FROM public.notifications
   WHERE user_id = _user_id
     AND group_key = _group_key
     AND read_at IS NULL
   ORDER BY created_at DESC
   LIMIT 1
   FOR UPDATE;

  IF existing_id IS NOT NULL THEN
    UPDATE public.notifications
       SET count = next_count,
           actor_id = _actor_id,
           title = replace(_plural_title, '{count}', next_count::text),
           body = _body,
           link = _link,
           created_at = now(),
           read_at = NULL,
           is_read = false,
           read = false
     WHERE id = existing_id;
  ELSE
    INSERT INTO public.notifications (
      user_id, type, title, body, link, group_key, count, actor_id,
      is_read, read, created_at
    ) VALUES (
      _user_id, _type, _singular_title, _body, _link, _group_key, 1,
      _actor_id, false, false, now()
    );
  END IF;
END;
$$;

REVOKE ALL ON FUNCTION public.upsert_social_notification(
  uuid, text, public.notification_type, uuid, text, text, text, text
) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.upsert_social_notification(
  uuid, text, public.notification_type, uuid, text, text, text, text
) TO authenticated, service_role;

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
  SELECT user_id INTO owner_id
    FROM public.social_videos
   WHERE id = NEW.video_id;

  IF owner_id IS NULL OR owner_id = NEW.user_id THEN RETURN NEW; END IF;

  SELECT COALESCE(NULLIF(trim(display_name), ''), 'Alguém')
    INTO liker_name
    FROM public.profiles
   WHERE id = NEW.user_id;
  liker_name := COALESCE(liker_name, 'Alguém');

  PERFORM public.upsert_social_notification(
    owner_id,
    'video_like:actor:' || NEW.user_id::text,
    'video_like'::public.notification_type,
    NEW.user_id,
    liker_name || ' curtiu seu vídeo',
    liker_name || ' curtiu {count} dos seus vídeos',
    'Toque para ver a curtida mais recente.',
    '/videos?v=' || NEW.video_id::text
  );

  RETURN NEW;
END;
$$;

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
  preview text;
BEGIN
  SELECT user_id INTO owner_id
    FROM public.social_videos
   WHERE id = NEW.video_id;

  SELECT COALESCE(NULLIF(trim(display_name), ''), 'Alguém')
    INTO who_name
    FROM public.profiles
   WHERE id = NEW.user_id;
  who_name := COALESCE(who_name, 'Alguém');
  preview := left(COALESCE(NEW.content, ''), 80);

  IF NEW.parent_id IS NOT NULL THEN
    SELECT user_id INTO parent_author
      FROM public.video_comments
     WHERE id = NEW.parent_id;

    IF parent_author IS NOT NULL AND parent_author <> NEW.user_id THEN
      PERFORM public.upsert_social_notification(
        parent_author,
        'video_reply:actor:' || NEW.user_id::text || ':parent:' || NEW.parent_id::text,
        'video_reply'::public.notification_type,
        NEW.user_id,
        who_name || ' respondeu ao seu comentário',
        who_name || ' respondeu {count} vezes ao seu comentário',
        preview,
        '/videos?v=' || NEW.video_id::text
      );
    END IF;
  END IF;

  IF owner_id IS NOT NULL
     AND owner_id <> NEW.user_id
     AND (
       NEW.parent_id IS NULL
       OR owner_id <> COALESCE(parent_author, '00000000-0000-0000-0000-000000000000'::uuid)
     )
  THEN
    PERFORM public.upsert_social_notification(
      owner_id,
      'video_comment:actor:' || NEW.user_id::text || ':video:' || NEW.video_id::text,
      'video_comment'::public.notification_type,
      NEW.user_id,
      who_name || ' comentou no seu vídeo',
      who_name || ' comentou {count} vezes no seu vídeo',
      preview,
      '/videos?v=' || NEW.video_id::text
    );
  END IF;

  RETURN NEW;
END;
$$;
