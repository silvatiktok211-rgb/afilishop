begin;

-- Product funnel: count one real view/click per browser, product and day.
alter table public.product_views
  alter column user_id drop not null,
  add column if not exists visitor_key text,
  add column if not exists viewed_day date not null default current_date;

create unique index if not exists product_views_visitor_day_uidx
  on public.product_views (product_id, visitor_key, viewed_day);

alter table public.product_clicks
  add column if not exists visitor_key text,
  add column if not exists clicked_day date not null default current_date;

create unique index if not exists product_clicks_visitor_day_uidx
  on public.product_clicks (product_id, visitor_key, clicked_day);

-- Artificial metric goals are retained only as audit history and can no longer run.
update public.video_metric_goals set is_active = false where is_active = true;

create or replace function public.tick_video_auto_metrics()
returns integer
language sql
security definer
set search_path = public
as $$
  select 0;
$$;

revoke execute on function public.set_video_metric_goal(uuid, integer, integer, integer, integer)
  from anon, authenticated;
revoke execute on function public.admin_set_video_metrics(uuid, integer, integer, integer)
  from anon, authenticated;

-- Rebuild every public counter from recorded events.
update public.social_videos video
set
  views_count = (
    select count(*)::integer
    from public.video_view_events event
    where event.video_id = video.id
  ),
  likes_count = (
    select count(*)::integer
    from public.video_likes like_event
    where like_event.video_id = video.id
  ),
  comments_count = (
    select count(*)::integer
    from public.video_comments comment_event
    where comment_event.video_id = video.id
  ),
  shares_count = (
    select count(*)::integer
    from public.video_shares share_event
    where share_event.video_id = video.id
  ),
  updated_at = now();

commit;
