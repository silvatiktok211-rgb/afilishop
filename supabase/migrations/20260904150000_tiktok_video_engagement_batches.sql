begin;

-- Saves are public engagement, while only the signed-in owner may create/remove
-- their own row. The relationship rows remain the canonical source of truth.
create table if not exists public.video_saves (
  video_id uuid not null references public.social_videos(id) on delete cascade,
  user_id uuid not null references public.profiles(id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (video_id, user_id)
);

alter table public.social_videos
  add column if not exists saves_count integer not null default 0;

grant select on public.video_saves to anon, authenticated;
grant insert, delete on public.video_saves to authenticated;
alter table public.video_saves enable row level security;

drop policy if exists "Video saves public read" on public.video_saves;
create policy "Video saves public read"
on public.video_saves for select to anon, authenticated
using (true);

drop policy if exists "Users save videos" on public.video_saves;
create policy "Users save videos"
on public.video_saves for insert to authenticated
with check (auth.uid() = user_id);

drop policy if exists "Users remove own video saves" on public.video_saves;
create policy "Users remove own video saves"
on public.video_saves for delete to authenticated
using (auth.uid() = user_id);

-- Reassert public like/comment permissions so every authenticated client reads
-- the same rows and therefore renders the same totals.
grant select on public.video_likes to anon, authenticated;
grant insert, delete on public.video_likes to authenticated;
grant select on public.video_comments to anon, authenticated;
grant insert, delete on public.video_comments to authenticated;

alter table public.video_likes enable row level security;
alter table public.video_comments enable row level security;

drop policy if exists "Likes public read" on public.video_likes;
create policy "Likes public read"
on public.video_likes for select to anon, authenticated
using (true);

drop policy if exists "Users like" on public.video_likes;
create policy "Users like"
on public.video_likes for insert to authenticated
with check (auth.uid() = user_id);

drop policy if exists "Users unlike" on public.video_likes;
create policy "Users unlike"
on public.video_likes for delete to authenticated
using (auth.uid() = user_id);

drop policy if exists "Comments public read" on public.video_comments;
create policy "Comments public read"
on public.video_comments for select to anon, authenticated
using (true);

drop policy if exists "Users create comments" on public.video_comments;
create policy "Users create comments"
on public.video_comments for insert to authenticated
with check (auth.uid() = user_id);

-- Exact counters are recalculated from public rows, never incremented blindly.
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

create or replace function public.sync_video_saves_count()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare target_video uuid;
begin
  target_video := case when tg_op = 'DELETE' then old.video_id else new.video_id end;
  update public.social_videos
     set saves_count = (
       select count(*)::integer from public.video_saves where video_id = target_video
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

drop trigger if exists trg_sync_video_saves_count on public.video_saves;
create trigger trg_sync_video_saves_count
after insert or delete on public.video_saves
for each row execute function public.sync_video_saves_count();

-- Ten-minute aggregation window. Reaching 50 distinct likes releases the batch
-- immediately. A private queue prevents one notification/push per like.
create table if not exists public.video_like_notification_batches (
  id uuid primary key default gen_random_uuid(),
  owner_id uuid not null references public.profiles(id) on delete cascade,
  video_id uuid not null references public.social_videos(id) on delete cascade,
  actor_ids uuid[] not null default '{}'::uuid[],
  like_count integer not null default 0 check (like_count >= 0),
  first_event_at timestamptz not null default now(),
  last_event_at timestamptz not null default now(),
  process_after timestamptz not null default (now() + interval '10 minutes'),
  processed_at timestamptz
);

create unique index if not exists video_like_batches_open_unique
  on public.video_like_notification_batches(owner_id, video_id)
  where processed_at is null;

create index if not exists video_like_batches_due_idx
  on public.video_like_notification_batches(process_after)
  where processed_at is null;

revoke all on public.video_like_notification_batches from anon, authenticated;

create or replace function public.queue_video_like_notification()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  target_owner uuid;
begin
  select user_id into target_owner
    from public.social_videos
   where id = new.video_id;

  if target_owner is null or target_owner = new.user_id then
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
    array[new.user_id],
    1,
    now(),
    now(),
    now() + interval '10 minutes'
  )
  on conflict (owner_id, video_id) where processed_at is null
  do update set
    actor_ids = case
      when new.user_id = any(public.video_like_notification_batches.actor_ids)
        then public.video_like_notification_batches.actor_ids
      else public.video_like_notification_batches.actor_ids || new.user_id
    end,
    like_count = cardinality(
      case
        when new.user_id = any(public.video_like_notification_batches.actor_ids)
          then public.video_like_notification_batches.actor_ids
        else public.video_like_notification_batches.actor_ids || new.user_id
      end
    ),
    last_event_at = now(),
    process_after = case
      when cardinality(
        case
          when new.user_id = any(public.video_like_notification_batches.actor_ids)
            then public.video_like_notification_batches.actor_ids
          else public.video_like_notification_batches.actor_ids || new.user_id
        end
      ) >= 50 then now()
      else public.video_like_notification_batches.process_after
    end;

  return new;
end;
$$;

-- Disable every legacy immediate-like trigger and install only the queue trigger.
drop trigger if exists trg_notify_on_video_like on public.video_likes;
drop trigger if exists trg_queue_video_like_notification on public.video_likes;
create trigger trg_queue_video_like_notification
after insert on public.video_likes
for each row execute function public.queue_video_like_notification();

create or replace function public.process_video_like_notification_batches(
  _limit integer default 100
)
returns integer
language plpgsql
security definer
set search_path = public
as $$
declare
  batch_row public.video_like_notification_batches%rowtype;
  actor_names text[];
  first_name text;
  second_name text;
  notification_title text;
  processed_count integer := 0;
begin
  for batch_row in
    select *
      from public.video_like_notification_batches
     where processed_at is null
       and process_after <= now()
     order by process_after
     limit greatest(1, least(coalesce(_limit, 100), 500))
     for update skip locked
  loop
    select array_agg(
      coalesce(nullif(trim(profile.display_name), ''), 'Alguém')
      order by actor_position.ordinality
    )
      into actor_names
      from unnest(batch_row.actor_ids) with ordinality
        as actor_position(actor_id, ordinality)
      left join public.profiles profile on profile.id = actor_position.actor_id;

    first_name := coalesce(actor_names[1], 'Alguém');
    second_name := coalesce(actor_names[2], 'Alguém');

    notification_title := case
      when batch_row.like_count = 1 then
        first_name || ' curtiu sua publicação.'
      when batch_row.like_count = 2 then
        first_name || ' e ' || second_name || ' curtiram sua publicação.'
      else
        first_name || ' e outras ' || (batch_row.like_count - 1)::text ||
        ' pessoas curtiram sua publicação.'
    end;

    insert into public.notifications (
      user_id,
      type,
      title,
      body,
      link,
      group_key,
      count,
      actor_id,
      is_read,
      read,
      created_at
    ) values (
      batch_row.owner_id,
      'video_like'::public.notification_type,
      notification_title,
      'Toque para abrir o vídeo.',
      '/videos?v=' || batch_row.video_id::text,
      'video_like_batch:' || batch_row.id::text,
      batch_row.like_count,
      batch_row.actor_ids[1],
      false,
      false,
      now()
    );

    update public.video_like_notification_batches
       set processed_at = now()
     where id = batch_row.id;

    processed_count := processed_count + 1;
  end loop;

  return processed_count;
end;
$$;

revoke all on function public.queue_video_like_notification() from public;
revoke all on function public.process_video_like_notification_batches(integer) from public;
grant execute on function public.process_video_like_notification_batches(integer) to service_role;

-- Rebuild all public totals now, including legacy rows.
update public.social_videos video
set likes_count = (
      select count(*)::integer from public.video_likes where video_id = video.id
    ),
    comments_count = (
      select count(*)::integer from public.video_comments where video_id = video.id
    ),
    saves_count = (
      select count(*)::integer from public.video_saves where video_id = video.id
    ),
    updated_at = now();

-- Supabase pg_cron processes due batches once per minute. A migration still
-- succeeds on projects where the extension is unavailable; the same function
-- may then be called by an Edge Function/service-role scheduler.
do $$
declare
  existing_job bigint;
begin
  begin
    create extension if not exists pg_cron with schema extensions;
  exception
    when insufficient_privilege or feature_not_supported then
      raise notice 'pg_cron unavailable; schedule process_video_like_notification_batches externally';
  end;

  if exists (select 1 from pg_namespace where nspname = 'cron') then
    for existing_job in
      select jobid from cron.job where jobname = 'process-video-like-notification-batches'
    loop
      perform cron.unschedule(existing_job);
    end loop;

    perform cron.schedule(
      'process-video-like-notification-batches',
      '* * * * *',
      'select public.process_video_like_notification_batches(100);'
    );
  end if;
exception
  when undefined_table or undefined_function or insufficient_privilege then
    raise notice 'Could not register pg_cron job; use an external service-role scheduler';
end;
$$;

notify pgrst, 'reload schema';

commit;
