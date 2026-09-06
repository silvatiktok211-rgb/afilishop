-- Engagement is primary data. A notification side-effect must never roll back
-- a like, unlike, comment, save or share performed by the user.

begin;

create table if not exists public.social_notification_failures (
  id bigint generated always as identity primary key,
  event_name text not null,
  record_id uuid not null,
  actor_id uuid,
  error_detail text not null,
  failed_at timestamptz not null default now(),
  resolved_at timestamptz
);

create index if not exists social_notification_failures_pending_idx
  on public.social_notification_failures(failed_at)
  where resolved_at is null;

alter table public.social_notification_failures enable row level security;
revoke all on table public.social_notification_failures from public, anon, authenticated;
grant select, insert, update, delete on table public.social_notification_failures to service_role;

create or replace function public.queue_video_like_notification()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  target_owner uuid;
  actor_id uuid := new.user_id;
begin
  select user_id into target_owner
    from public.social_videos
   where id = new.video_id;

  if target_owner is null or target_owner = actor_id then
    return new;
  end if;

  insert into public.video_like_notification_batches (
    owner_id,
    video_id,
    actor_ids,
    like_count,
    first_event_at,
    last_event_at,
    process_after
  ) values (
    target_owner,
    new.video_id,
    array[actor_id],
    1,
    now(),
    now(),
    now() + interval '5 minutes'
  )
  on conflict (owner_id, video_id) where processed_at is null
  do update set
    actor_ids = case
      when actor_id = any(public.video_like_notification_batches.actor_ids)
        then public.video_like_notification_batches.actor_ids
      else public.video_like_notification_batches.actor_ids || actor_id
    end,
    like_count = cardinality(
      case
        when actor_id = any(public.video_like_notification_batches.actor_ids)
          then public.video_like_notification_batches.actor_ids
        else public.video_like_notification_batches.actor_ids || actor_id
      end
    ),
    last_event_at = now(),
    process_after = case
      when cardinality(
        case
          when actor_id = any(public.video_like_notification_batches.actor_ids)
            then public.video_like_notification_batches.actor_ids
          else public.video_like_notification_batches.actor_ids || actor_id
        end
      ) >= 50 then now()
      else public.video_like_notification_batches.process_after
    end;
  return new;
exception
  when others then
    begin
      insert into public.social_notification_failures (
        event_name, record_id, actor_id, error_detail
      ) values (
        'video_like_insert', new.video_id, new.user_id, left(sqlerrm, 1000)
      );
    exception
      when others then null;
    end;
    return new;
end;
$$;

create or replace function public.dequeue_video_like_notification()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  batch_id uuid;
  remaining_actors uuid[];
begin
  select id, array_remove(actor_ids, old.user_id)
    into batch_id, remaining_actors
    from public.video_like_notification_batches
   where video_id = old.video_id
     and processed_at is null
   for update;

  if batch_id is null then
    return old;
  end if;

  if cardinality(remaining_actors) = 0 then
    delete from public.video_like_notification_batches where id = batch_id;
  else
    update public.video_like_notification_batches
       set actor_ids = remaining_actors,
           like_count = cardinality(remaining_actors),
           last_event_at = now()
     where id = batch_id;
  end if;
  return old;
exception
  when others then
    begin
      insert into public.social_notification_failures (
        event_name, record_id, actor_id, error_detail
      ) values (
        'video_like_delete', old.video_id, old.user_id, left(sqlerrm, 1000)
      );
    exception
      when others then null;
    end;
    return old;
end;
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
  return new;
exception
  when others then
    begin
      insert into public.social_notification_failures (
        event_name, record_id, actor_id, error_detail
      ) values (
        'video_comment_insert', new.video_id, new.user_id, left(sqlerrm, 1000)
      );
    exception
      when others then null;
    end;
    return new;
end;
$$;

create or replace function public.notify_on_video_share()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  owner_id uuid;
  actor_name text := 'Alguém';
begin
  select user_id into owner_id
    from public.social_videos
   where id = new.video_id;

  if owner_id is null or owner_id is not distinct from new.user_id then
    return new;
  end if;

  if new.user_id is not null then
    select coalesce(nullif(btrim(display_name), ''), 'Alguém')
      into actor_name
      from public.profiles
     where id = new.user_id;
    actor_name := coalesce(actor_name, 'Alguém');
  end if;

  perform public.upsert_social_notification(
    owner_id,
    'video_share:actor:' || coalesce(new.user_id::text, 'anonymous') ||
      ':video:' || new.video_id::text,
    'video_share'::public.notification_type,
    new.user_id,
    actor_name || ' compartilhou seu vídeo',
    actor_name || ' compartilhou seu vídeo {count} vezes',
    'Toque para abrir o vídeo compartilhado.',
    '/videos?v=' || new.video_id::text
  );
  return new;
exception
  when others then
    begin
      insert into public.social_notification_failures (
        event_name, record_id, actor_id, error_detail
      ) values (
        'video_share_insert', new.video_id, new.user_id, left(sqlerrm, 1000)
      );
    exception
      when others then null;
    end;
    return new;
end;
$$;

revoke all on function public.queue_video_like_notification() from public;
revoke all on function public.dequeue_video_like_notification() from public;
revoke all on function public.notify_on_video_comment() from public;
revoke all on function public.notify_on_video_share() from public;

drop trigger if exists trg_notify_on_video_like on public.video_likes;
drop trigger if exists trg_queue_video_like_notification on public.video_likes;
create trigger trg_queue_video_like_notification
after insert on public.video_likes
for each row execute function public.queue_video_like_notification();

drop trigger if exists trg_dequeue_video_like_notification on public.video_likes;
create trigger trg_dequeue_video_like_notification
after delete on public.video_likes
for each row execute function public.dequeue_video_like_notification();

drop trigger if exists trg_notify_on_video_comment on public.video_comments;
create trigger trg_notify_on_video_comment
after insert on public.video_comments
for each row execute function public.notify_on_video_comment();

drop trigger if exists trg_notify_on_video_share on public.video_shares;
create trigger trg_notify_on_video_share
after insert on public.video_shares
for each row execute function public.notify_on_video_share();

commit;
