begin;

-- Existing Lovable tables remain the source of truth. No historical counts
-- are reset: older events have no evidence from which to infer watched time.
-- Drop our column-specific guard first so reapplying this migration can widen
-- the type safely; the transaction recreates the guard before commit.
drop trigger if exists trg_guard_server_video_views on public.social_videos;
alter table public.social_videos alter column views_count type bigint;
alter table public.video_view_events
  add column if not exists impression_id uuid,
  add column if not exists source text not null default 'feed',
  add column if not exists viewer_key text,
  add column if not exists watch_time_ms bigint,
  add column if not exists qualified_at timestamptz;
create unique index if not exists uq_video_view_impression
  on public.video_view_events(video_id, impression_id) where impression_id is not null;
create index if not exists idx_qualified_view_actor_time
  on public.video_view_events(viewer_key, qualified_at desc) where qualified_at is not null;

create schema if not exists private;
create table if not exists private.video_view_guests (
  token_hash text primary key,
  viewer_id uuid not null default gen_random_uuid(),
  expires_at timestamptz not null default (clock_timestamp() + interval '30 days')
);
create table if not exists private.video_view_attempts (
  token uuid primary key default gen_random_uuid(),
  video_id uuid not null references public.social_videos(id) on delete cascade,
  viewer_key text not null,
  user_id uuid,
  impression_id uuid not null,
  source text not null default 'feed',
  started_at timestamptz not null default clock_timestamp(),
  counted boolean not null default false,
  unique (viewer_key, video_id, impression_id)
);
create index if not exists idx_view_attempt_actor_time
  on private.video_view_attempts(viewer_key, started_at desc);
create table if not exists private.video_view_cooldowns (
  viewer_key text not null,
  video_id uuid not null references public.social_videos(id) on delete cascade,
  counted_at timestamptz not null,
  primary key (viewer_key, video_id)
);
alter table private.video_view_guests enable row level security;
alter table private.video_view_attempts enable row level security;
alter table private.video_view_cooldowns enable row level security;
revoke all on private.video_view_guests, private.video_view_attempts, private.video_view_cooldowns
  from public, anon, authenticated;

-- No front-end INSERT/PATCH/DELETE is an acceptable proof of a view.
revoke insert, update, delete on public.video_view_events from public, anon, authenticated;
drop policy if exists "Anyone can insert view events" on public.video_view_events;
drop policy if exists "Authenticated or anonymous views" on public.video_view_events;

-- Older admin helpers can write an arbitrary public view count as definer.
-- Remove these client entry points as well; trusted database maintenance is
-- still possible, but an APK/browser cannot bypass qualification through RPC.
do $$
declare signature text;
begin
  foreach signature in array array[
    'public.admin_set_video_metrics(uuid,integer,integer,integer)',
    'public.admin_set_video_metrics_full(uuid,integer,integer,integer,integer,integer)',
    'public.set_video_metric_goal(uuid,integer,integer,integer,integer)',
    'public.tick_video_auto_metrics()'
  ] loop
    if to_regprocedure(signature) is not null then
      execute format('revoke execute on function %s from public, anon, authenticated',signature);
    end if;
  end loop;
end;
$$;

-- Table-level UPDATE privileges for creators are retained; only views_count
-- is server-managed. An invoker trigger sees the caller's database role, while
-- the trusted counter trigger runs as its security-definer owner.
create or replace function public.guard_server_video_views()
returns trigger language plpgsql set search_path = '' as $$
begin
  if current_user in ('anon','authenticated','authenticator') then
    if (tg_op = 'INSERT' and coalesce(new.views_count,0) <> 0)
       or (tg_op = 'UPDATE' and new.views_count is distinct from old.views_count) then
      raise exception 'views_count is server-managed' using errcode = '42501';
    end if;
  end if;
  return new;
end;
$$;
revoke all on function public.guard_server_video_views() from public, anon, authenticated;
drop trigger if exists trg_guard_server_video_views on public.social_videos;
create trigger trg_guard_server_video_views before insert or update of views_count
  on public.social_videos for each row execute function public.guard_server_video_views();

