begin;

-- Make public counters authoritative: every write recalculates from the event table
-- instead of trusting a fragile increment/decrement sequence.
create or replace function public.sync_social_video_engagement_count()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  target_video_id uuid;
begin
  target_video_id := case when tg_op = 'DELETE' then old.video_id else new.video_id end;

  case tg_table_name
    when 'video_likes' then
      update public.social_videos video
         set likes_count = (
               select count(*)::integer
                 from public.video_likes event
                where event.video_id = target_video_id
             ),
             updated_at = now()
       where video.id = target_video_id;
    when 'video_comments' then
      update public.social_videos video
         set comments_count = (
               select count(*)::integer
                 from public.video_comments event
                where event.video_id = target_video_id
             ),
             updated_at = now()
       where video.id = target_video_id;
    when 'video_saves' then
      update public.social_videos video
         set saves_count = (
               select count(*)::integer
                 from public.video_saves event
                where event.video_id = target_video_id
             ),
             updated_at = now()
       where video.id = target_video_id;
    when 'video_shares' then
      update public.social_videos video
         set shares_count = (
               select count(*)::integer
                 from public.video_shares event
                where event.video_id = target_video_id
             ),
             updated_at = now()
       where video.id = target_video_id;
    when 'video_view_events' then
      update public.social_videos video
         set views_count = (
               select count(*)::integer
                 from public.video_view_events event
                where event.video_id = target_video_id
             ),
             updated_at = now()
       where video.id = target_video_id;
    else
      raise exception 'Unsupported engagement table: %', tg_table_name;
  end case;

  if tg_op = 'DELETE' then
    return old;
  end if;
  return new;
end;
$$;

revoke all on function public.sync_social_video_engagement_count()
  from public, anon, authenticated;

drop trigger if exists trg_video_likes_count on public.video_likes;
drop trigger if exists trg_video_comments_count on public.video_comments;
drop trigger if exists trg_video_saves_count on public.video_saves;
drop trigger if exists trg_sync_video_likes_count on public.video_likes;
drop trigger if exists trg_sync_video_comments_count on public.video_comments;
drop trigger if exists trg_sync_video_saves_count on public.video_saves;
drop trigger if exists trg_sync_video_shares_count on public.video_shares;
drop trigger if exists trg_sync_video_views_count on public.video_view_events;

create trigger trg_sync_video_likes_count
after insert or delete on public.video_likes
for each row execute function public.sync_social_video_engagement_count();

create trigger trg_sync_video_comments_count
after insert or delete on public.video_comments
for each row execute function public.sync_social_video_engagement_count();

create trigger trg_sync_video_saves_count
after insert or delete on public.video_saves
for each row execute function public.sync_social_video_engagement_count();

create trigger trg_sync_video_shares_count
after insert or delete on public.video_shares
for each row execute function public.sync_social_video_engagement_count();

create trigger trg_sync_video_views_count
after insert or delete on public.video_view_events
for each row execute function public.sync_social_video_engagement_count();

-- A notification must never roll back the engagement that caused it.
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

create or replace function public.notify_on_video_comment()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  owner_id uuid;
  parent_author uuid;
  who_name text;
  preview text;
begin
  select user_id into owner_id
    from public.social_videos
   where id = new.video_id;

  select coalesce(nullif(trim(display_name), ''), 'Alguém')
    into who_name
    from public.profiles
   where id = new.user_id;
  who_name := coalesce(who_name, 'Alguém');
  preview := left(coalesce(new.content, ''), 80);

  if new.parent_id is not null then
    select user_id into parent_author
      from public.video_comments
     where id = new.parent_id;

    if parent_author is not null and parent_author <> new.user_id then
      perform public.upsert_social_notification(
        parent_author,
        'video_reply:actor:' || new.user_id::text || ':parent:' || new.parent_id::text,
        'video_reply'::public.notification_type,
        new.user_id,
        who_name || ' respondeu ao seu comentário',
        who_name || ' respondeu {count} vezes ao seu comentário',
        preview,
        '/videos?v=' || new.video_id::text
      );
    end if;
  end if;

  if owner_id is not null
     and owner_id <> new.user_id
     and (
       new.parent_id is null
       or owner_id <> coalesce(parent_author, '00000000-0000-0000-0000-000000000000'::uuid)
     )
  then
    perform public.upsert_social_notification(
      owner_id,
      'video_comment:actor:' || new.user_id::text || ':video:' || new.video_id::text,
      'video_comment'::public.notification_type,
      new.user_id,
      who_name || ' comentou no seu vídeo',
      who_name || ' comentou {count} vezes no seu vídeo',
      preview,
      '/videos?v=' || new.video_id::text
    );
  end if;
  return new;
exception when others then
  raise warning 'Video-comment notification skipped: %', sqlerrm;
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
  sharer_name text;
begin
  if new.user_id is null then return new; end if;
  select user_id into owner_id from public.social_videos where id = new.video_id;
  if owner_id is null or owner_id = new.user_id then return new; end if;
  select coalesce(nullif(trim(display_name), ''), 'Alguém')
    into sharer_name from public.profiles where id = new.user_id;
  sharer_name := coalesce(sharer_name, 'Alguém');

  perform public.upsert_social_notification(
    owner_id,
    'video_share:actor:' || new.user_id::text,
    'video_share'::public.notification_type,
    new.user_id,
    sharer_name || ' compartilhou seu vídeo',
    sharer_name || ' compartilhou {count} dos seus vídeos',
    'Toque para ver o vídeo compartilhado.',
    '/videos?v=' || new.video_id::text
  );
  return new;
exception when others then
  raise warning 'Video-share notification skipped: %', sqlerrm;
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

-- Repair any drift left by old incremental triggers.
update public.social_videos video
set views_count = (
      select count(*)::integer
        from public.video_view_events event
       where event.video_id = video.id
    ),
    likes_count = (
      select count(*)::integer
        from public.video_likes event
       where event.video_id = video.id
    ),
    comments_count = (
      select count(*)::integer
        from public.video_comments event
       where event.video_id = video.id
    ),
    shares_count = (
      select count(*)::integer
        from public.video_shares event
       where event.video_id = video.id
    ),
    saves_count = (
      select count(*)::integer
        from public.video_saves event
       where event.video_id = video.id
    ),
    updated_at = now();

notify pgrst, 'reload schema';

commit;
