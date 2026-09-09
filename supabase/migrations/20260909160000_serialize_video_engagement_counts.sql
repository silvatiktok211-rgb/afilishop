begin;

-- Briefly stop event writes while repairing counters; reads remain available.
-- Apply after 20260909123000_stabilize_video_engagement.sql.
lock table public.video_likes, public.video_comments, public.video_saves,
  public.video_shares, public.video_view_events in share mode;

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

  -- Lock before counting in a separate statement. A concurrent insert can have
  -- started before the previous transaction committed. NO KEY UPDATE remains
  -- compatible with the foreign key's KEY SHARE lock on this same video.
  -- https://www.postgresql.org/docs/current/explicit-locking.html
  perform 1 from public.social_videos
   where id = target_video_id
   for no key update;

  if not found then
    if tg_op = 'DELETE' then return old; end if;
    return new;
  end if;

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