create or replace function public.sync_qualified_video_views()
returns trigger language plpgsql security definer set search_path = '' as $$
declare target uuid; delta integer;
begin
  if tg_op = 'DELETE' then
    if old.qualified_at is null then return old; end if;
    target := old.video_id; delta := -1;
  else
    if new.qualified_at is null then return new; end if;
    target := new.video_id; delta := 1;
  end if;
  -- UPDATE holds the row lock, so parallel viewers cannot lose increments.
  update public.social_videos set views_count = greatest(coalesce(views_count,0) + delta,0),
    updated_at = clock_timestamp() where id = target;
  if tg_op = 'DELETE' then return old; end if;
  return new;
end;
$$;
revoke all on function public.sync_qualified_video_views() from public, anon, authenticated;
drop trigger if exists trg_sync_video_views_count on public.video_view_events;
drop trigger if exists trg_sync_video_views_incremental on public.video_view_events;
drop trigger if exists trg_sync_qualified_video_views on public.video_view_events;
create trigger trg_sync_qualified_video_views after insert or delete on public.video_view_events
  for each row execute function public.sync_qualified_video_views();

-- Retire the old single-step endpoint, including callers with older APKs.
create or replace function public.record_video_view(_video_id uuid, _impression_id uuid, _source text default 'feed')
returns boolean language sql set search_path = '' as $$ select false; $$;
revoke all on function public.record_video_view(uuid,uuid,text) from public;
grant execute on function public.record_video_view(uuid,uuid,text) to anon, authenticated;

create or replace function public.begin_qualified_video_view(
  _video_id uuid, _impression_id uuid, _viewer_token text default null, _source text default 'feed'
)
returns jsonb language plpgsql security definer set search_path = '' as $$
declare
  actor uuid := auth.uid(); guest_id uuid; actor_key text;
  issued_guest text; token_hash text; attempt private.video_view_attempts%rowtype;
  last_count timestamptz; total bigint; current_time_at timestamptz := clock_timestamp();
begin
  select views_count into total from public.social_videos where id = _video_id and is_active;
  if not found or _impression_id is null then
    return jsonb_build_object('ok',false,'reason','unavailable');
  end if;
  if actor is not null then
    actor_key := 'u:' || actor::text;
  else
    if nullif(_viewer_token,'') is null then
      issued_guest := replace(gen_random_uuid()::text || gen_random_uuid()::text,'-','');
      token_hash := encode(sha256(convert_to(issued_guest,'UTF8')),'hex');
      insert into private.video_view_guests(token_hash) values(token_hash) returning viewer_id into guest_id;
    else
      if length(_viewer_token) <> 64 then return jsonb_build_object('ok',false,'reason','invalid_guest'); end if;
      select viewer_id into guest_id from private.video_view_guests g
        where g.token_hash = encode(sha256(convert_to(_viewer_token,'UTF8')),'hex')
          and g.expires_at > current_time_at;
      if not found then return jsonb_build_object('ok',false,'reason','invalid_guest'); end if;
    end if;
    actor_key := 'g:' || guest_id::text;
  end if;
  -- Serialize this viewer across devices, tokens, videos and concurrent retries.
  perform pg_advisory_xact_lock(hashtextextended(actor_key,801));
  select * into attempt from private.video_view_attempts a
    where a.viewer_key = actor_key and a.video_id = _video_id and a.impression_id = _impression_id;
  if found then
    return jsonb_build_object('ok',true,'view_token',attempt.token,'viewer_token',issued_guest,'views_count',total);
  end if;
  select counted_at into last_count from private.video_view_cooldowns
    where viewer_key = actor_key and video_id = _video_id;
  if last_count > current_time_at - interval '45 minutes' then
    return jsonb_build_object('ok',true,'reason','cooldown','viewer_token',issued_guest,'views_count',total);
  end if;
  if (select count(*) from private.video_view_attempts where viewer_key = actor_key
      and started_at > current_time_at - interval '1 minute') >= 60 then
    return jsonb_build_object('ok',false,'reason','rate_limit','retry_after_ms',60000,
      'viewer_token',issued_guest,'views_count',total);
  end if;
  insert into private.video_view_attempts(video_id, viewer_key, user_id, impression_id, source)
    values(_video_id,actor_key,actor,_impression_id,left(coalesce(nullif(trim(_source),''),'feed'),32))
    returning * into attempt;
  return jsonb_build_object('ok',true,'view_token',attempt.token,'viewer_token',issued_guest,'views_count',total);
end;
$$;

