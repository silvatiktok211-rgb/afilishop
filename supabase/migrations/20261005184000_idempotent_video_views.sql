begin;

-- Public view = a real playback impression. Retries for the same impression are
-- idempotent and automatic loops do not create additional rows.
alter table if exists public.video_view_events
  add column if not exists impression_id uuid,
  add column if not exists source text not null default 'feed';

create unique index if not exists uq_video_view_impression
  on public.video_view_events(video_id, impression_id)
  where impression_id is not null;

-- Reconcile once before switching the hot path from COUNT(*) per event to an
-- O(1) serialized increment/decrement.
update public.social_videos video
set views_count = (
  select count(*)::integer
  from public.video_view_events event
  where event.video_id = video.id
),
updated_at = now();

create or replace function public.sync_video_view_count_incremental()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  target_video_id uuid;
  delta integer;
begin
  target_video_id := case when tg_op = 'DELETE' then old.video_id else new.video_id end;
  delta := case when tg_op = 'DELETE' then -1 else 1 end;

  perform 1
  from public.social_videos
  where id = target_video_id
  for no key update;

  if not found then
    if tg_op = 'DELETE' then return old; end if;
    return new;
  end if;

  update public.social_videos
     set views_count = greatest(coalesce(views_count, 0) + delta, 0),
         updated_at = now()
   where id = target_video_id;

  if tg_op = 'DELETE' then return old; end if;
  return new;
end;
$$;

revoke all on function public.sync_video_view_count_incremental()
  from public, anon, authenticated;

drop trigger if exists trg_sync_video_views_count on public.video_view_events;
drop trigger if exists trg_sync_video_views_incremental on public.video_view_events;
create trigger trg_sync_video_views_incremental
after insert or delete on public.video_view_events
for each row execute function public.sync_video_view_count_incremental();

create or replace function public.record_video_view(
  _video_id uuid,
  _impression_id uuid,
  _source text default 'feed'
)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare
  viewer uuid := auth.uid();
begin
  if _video_id is null or _impression_id is null then return false; end if;

  if not exists (
    select 1
    from public.social_videos
    where id = _video_id and is_active = true
  ) then
    return false;
  end if;

  insert into public.video_view_events(
    video_id, user_id, impression_id, source
  ) values (
    _video_id,
    viewer,
    _impression_id,
    left(coalesce(nullif(btrim(_source), ''), 'feed'), 32)
  )
  on conflict (video_id, impression_id)
    where impression_id is not null
  do nothing;

  return true;
end;
$$;

revoke all on function public.record_video_view(uuid,uuid,text) from public;
grant execute on function public.record_video_view(uuid,uuid,text)
  to anon, authenticated, service_role;

notify pgrst, 'reload schema';

commit;
