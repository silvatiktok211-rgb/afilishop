begin;

-- The canonical notifications table tracks unread state only through read_at.
-- The old helper referenced is_read/read, so likes on another creator's video
-- rolled back with SQLSTATE 42703 while self-likes skipped the notification.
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
           read_at = NULL
     WHERE id = existing_id;
  ELSE
    INSERT INTO public.notifications (
      user_id, type, title, body, link, group_key, count, actor_id,
      read_at, created_at
    ) VALUES (
      _user_id, _type, _singular_title, _body, _link, _group_key, 1,
      _actor_id, NULL, now()
    );
  END IF;
END;
$$;


-- Keep engagement durable if a downstream notification cannot be delivered.
create or replace function public.notify_on_video_like()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  owner_id uuid;
  liker_name text;
begin
  select user_id into owner_id
    from public.social_videos
   where id = new.video_id;

  if owner_id is null or owner_id = new.user_id then return new; end if;

  select coalesce(nullif(trim(display_name), ''), 'Alguém')
    into liker_name
    from public.profiles
   where id = new.user_id;
  liker_name := coalesce(liker_name, 'Alguém');

  perform public.upsert_social_notification(
    owner_id,
    'video_like:actor:' || new.user_id::text,
    'video_like'::public.notification_type,
    new.user_id,
    liker_name || ' curtiu seu vídeo',
    liker_name || ' curtiu {count} dos seus vídeos',
    'Toque para ver a curtida mais recente.',
    '/videos?v=' || new.video_id::text
  );
  return new;
exception when others then
  raise warning 'Video-like notification skipped: %', sqlerrm;
  return new;
end;
$$;


create or replace function public.notify_on_video_save()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  owner_id uuid;
  saver_name text;
begin
  select user_id into owner_id from public.social_videos where id = new.video_id;
  if owner_id is null or owner_id = new.user_id then return new; end if;
  select coalesce(nullif(trim(display_name), ''), 'Alguém')
    into saver_name from public.profiles where id = new.user_id;
  saver_name := coalesce(saver_name, 'Alguém');

  perform public.upsert_social_notification(
    owner_id,
    'video_save:actor:' || new.user_id::text,
    'video_save'::public.notification_type,
    new.user_id,
    saver_name || ' salvou seu vídeo',
    saver_name || ' salvou {count} dos seus vídeos',
    'Toque para ver o vídeo salvo.',
    '/videos?v=' || new.video_id::text
  );
  return new;
exception when others then
  raise warning 'Video-save notification skipped: %', sqlerrm;
  return new;
end;
$$;

notify pgrst, 'reload schema';
commit;