create or replace function public.confirm_qualified_video_view(
  _view_token uuid, _watch_time_ms bigint, _viewer_token text default null
)
returns jsonb language plpgsql security definer set search_path = '' as $$
declare
  actor uuid := auth.uid(); guest_id uuid; actor_key text;
  attempt private.video_view_attempts%rowtype; last_count timestamptz;
  total bigint; elapsed_ms bigint; inserted_rows integer;
  current_time_at timestamptz := clock_timestamp();
begin
  if actor is not null then actor_key := 'u:' || actor::text;
  else
    if _viewer_token is null or length(_viewer_token) <> 64 then
      return jsonb_build_object('ok',false,'reason','invalid_guest');
    end if;
    select viewer_id into guest_id from private.video_view_guests g
      where g.token_hash = encode(sha256(convert_to(_viewer_token,'UTF8')),'hex')
        and g.expires_at > current_time_at;
    if not found then return jsonb_build_object('ok',false,'reason','invalid_guest'); end if;
    actor_key := 'g:' || guest_id::text;
  end if;
  perform pg_advisory_xact_lock(hashtextextended(actor_key,801));
  select * into attempt from private.video_view_attempts a
    where a.token = _view_token and a.viewer_key = actor_key for update;
  if not found then return jsonb_build_object('ok',false,'reason','invalid_token'); end if;
  select views_count into total from public.social_videos where id = attempt.video_id and is_active;
  if not found then return jsonb_build_object('ok',false,'reason','unavailable'); end if;
  if attempt.counted then return jsonb_build_object('ok',true,'counted',false,'reason','duplicate','views_count',total); end if;
  elapsed_ms := floor(extract(epoch from (current_time_at - attempt.started_at)) * 1000)::bigint;
  if elapsed_ms > 600000 then return jsonb_build_object('ok',false,'reason','expired','views_count',total); end if;
  if coalesce(_watch_time_ms,0) < 3000 then
    return jsonb_build_object('ok',false,'reason','insufficient_play','views_count',total);
  end if;
  if elapsed_ms < 3000 then
    return jsonb_build_object('ok',false,'reason','too_early','retry_after_ms',3000-elapsed_ms,'views_count',total);
  end if;
  if _watch_time_ms > elapsed_ms + 500 then
    return jsonb_build_object('ok',false,'reason','invalid_time','views_count',total);
  end if;
  select counted_at into last_count from private.video_view_cooldowns
    where viewer_key = actor_key and video_id = attempt.video_id;
  if last_count > current_time_at - interval '45 minutes' then
    return jsonb_build_object('ok',true,'counted',false,'reason','cooldown','views_count',total);
  end if;
  if (select count(*) from public.video_view_events where viewer_key = actor_key
      and qualified_at > current_time_at - interval '1 minute') >= 20 then
    return jsonb_build_object('ok',false,'reason','rate_limit','views_count',total);
  end if;
  insert into public.video_view_events(video_id,user_id,impression_id,source,viewer_key,watch_time_ms,qualified_at)
    values(attempt.video_id,actor,attempt.impression_id,attempt.source,actor_key,_watch_time_ms,current_time_at)
    on conflict(video_id,impression_id) where impression_id is not null do nothing;
  get diagnostics inserted_rows = row_count;
  if inserted_rows = 1 then
    insert into private.video_view_cooldowns(viewer_key,video_id,counted_at)
      values(actor_key,attempt.video_id,current_time_at)
      on conflict(viewer_key,video_id) do update set counted_at = excluded.counted_at;
  end if;
  update private.video_view_attempts set counted = true where token = attempt.token;
  select views_count into total from public.social_videos where id = attempt.video_id;
  return jsonb_build_object('ok',true,'counted',inserted_rows = 1,
    'reason',case when inserted_rows = 1 then 'counted' else 'duplicate' end,'views_count',total);
end;
$$;

revoke all on function public.begin_qualified_video_view(uuid,uuid,text,text) from public;
revoke all on function public.confirm_qualified_video_view(uuid,bigint,text) from public;
grant execute on function public.begin_qualified_video_view(uuid,uuid,text,text) to anon, authenticated;
grant execute on function public.confirm_qualified_video_view(uuid,bigint,text) to anon, authenticated;
comment on function public.confirm_qualified_video_view(uuid,bigint,text) is
  '3s visible playback; server-issued timed challenge; verified JWT or opaque guest identity; 45min cooldown; atomic increment.';
notify pgrst,'reload schema';
commit;
