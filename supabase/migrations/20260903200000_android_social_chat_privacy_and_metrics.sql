begin;

-- Keep the counters on social_videos derived from the real interaction rows.
create or replace function public.sync_video_likes_count()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare target_video uuid;
begin
  target_video := case when tg_op = 'DELETE' then old.video_id else new.video_id end;
  update public.social_videos
     set likes_count = (
       select count(*)::integer from public.video_likes where video_id = target_video
     ),
     updated_at = now()
   where id = target_video;
  if tg_op = 'DELETE' then return old; end if;
  return new;
end;
$$;

create or replace function public.sync_video_comments_count()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare target_video uuid;
begin
  target_video := case when tg_op = 'DELETE' then old.video_id else new.video_id end;
  update public.social_videos
     set comments_count = (
       select count(*)::integer from public.video_comments where video_id = target_video
     ),
     updated_at = now()
   where id = target_video;
  if tg_op = 'DELETE' then return old; end if;
  return new;
end;
$$;

create or replace function public.sync_video_views_count()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare target_video uuid;
begin
  target_video := case when tg_op = 'DELETE' then old.video_id else new.video_id end;
  update public.social_videos
     set views_count = (
       select count(*)::integer from public.video_view_events where video_id = target_video
     ),
     updated_at = now()
   where id = target_video;
  if tg_op = 'DELETE' then return old; end if;
  return new;
end;
$$;

create or replace function public.sync_video_shares_count()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare target_video uuid;
begin
  target_video := case when tg_op = 'DELETE' then old.video_id else new.video_id end;
  update public.social_videos
     set shares_count = (
       select count(*)::integer from public.video_shares where video_id = target_video
     ),
     updated_at = now()
   where id = target_video;
  if tg_op = 'DELETE' then return old; end if;
  return new;
end;
$$;

drop trigger if exists trg_video_likes_count on public.video_likes;
drop trigger if exists trg_sync_video_likes_count on public.video_likes;
create trigger trg_sync_video_likes_count
after insert or delete on public.video_likes
for each row execute function public.sync_video_likes_count();

drop trigger if exists trg_video_comments_count on public.video_comments;
drop trigger if exists trg_sync_video_comments_count on public.video_comments;
create trigger trg_sync_video_comments_count
after insert or delete on public.video_comments
for each row execute function public.sync_video_comments_count();

drop trigger if exists trg_sync_video_views_count on public.video_view_events;
create trigger trg_sync_video_views_count
after insert or delete on public.video_view_events
for each row execute function public.sync_video_views_count();

drop trigger if exists trg_sync_video_shares_count on public.video_shares;
create trigger trg_sync_video_shares_count
after insert or delete on public.video_shares
for each row execute function public.sync_video_shares_count();

-- A guest can share a public video. Authenticated rows remain protected by the
-- existing policy that requires user_id = auth.uid().
grant insert on public.video_shares to anon;
drop policy if exists "Anonymous can insert shares" on public.video_shares;
create policy "Anonymous can insert shares"
on public.video_shares
for insert to anon
with check (user_id is null);

-- Rebuild legacy counters once so the visible values match the event tables.
update public.social_videos video
set likes_count = (
      select count(*)::integer from public.video_likes where video_id = video.id
    ),
    comments_count = (
      select count(*)::integer from public.video_comments where video_id = video.id
    ),
    views_count = (
      select count(*)::integer from public.video_view_events where video_id = video.id
    ),
    shares_count = (
      select count(*)::integer from public.video_shares where video_id = video.id
    ),
    updated_at = now();

-- Reaffirm the existing TikTok-style owner/reply notifications.
drop trigger if exists trg_notify_on_video_like on public.video_likes;
create trigger trg_notify_on_video_like
after insert on public.video_likes
for each row execute function public.notify_on_video_like();

drop trigger if exists trg_notify_on_video_comment on public.video_comments;
create trigger trg_notify_on_video_comment
after insert on public.video_comments
for each row execute function public.notify_on_video_comment();

-- Notify the owner when the native app or site records a share.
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
end;
$$;

drop trigger if exists trg_notify_on_video_share on public.video_shares;
create trigger trg_notify_on_video_share
after insert on public.video_shares
for each row execute function public.notify_on_video_share();

commit;
