begin;

-- AfiliShop 1.4.24: social intelligence + 18+ safety foundation.
-- This migration is additive: it keeps existing videos/interactions and does not
-- expose age information through public profile surfaces.

alter table if exists public.social_videos
  add column if not exists category_id uuid,
  add column if not exists sound_id uuid;

-- Keep this migration safe even when the optional video_sounds SQL was not
-- applied yet. If the table is present, attach the FK without changing data.
do $$
begin
  if to_regclass('public.video_sounds') is not null
     and not exists (
       select 1 from pg_constraint
        where conrelid='public.social_videos'::regclass
          and conname='social_videos_sound_id_fkey'
     ) then
    alter table public.social_videos
      add constraint social_videos_sound_id_fkey
      foreign key(sound_id) references public.video_sounds(id) on delete set null;
  end if;
end $$;

create index if not exists idx_social_videos_category_created
  on public.social_videos(category_id, created_at desc)
  where category_id is not null and is_active = true;

alter table if exists public.video_view_events
  add column if not exists impression_id uuid,
  add column if not exists source text not null default 'feed';

create unique index if not exists uq_video_view_impression
  on public.video_view_events(video_id, impression_id)
  where impression_id is not null;

create index if not exists idx_video_view_events_user_created
  on public.video_view_events(user_id, created_at desc)
  where user_id is not null;

-- One compact row per real viewing impression. Public view counting remains in
-- video_view_events; this table stores quality signals and never increments the
-- public counter by itself.
create table if not exists public.video_engagement_sessions (
  id uuid primary key default gen_random_uuid(),
  video_id uuid not null references public.social_videos(id) on delete cascade,
  user_id uuid,
  impression_id uuid not null,
  watch_time_ms bigint not null default 0 check (watch_time_ms >= 0),
  video_duration_ms bigint not null default 0 check (video_duration_ms >= 0),
  completion_rate double precision not null default 0 check (completion_rate >= 0 and completion_rate <= 1),
  completed boolean not null default false,
  replay_count integer not null default 0 check (replay_count >= 0),
  quick_skip boolean not null default false,
  watched_2s boolean not null default false,
  watched_5s boolean not null default false,
  watched_10s boolean not null default false,
  affinity_applied boolean not null default false,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  unique(video_id, impression_id)
);

create index if not exists idx_video_engagement_sessions_video_created
  on public.video_engagement_sessions(video_id, created_at desc);
create index if not exists idx_video_engagement_sessions_user_created
  on public.video_engagement_sessions(user_id, created_at desc)
  where user_id is not null;

alter table public.video_engagement_sessions enable row level security;
drop policy if exists video_engagement_owner_select on public.video_engagement_sessions;
create policy video_engagement_owner_select on public.video_engagement_sessions
for select to authenticated using (user_id = auth.uid());

revoke all on public.video_engagement_sessions from anon;
grant select on public.video_engagement_sessions to authenticated;
grant all on public.video_engagement_sessions to service_role;

-- Generic, observable content entities only. No hardcoded "car = +42" theme score.
create table if not exists public.video_content_entities (
  video_id uuid not null references public.social_videos(id) on delete cascade,
  entity_type text not null check (entity_type in ('category','creator','hashtag','keyword','product','sound')),
  entity_key text not null check (char_length(entity_key) between 1 and 120),
  created_at timestamptz not null default now(),
  primary key(video_id, entity_type, entity_key)
);

create index if not exists idx_video_content_entities_lookup
  on public.video_content_entities(entity_type, entity_key, video_id);

alter table public.video_content_entities enable row level security;
drop policy if exists video_content_entities_public_read on public.video_content_entities;
create policy video_content_entities_public_read on public.video_content_entities
for select using (true);
grant select on public.video_content_entities to anon, authenticated;
grant all on public.video_content_entities to service_role;

create or replace function public.refresh_video_content_entities(_video_id uuid)
returns void
language plpgsql
security definer
set search_path = public
as $$
declare
  v record;
begin
  select id, user_id, category_id, product_id, sound_id, description, product_title
    into v
    from public.social_videos
   where id = _video_id;

  if not found then return; end if;

  delete from public.video_content_entities where video_id = _video_id;

  if v.user_id is not null then
    insert into public.video_content_entities(video_id, entity_type, entity_key)
    values (_video_id, 'creator', v.user_id::text)
    on conflict do nothing;
  end if;

  if v.category_id is not null then
    insert into public.video_content_entities(video_id, entity_type, entity_key)
    values (_video_id, 'category', v.category_id::text)
    on conflict do nothing;
  end if;

  if v.product_id is not null then
    insert into public.video_content_entities(video_id, entity_type, entity_key)
    values (_video_id, 'product', v.product_id::text)
    on conflict do nothing;
  end if;

  if v.sound_id is not null then
    insert into public.video_content_entities(video_id, entity_type, entity_key)
    values (_video_id, 'sound', lower(v.sound_id::text))
    on conflict do nothing;
  end if;

  insert into public.video_content_entities(video_id, entity_type, entity_key)
  select _video_id, 'hashtag', left(lower(m[1]), 120)
    from regexp_matches(coalesce(v.description,''), '#([[:alnum:]_]{2,120})', 'g') m
  on conflict do nothing;

  insert into public.video_content_entities(video_id, entity_type, entity_key)
  select _video_id, 'keyword', left(token, 120)
    from (
      select distinct lower(word) as token
        from regexp_split_to_table(
          regexp_replace(
            coalesce(v.description,'') || ' ' || coalesce(v.product_title,''),
            '[^[:alnum:]À-ÿ_]+', ' ', 'g'
          ),
          '[[:space:]]+'
        ) word
       where char_length(word) between 3 and 120
         and lower(word) not in (
           'para','com','uma','umas','uns','esse','essa','este','esta','mais',
           'muito','video','vídeo','produto','oferta','aqui','você','voce',
           'sobre','que','por','dos','das','de','do','da','em','no','na'
         )
       limit 24
    ) tokens
  on conflict do nothing;
end;
$$;

revoke all on function public.refresh_video_content_entities(uuid) from public, anon, authenticated;

create or replace function public.trg_refresh_video_content_entities()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
  perform public.refresh_video_content_entities(new.id);
  return new;
end;
$$;

revoke all on function public.trg_refresh_video_content_entities() from public, anon, authenticated;

drop trigger if exists trg_refresh_video_content_entities on public.social_videos;
create trigger trg_refresh_video_content_entities
after insert or update of user_id, category_id, product_id, sound_id, description, product_title
on public.social_videos
for each row execute function public.trg_refresh_video_content_entities();

do $$
declare r record;
begin
  for r in select id from public.social_videos loop
    perform public.refresh_video_content_entities(r.id);
  end loop;
end $$;

-- Action coefficients are AfiliShop configuration, never "TikTok secret weights".
-- They are the same for an entity type regardless of whether it is cars, beauty,
-- sports, a creator, hashtag or product.
create table if not exists public.recommendation_config (
  key text primary key,
  value double precision not null,
  updated_at timestamptz not null default now()
);

insert into public.recommendation_config(key,value) values
  ('affinity_half_life_days',30),
  ('watch_completion_weight',0.70),
  ('completed_bonus',0.35),
  ('replay_bonus',0.16),
  ('quick_skip_penalty',0.60),
  ('like_signal',0.70),
  ('unlike_signal',-0.25),
  ('save_signal',0.80),
  ('unsave_signal',-0.30),
  ('share_signal',0.90),
  ('comment_signal',0.55),
  ('follow_signal',0.85),
  ('unfollow_signal',-0.40),
  ('product_open_signal',0.35),
  ('profile_open_signal',0.25),
  ('search_signal',0.50),
  ('creation_signal',0.35),
  ('not_interested_signal',-1.00),
  ('rank_affinity_weight',2.40),
  ('rank_completion_weight',1.30),
  ('rank_replay_weight',0.45),
  ('rank_skip_penalty',1.20),
  ('rank_engagement_weight',0.85),
  ('rank_like_subweight',1.00),
  ('rank_comment_subweight',1.20),
  ('rank_share_subweight',1.40),
  ('rank_save_subweight',1.30),
  ('rank_engagement_rate_cap',2.00),
  ('rank_freshness_hours',48.00),
  ('rank_freshness_weight',0.70),
  ('rank_following_weight',0.35),
  ('rank_exploration_weight',0.30),
  ('rank_recent_exposure_penalty',0.45),
  ('rank_recent_exposure_hours',24),
  ('rank_video_cooldown_minutes',45),
  ('rank_repeat_exposure_cap',3),
  ('creator_exposure_pool_max_views',5000)
on conflict (key) do nothing;

revoke all on public.recommendation_config from public, anon, authenticated;
grant all on public.recommendation_config to service_role;

create or replace function public.recommendation_value(_key text, _fallback double precision)
returns double precision
language sql
stable
security definer
set search_path = public
as $$
  select coalesce((select value from public.recommendation_config where key = _key), _fallback);
$$;
revoke all on function public.recommendation_value(text,double precision) from public, anon;
grant execute on function public.recommendation_value(text,double precision) to authenticated, service_role;

create table if not exists public.user_interest_affinity (
  user_id uuid not null,
  entity_type text not null,
  entity_key text not null,
  positive_evidence double precision not null default 0 check (positive_evidence >= 0),
  negative_evidence double precision not null default 0 check (negative_evidence >= 0),
  signal_count integer not null default 0 check (signal_count >= 0),
  last_signal_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  primary key(user_id, entity_type, entity_key)
);

create index if not exists idx_user_interest_affinity_recent
  on public.user_interest_affinity(user_id, last_signal_at desc);

alter table public.user_interest_affinity enable row level security;
drop policy if exists user_interest_affinity_owner_select on public.user_interest_affinity;
create policy user_interest_affinity_owner_select on public.user_interest_affinity
for select to authenticated using (user_id = auth.uid());
grant select on public.user_interest_affinity to authenticated;
grant all on public.user_interest_affinity to service_role;

create or replace function public.apply_entity_interest_signal(
  _user_id uuid,
  _entity_type text,
  _entity_key text,
  _strength double precision
)
returns void
language plpgsql
security definer
set search_path = public
as $$
declare
  half_life double precision := greatest(public.recommendation_value('affinity_half_life_days',30),1);
  current_row public.user_interest_affinity%rowtype;
  decay double precision;
begin
  if _user_id is null or _entity_key is null or btrim(_entity_key) = '' or _strength = 0 then return; end if;

  select * into current_row
    from public.user_interest_affinity
   where user_id = _user_id and entity_type = _entity_type and entity_key = _entity_key
   for update;

  if found then
    decay := power(
      0.5,
      greatest(extract(epoch from (now() - current_row.last_signal_at))/86400.0,0) / half_life
    );
    update public.user_interest_affinity
       set positive_evidence = least(100, current_row.positive_evidence * decay + greatest(_strength,0)),
           negative_evidence = least(100, current_row.negative_evidence * decay + greatest(-_strength,0)),
           signal_count = least(current_row.signal_count + 1, 1000000),
           last_signal_at = now(),
           updated_at = now()
     where user_id = _user_id and entity_type = _entity_type and entity_key = _entity_key;
  else
    insert into public.user_interest_affinity(
      user_id,entity_type,entity_key,positive_evidence,negative_evidence,signal_count,last_signal_at,updated_at
    ) values (
      _user_id,_entity_type,_entity_key,greatest(_strength,0),greatest(-_strength,0),1,now(),now()
    );
  end if;
end;
$$;
revoke all on function public.apply_entity_interest_signal(uuid,text,text,double precision)
  from public, anon, authenticated;

create or replace function public.apply_video_interest_signal(
  _user_id uuid,
  _video_id uuid,
  _strength double precision
)
returns void
language plpgsql
security definer
set search_path = public
as $$
declare
  entity record;
  owner_id uuid;
begin
  if _user_id is null or _video_id is null or _strength = 0 then return; end if;
  select user_id into owner_id from public.social_videos where id = _video_id;
  if owner_id = _user_id then return; end if;

  perform public.refresh_video_content_entities(_video_id);
  for entity in
    select entity_type,entity_key from public.video_content_entities where video_id = _video_id
  loop
    perform public.apply_entity_interest_signal(_user_id, entity.entity_type, entity.entity_key, _strength);
  end loop;
end;
$$;
revoke all on function public.apply_video_interest_signal(uuid,uuid,double precision)
  from public, anon, authenticated;

-- Store one final quality summary for an impression. Retried requests are
-- idempotent and never double-apply affinity evidence.
create or replace function public.record_video_engagement(
  _video_id uuid,
  _impression_id uuid,
  _watch_time_ms bigint,
  _video_duration_ms bigint,
  _completed boolean default false,
  _replay_count integer default 0,
  _quick_skip boolean default false
)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare
  me uuid := auth.uid();
  ratio double precision;
  row_id uuid;
  already_applied boolean;
  strength double precision;
begin
  if me is null then return false; end if;
  if _video_id is null or _impression_id is null then return false; end if;

  _watch_time_ms := greatest(coalesce(_watch_time_ms,0),0);
  _video_duration_ms := greatest(coalesce(_video_duration_ms,0),0);
  _replay_count := greatest(coalesce(_replay_count,0),0);
  ratio := case when _video_duration_ms > 0
    then least(_watch_time_ms::double precision / _video_duration_ms::double precision,1)
    else 0 end;

  insert into public.video_engagement_sessions(
    video_id,user_id,impression_id,watch_time_ms,video_duration_ms,completion_rate,
    completed,replay_count,quick_skip,watched_2s,watched_5s,watched_10s
  ) values (
    _video_id,me,_impression_id,_watch_time_ms,_video_duration_ms,ratio,
    coalesce(_completed,false) or ratio >= 0.98,_replay_count,coalesce(_quick_skip,false),
    _watch_time_ms >= 2000,_watch_time_ms >= 5000,_watch_time_ms >= 10000
  )
  on conflict(video_id,impression_id) do update set
    watch_time_ms = greatest(public.video_engagement_sessions.watch_time_ms,excluded.watch_time_ms),
    video_duration_ms = greatest(public.video_engagement_sessions.video_duration_ms,excluded.video_duration_ms),
    completion_rate = greatest(public.video_engagement_sessions.completion_rate,excluded.completion_rate),
    completed = public.video_engagement_sessions.completed or excluded.completed,
    replay_count = greatest(public.video_engagement_sessions.replay_count,excluded.replay_count),
    quick_skip = public.video_engagement_sessions.quick_skip or excluded.quick_skip,
    watched_2s = public.video_engagement_sessions.watched_2s or excluded.watched_2s,
    watched_5s = public.video_engagement_sessions.watched_5s or excluded.watched_5s,
    watched_10s = public.video_engagement_sessions.watched_10s or excluded.watched_10s,
    updated_at = now()
  returning id, affinity_applied into row_id, already_applied;

  if not already_applied then
    strength :=
      ratio * public.recommendation_value('watch_completion_weight',0.70)
      + case when coalesce(_completed,false) or ratio >= 0.98
          then public.recommendation_value('completed_bonus',0.35) else 0 end
      + least(_replay_count,2) * public.recommendation_value('replay_bonus',0.16)
      - case when coalesce(_quick_skip,false)
          then public.recommendation_value('quick_skip_penalty',0.60) else 0 end;

    perform public.apply_video_interest_signal(me,_video_id,strength);
    update public.video_engagement_sessions
       set affinity_applied = true, updated_at = now()
     where id = row_id;
  end if;
  return true;
end;
$$;
revoke all on function public.record_video_engagement(uuid,uuid,bigint,bigint,boolean,integer,boolean)
  from public, anon;
grant execute on function public.record_video_engagement(uuid,uuid,bigint,bigint,boolean,integer,boolean)
  to authenticated, service_role;

create table if not exists public.user_video_feedback (
  user_id uuid not null,
  video_id uuid not null references public.social_videos(id) on delete cascade,
  not_interested boolean not null default false,
  updated_at timestamptz not null default now(),
  primary key(user_id,video_id)
);
alter table public.user_video_feedback enable row level security;
drop policy if exists user_video_feedback_owner_select on public.user_video_feedback;
create policy user_video_feedback_owner_select on public.user_video_feedback
for select to authenticated using(user_id = auth.uid());
grant select on public.user_video_feedback to authenticated;
grant all on public.user_video_feedback to service_role;

create or replace function public.set_video_not_interested(_video_id uuid, _value boolean default true)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare me uuid := auth.uid();
begin
  if me is null or _video_id is null then return false; end if;
  insert into public.user_video_feedback(user_id,video_id,not_interested,updated_at)
  values(me,_video_id,coalesce(_value,true),now())
  on conflict(user_id,video_id) do update
    set not_interested=excluded.not_interested, updated_at=now();

  if coalesce(_value,true) then
    perform public.apply_video_interest_signal(
      me,_video_id,public.recommendation_value('not_interested_signal',-1.0)
    );
  end if;
  return true;
end;
$$;
revoke all on function public.set_video_not_interested(uuid,boolean) from public, anon;
grant execute on function public.set_video_not_interested(uuid,boolean) to authenticated, service_role;

create or replace function public.record_video_recommendation_action(_video_id uuid, _event_type text)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare
  me uuid := auth.uid();
  strength double precision;
begin
  if me is null or _video_id is null then return false; end if;
  strength := case lower(_event_type)
    when 'product_open' then public.recommendation_value('product_open_signal',0.35)
    when 'profile_open' then public.recommendation_value('profile_open_signal',0.25)
    else 0
  end;
  if strength = 0 then return false; end if;
  perform public.apply_video_interest_signal(me,_video_id,strength);
  return true;
end;
$$;
revoke all on function public.record_video_recommendation_action(uuid,text) from public, anon;
grant execute on function public.record_video_recommendation_action(uuid,text) to authenticated, service_role;

create or replace function public.record_search_interest(_query text)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare
  me uuid := auth.uid();
  token text;
  strength double precision := public.recommendation_value('search_signal',0.50);
begin
  if me is null or char_length(btrim(coalesce(_query,''))) < 2 then return false; end if;
  for token in
    select distinct lower(w)
      from regexp_split_to_table(
        regexp_replace(left(_query,240),'[^[:alnum:]À-ÿ_]+',' ','g'),
        '[[:space:]]+'
      ) w
     where char_length(w) between 2 and 80
     limit 8
  loop
    perform public.apply_entity_interest_signal(me,'keyword',token,strength);
  end loop;
  return true;
end;
$$;
revoke all on function public.record_search_interest(text) from public, anon;
grant execute on function public.record_search_interest(text) to authenticated, service_role;

-- Creating content is also behavioral evidence. It uses the same generic
-- entity model and never gives a fixed value to a specific topic.
create or replace function public.trg_creator_content_interest()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  entity record;
  strength double precision := public.recommendation_value('creation_signal',0.35);
begin
  if new.user_id is null then return new; end if;
  perform public.refresh_video_content_entities(new.id);
  for entity in
    select entity_type, entity_key
      from public.video_content_entities
     where video_id=new.id
       and entity_type <> 'creator'
  loop
    perform public.apply_entity_interest_signal(
      new.user_id,
      entity.entity_type,
      entity.entity_key,
      strength
    );
  end loop;
  return new;
end;
$$;
revoke all on function public.trg_creator_content_interest() from public, anon, authenticated;

drop trigger if exists trg_creator_content_interest on public.social_videos;
create trigger trg_creator_content_interest
after insert on public.social_videos
for each row execute function public.trg_creator_content_interest();

-- Automatically learn explicit interactions. Signals are about actions, never
-- about a topic having a fixed value.
create or replace function public.trg_video_interest_membership()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare strength double precision;
begin
  if tg_table_name = 'video_likes' then
    strength := public.recommendation_value(
      case when tg_op='DELETE' then 'unlike_signal' else 'like_signal' end,
      case when tg_op='DELETE' then -0.25 else 0.70 end
    );
  elsif tg_table_name = 'video_saves' then
    strength := public.recommendation_value(
      case when tg_op='DELETE' then 'unsave_signal' else 'save_signal' end,
      case when tg_op='DELETE' then -0.30 else 0.80 end
    );
  elsif tg_table_name = 'video_shares' then
    strength := public.recommendation_value('share_signal',0.90);
  elsif tg_table_name = 'video_comments' then
    strength := public.recommendation_value('comment_signal',0.55);
  else
    if tg_op='DELETE' then return old; else return new; end if;
  end if;

  perform public.apply_video_interest_signal(
    case when tg_op='DELETE' then old.user_id else new.user_id end,
    case when tg_op='DELETE' then old.video_id else new.video_id end,
    strength
  );
  if tg_op='DELETE' then return old; else return new; end if;
end;
$$;
revoke all on function public.trg_video_interest_membership() from public, anon, authenticated;

drop trigger if exists trg_interest_video_likes on public.video_likes;
create trigger trg_interest_video_likes after insert or delete on public.video_likes
for each row execute function public.trg_video_interest_membership();

do $$
begin
  if to_regclass('public.video_saves') is not null then
    execute 'drop trigger if exists trg_interest_video_saves on public.video_saves';
    execute 'create trigger trg_interest_video_saves after insert or delete on public.video_saves for each row execute function public.trg_video_interest_membership()';
  end if;
  if to_regclass('public.video_shares') is not null then
    execute 'drop trigger if exists trg_interest_video_shares on public.video_shares';
    execute 'create trigger trg_interest_video_shares after insert on public.video_shares for each row execute function public.trg_video_interest_membership()';
  end if;
  if to_regclass('public.video_comments') is not null then
    execute 'drop trigger if exists trg_interest_video_comments on public.video_comments';
    execute 'create trigger trg_interest_video_comments after insert on public.video_comments for each row execute function public.trg_video_interest_membership()';
  end if;
end $$;

create or replace function public.trg_follow_interest()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare strength double precision;
begin
  strength := public.recommendation_value(
    case when tg_op='DELETE' then 'unfollow_signal' else 'follow_signal' end,
    case when tg_op='DELETE' then -0.40 else 0.85 end
  );
  perform public.apply_entity_interest_signal(
    case when tg_op='DELETE' then old.follower_id else new.follower_id end,
    'creator',
    (case when tg_op='DELETE' then old.following_id else new.following_id end)::text,
    strength
  );
  if tg_op='DELETE' then return old; else return new; end if;
end;
$$;
revoke all on function public.trg_follow_interest() from public, anon, authenticated;

do $$
begin
  if to_regclass('public.user_follows') is not null then
    execute 'drop trigger if exists trg_follow_interest on public.user_follows';
    execute 'create trigger trg_follow_interest after insert or delete on public.user_follows for each row execute function public.trg_follow_interest()';
  end if;
end $$;

-- Candidate pools: affinity, followed creators, recent videos, strong quality,
-- low-exposure creators and deterministic exploration. Final client-side pass still enforces local
-- diversity and keeps sponsored positions intact.
create or replace function public.get_personalized_video_feed(
  _limit integer default 40,
  _offset integer default 0
)
returns table(video_id uuid, relevance double precision)
language sql
stable
security definer
set search_path = public
as $$
with
me as (select auth.uid() as id),
limits as (
  select least(greatest(coalesce(_limit,40),1),100) as lim,
         greatest(coalesce(_offset,0),0) as off
),
affinity as (
  select a.entity_type,a.entity_key,
         (
           (a.positive_evidence - a.negative_evidence) /
           greatest(1 + a.positive_evidence + a.negative_evidence,1)
         ) *
         power(
           0.5,
           greatest(extract(epoch from (now()-a.last_signal_at))/86400.0,0) /
           greatest(public.recommendation_value('affinity_half_life_days',30),1)
         ) as score
    from public.user_interest_affinity a, me
   where a.user_id = me.id
),
entity_scores as (
  select e.video_id, coalesce(sum(a.score),0) as affinity_score
    from public.video_content_entities e
    join affinity a using(entity_type,entity_key)
   group by e.video_id
),
quality as (
  select s.video_id,
         avg(s.completion_rate) as completion,
         avg(case when s.replay_count > 0 then 1.0 else 0.0 end) as replay_rate,
         avg(case when s.quick_skip then 1.0 else 0.0 end) as skip_rate
    from public.video_engagement_sessions s
   where s.created_at > now() - interval '45 days'
   group by s.video_id
),
followed as (
  select uf.following_id as creator_id
    from public.user_follows uf, me
   where uf.follower_id = me.id
),
creator_exposure as (
  select v.user_id as creator_id,
         sum(greatest(coalesce(v.views_count,0),0))::double precision as total_views
    from public.social_videos v
   where v.is_active=true and v.user_id is not null
   group by v.user_id
),
recent_exposure as (
  select e.video_id,
         count(*)::double precision as exposure_count,
         max(e.created_at) as last_seen_at
    from public.video_view_events e, me
   where me.id is not null
     and e.user_id = me.id
     and e.created_at > now() - make_interval(
       hours => greatest(public.recommendation_value('rank_recent_exposure_hours',24),1)::integer
     )
   group by e.video_id
),
candidate_ids as (
  (select v.id
     from public.social_videos v
     join entity_scores e on e.video_id=v.id
    where v.is_active=true
    order by e.affinity_score desc, v.created_at desc
    limit 160)
  union
  (select v.id
     from public.social_videos v
     join followed f on f.creator_id=v.user_id
    where v.is_active=true
    order by v.created_at desc
    limit 100)
  union
  (select v.id
     from public.social_videos v
    where v.is_active=true
    order by v.created_at desc
    limit 180)
  union
  (select v.id
     from public.social_videos v
     join quality q on q.video_id=v.id
    where v.is_active=true
    order by (coalesce(q.completion,0) + coalesce(q.replay_rate,0) - coalesce(q.skip_rate,0)) desc
    limit 120)
  union
  -- Low-exposure creators get a discovery pool without follower-count privilege.
  -- Final ranking still depends on viewer affinity/quality rather than creator size.
  (select v.id
     from public.social_videos v
     join creator_exposure x on x.creator_id=v.user_id
    where v.is_active=true
      and x.total_views <= public.recommendation_value('creator_exposure_pool_max_views',5000)
    order by v.created_at desc
    limit 80)
  union
  (select v.id
     from public.social_videos v, me
    where v.is_active=true
    order by md5(v.id::text || coalesce(me.id::text,'guest'))
    limit 80)
),
scored as (
  select v.id,
    coalesce(e.affinity_score,0) * public.recommendation_value('rank_affinity_weight',2.40)
    + coalesce(q.completion,0) * public.recommendation_value('rank_completion_weight',1.30)
    + coalesce(q.replay_rate,0) * public.recommendation_value('rank_replay_weight',0.45)
    - coalesce(q.skip_rate,0) * public.recommendation_value('rank_skip_penalty',1.20)
    + least(
        case when greatest(v.views_count,0) > 0 then
          (
            greatest(coalesce(v.likes_count,0),0)
              * public.recommendation_value('rank_like_subweight',1.00)
            + greatest(coalesce(v.comments_count,0),0)
              * public.recommendation_value('rank_comment_subweight',1.20)
            + greatest(coalesce(v.shares_count,0),0)
              * public.recommendation_value('rank_share_subweight',1.40)
            + greatest(coalesce(v.saves_count,0),0)
              * public.recommendation_value('rank_save_subweight',1.30)
          ) / greatest(v.views_count,1)::double precision
          else 0 end,
        public.recommendation_value('rank_engagement_rate_cap',2.00)
      ) * public.recommendation_value('rank_engagement_weight',0.85)
    + (1.0 / (
        1.0 + greatest(extract(epoch from (now()-v.created_at))/3600.0,0)
          / greatest(public.recommendation_value('rank_freshness_hours',48.00),1.0)
      )) * public.recommendation_value('rank_freshness_weight',0.70)
    + case when f.creator_id is not null
        then public.recommendation_value('rank_following_weight',0.35) else 0 end
    + (
        (('x' || substr(md5(v.id::text || coalesce(me.id::text,'guest')),1,8))::bit(32)::bigint % 1000)::double precision / 1000.0
      ) * public.recommendation_value('rank_exploration_weight',0.30)
    - least(
        coalesce(rx.exposure_count,0),
        greatest(public.recommendation_value('rank_repeat_exposure_cap',3),1)
      ) * public.recommendation_value('rank_recent_exposure_penalty',0.45)
    as relevance
  from candidate_ids c
  join public.social_videos v on v.id=c.id
  cross join me
  left join entity_scores e on e.video_id=v.id
  left join quality q on q.video_id=v.id
  left join followed f on f.creator_id=v.user_id
  left join public.user_video_feedback feedback
    on feedback.user_id=me.id and feedback.video_id=v.id and feedback.not_interested=true
  left join recent_exposure rx on rx.video_id=v.id
  where v.is_active=true
    and feedback.video_id is null
    and (
      rx.last_seen_at is null
      or rx.last_seen_at < now() - make_interval(
        mins => greatest(public.recommendation_value('rank_video_cooldown_minutes',45),0)::integer
      )
    )
)
select id,relevance
from scored,limits
order by relevance desc,id
offset (select off from limits)
limit (select lim from limits);
$$;
revoke all on function public.get_personalized_video_feed(integer,integer) from public, anon;
grant execute on function public.get_personalized_video_feed(integer,integer) to authenticated, service_role;

-- ---------------- 18+ age assurance ----------------
create table if not exists public.account_age_assurance (
  user_id uuid primary key references auth.users(id) on delete cascade,
  declared_birth_date date,
  status text not null default 'age_unverified'
    check(status in ('age_unverified','verification_required','restricted_under_18','verified_18_plus')),
  verification_provider text,
  age_lower integer,
  age_upper integer,
  install_id_hash text,
  verified_at timestamptz,
  last_checked_at timestamptz,
  updated_at timestamptz not null default now(),
  check(age_lower is null or age_lower between 0 and 125),
  check(age_upper is null or age_upper between 0 and 125)
);

alter table public.account_age_assurance enable row level security;
drop policy if exists account_age_assurance_owner_select on public.account_age_assurance;
create policy account_age_assurance_owner_select on public.account_age_assurance
for select to authenticated using(user_id=auth.uid());

revoke all on public.account_age_assurance from anon, authenticated;
grant select on public.account_age_assurance to authenticated;
grant all on public.account_age_assurance to service_role;

insert into public.account_age_assurance(user_id,status)
select id,'age_unverified' from auth.users
on conflict(user_id) do nothing;

create or replace function public.initialize_age_assurance()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare dob date;
begin
  begin
    dob := nullif(new.raw_user_meta_data->>'birth_date','')::date;
  exception when others then
    dob := null;
  end;

  insert into public.account_age_assurance(user_id,declared_birth_date,status,updated_at)
  values(
    new.id,
    dob,
    case
      when dob is not null and dob > current_date - interval '18 years'
        then 'restricted_under_18'
      else 'age_unverified'
    end,
    now()
  )
  on conflict(user_id) do nothing;
  return new;
end;
$$;
revoke all on function public.initialize_age_assurance() from public, anon, authenticated;

drop trigger if exists trg_initialize_age_assurance on auth.users;
create trigger trg_initialize_age_assurance
after insert on auth.users
for each row execute function public.initialize_age_assurance();

create or replace function public.set_declared_birth_date(_birth_date date)
returns text
language plpgsql
security definer
set search_path = public
as $$
declare
  me uuid := auth.uid();
  next_status text;
begin
  if me is null then raise exception 'Authentication required' using errcode='42501'; end if;
  if _birth_date is null or _birth_date > current_date or _birth_date < current_date - interval '125 years' then
    raise exception 'Invalid birth date' using errcode='22023';
  end if;

  next_status := case
    when _birth_date > current_date - interval '18 years' then 'restricted_under_18'
    else 'age_unverified'
  end;

  insert into public.account_age_assurance(
    user_id,declared_birth_date,status,verification_provider,age_lower,age_upper,
    install_id_hash,verified_at,last_checked_at,updated_at
  ) values(me,_birth_date,next_status,null,null,null,null,null,now(),now())
  on conflict(user_id) do update set
    declared_birth_date=excluded.declared_birth_date,
    status=excluded.status,
    verification_provider=null,
    age_lower=null,
    age_upper=null,
    install_id_hash=null,
    verified_at=null,
    last_checked_at=now(),
    updated_at=now();
  return next_status;
end;
$$;
revoke all on function public.set_declared_birth_date(date) from public, anon;
grant execute on function public.set_declared_birth_date(date) to authenticated, service_role;

-- Only a trusted server/service-role path may apply Play results. The Android
-- client cannot grant itself VERIFIED_18_PLUS directly.
create or replace function public.apply_play_age_assurance(
  _user_id uuid,
  _play_status text,
  _age_lower integer default null,
  _age_upper integer default null,
  _age_range_source text default null,
  _install_id_hash text default null
)
returns text
language plpgsql
security definer
set search_path = public
as $$
declare
  dob date;
  next_status text;
begin
  if auth.role() <> 'service_role' then
    raise exception 'Service role required' using errcode='42501';
  end if;
  select declared_birth_date into dob
    from public.account_age_assurance
   where user_id=_user_id;

  if dob is null then
    next_status := 'age_unverified';
  elsif dob > current_date - interval '18 years' then
    next_status := 'restricted_under_18';
  elsif lower(coalesce(_play_status,''))='verification_required' then
    next_status := 'verification_required';
  elsif lower(coalesce(_play_status,''))<>'shared' then
    next_status := 'age_unverified';
  elsif _age_lower is not null and _age_lower >= 18 then
    next_status := 'verified_18_plus';
  elsif _age_upper is not null and _age_upper < 18 then
    next_status := 'restricted_under_18';
  else
    next_status := 'age_unverified';
  end if;

  insert into public.account_age_assurance(
    user_id,status,verification_provider,age_lower,age_upper,install_id_hash,
    verified_at,last_checked_at,updated_at
  ) values(
    _user_id,next_status,'google_play:'||coalesce(_age_range_source,'unknown'),
    null,null,null,
    case when next_status='verified_18_plus' then now() else null end,
    now(),now()
  )
  on conflict(user_id) do update set
    status=excluded.status,
    verification_provider=excluded.verification_provider,
    age_lower=null,
    age_upper=null,
    install_id_hash=null,
    verified_at=excluded.verified_at,
    last_checked_at=excluded.last_checked_at,
    updated_at=now();

  return next_status;
end;
$$;
revoke all on function public.apply_play_age_assurance(uuid,text,integer,integer,text,text)
  from public, anon, authenticated;
grant execute on function public.apply_play_age_assurance(uuid,text,integer,integer,text,text)
  to service_role;

create or replace function public.social_features_allowed(_user_id uuid)
returns boolean
language sql
stable
security definer
set search_path = public
as $$
  select case
    when auth.role()='service_role' then coalesce((
      select status='verified_18_plus'
        from public.account_age_assurance
       where user_id=_user_id
    ),false)
    when auth.uid() is not null and _user_id=auth.uid() then coalesce((
      select status='verified_18_plus'
        from public.account_age_assurance
       where user_id=auth.uid()
    ),false)
    else false
  end;
$$;
revoke all on function public.social_features_allowed(uuid) from public, anon;
grant execute on function public.social_features_allowed(uuid) to authenticated, service_role;

-- Restrictive write gates: reading public content remains possible, but direct
-- REST/RPC writes from an unverified account are denied even if UI is bypassed.
do $$
declare
  table_name text;
  command_name text;
  policy_name text;
begin
  foreach table_name in array array[
    'video_likes','video_saves','video_comments','video_shares',
    'video_comment_likes','message_likes','product_comments',
    'product_comment_likes','product_photo_likes','favorites','user_video_feedback',
    'user_follows','messages','conversations','social_videos',
    'commercial_accounts','commercial_account_documents',
    'live_chat_messages','live_viewers','point_transactions'
  ] loop
    if to_regclass('public.'||table_name) is null then continue; end if;

    foreach command_name in array array['INSERT','UPDATE','DELETE'] loop
      -- Some interaction tables never support every command; an extra restrictive
      -- policy is harmless and keeps the rule uniform if permission is added later.
      policy_name := 'age18_'||table_name||'_'||lower(command_name);
      execute format('drop policy if exists %I on public.%I',policy_name,table_name);
      if command_name='INSERT' then
        execute format(
          'create policy %I on public.%I as restrictive for insert to authenticated with check (public.social_features_allowed(auth.uid()))',
          policy_name,table_name
        );
      elsif command_name='DELETE' then
        execute format(
          'create policy %I on public.%I as restrictive for delete to authenticated using (public.social_features_allowed(auth.uid()))',
          policy_name,table_name
        );
      else
        execute format(
          'create policy %I on public.%I as restrictive for update to authenticated using (public.social_features_allowed(auth.uid())) with check (public.social_features_allowed(auth.uid()))',
          policy_name,table_name
        );
      end if;
    end loop;
  end loop;
end $$;

-- Security-definer RPCs can bypass table RLS, so sensitive conversation and
-- commercial writes also get a trigger-level 18+ guard. Service-role jobs and
-- administrators remain able to moderate/clean up records.
create or replace function public.enforce_verified_adult_write()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare actor uuid := auth.uid();
begin
  if auth.role() = 'service_role' then
    if tg_op='DELETE' then return old; else return new; end if;
  end if;

  if actor is not null and public.has_role(actor,'admin'::public.app_role) then
    if tg_op='DELETE' then return old; else return new; end if;
  end if;

  -- Public playback may legitimately update only derived engagement counters.
  -- This keeps read-only/anonymous viewing functional without allowing content
  -- edits from an unverified account.
  if tg_table_name='social_videos' and tg_op='UPDATE' and
     (to_jsonb(new) - array[
       'likes_count','comments_count','saves_count','shares_count','views_count',
       'updated_at','last_updated'
     ]) is not distinct from
     (to_jsonb(old) - array[
       'likes_count','comments_count','saves_count','shares_count','views_count',
       'updated_at','last_updated'
     ]) then
    return new;
  end if;

  if actor is null or not public.social_features_allowed(actor) then
    raise exception 'age_verification_required' using errcode='42501';
  end if;

  if tg_op='DELETE' then return old; else return new; end if;
end;
$$;
revoke all on function public.enforce_verified_adult_write() from public, anon, authenticated;

do $$
declare table_name text;
begin
  foreach table_name in array array[
    'video_likes','video_saves','video_comments','video_shares',
    'video_comment_likes','message_likes','product_comments',
    'product_comment_likes','product_photo_likes','favorites','user_video_feedback',
    'user_follows','messages','conversations','social_videos',
    'commercial_accounts','commercial_account_documents',
    'live_chat_messages','live_viewers','point_transactions'
  ] loop
    if to_regclass('public.'||table_name) is null then continue; end if;
    execute format('drop trigger if exists trg_age18_write on public.%I',table_name);
    execute format(
      'create trigger trg_age18_write before insert or update or delete on public.%I for each row execute function public.enforce_verified_adult_write()',
      table_name
    );
  end loop;
end $$;


-- SECURITY DEFINER messaging RPCs bypass table RLS by design, so enforce the
-- same 18+ rule inside the functions themselves.
create or replace function public.start_conversation(target_user_id uuid)
returns uuid
language plpgsql
security definer
set search_path = public
as $$
declare
  me uuid := auth.uid();
  a uuid;
  b uuid;
  conv_id uuid;
  mutual boolean;
begin
  if me is null then
    raise exception 'Not authenticated' using errcode='42501';
  end if;
  if not public.social_features_allowed(me) then
    raise exception 'Age verification required' using errcode='42501';
  end if;
  if target_user_id = me then
    raise exception 'Cannot message yourself';
  end if;
  if public.is_blocked_between(me, target_user_id) then
    raise exception 'Conversa indisponível';
  end if;

  if me < target_user_id then a := me; b := target_user_id;
  else a := target_user_id; b := me;
  end if;

  select id into conv_id
    from public.conversations
   where user_a=a and user_b=b;
  if conv_id is not null then return conv_id; end if;

  mutual :=
    exists (
      select 1 from public.user_follows
       where follower_id=me and following_id=target_user_id
    )
    and exists (
      select 1 from public.user_follows
       where follower_id=target_user_id and following_id=me
    );

  insert into public.conversations(user_a,user_b,status,requested_by)
  values(a,b,case when mutual then 'accepted' else 'pending' end,me)
  returning id into conv_id;
  return conv_id;
end;
$$;

revoke all on function public.start_conversation(uuid) from public, anon;
grant execute on function public.start_conversation(uuid) to authenticated;

create or replace function public.mark_conversation_read(conv_id uuid)
returns void
language plpgsql
security definer
set search_path = public
as $$
declare
  me uuid := auth.uid();
  c public.conversations;
begin
  if me is null then
    raise exception 'Not authenticated' using errcode='42501';
  end if;
  if not public.social_features_allowed(me) then
    raise exception 'Age verification required' using errcode='42501';
  end if;

  select * into c from public.conversations where id=conv_id;
  if c.id is null then return; end if;
  if c.user_a<>me and c.user_b<>me then return; end if;

  update public.messages
     set read_at=now()
   where conversation_id=conv_id
     and sender_id<>me
     and read_at is null;

  update public.conversations
     set unread_a=case when c.user_a=me then 0 else unread_a end,
         unread_b=case when c.user_b=me then 0 else unread_b end
   where id=conv_id;
end;
$$;

revoke all on function public.mark_conversation_read(uuid) from public, anon;
grant execute on function public.mark_conversation_read(uuid) to authenticated;

create or replace function public.toggle_pin_conversation(conv_id uuid, pin boolean)
returns void
language plpgsql
security definer
set search_path = public
as $$
declare
  me uuid := auth.uid();
  c public.conversations;
begin
  if me is null then
    raise exception 'Not authenticated' using errcode='42501';
  end if;
  if not public.social_features_allowed(me) then
    raise exception 'Age verification required' using errcode='42501';
  end if;

  select * into c from public.conversations where id=conv_id;
  if c.user_a=me then
    update public.conversations set pinned_by_a=pin where id=conv_id;
  elsif c.user_b=me then
    update public.conversations set pinned_by_b=pin where id=conv_id;
  end if;
end;
$$;

revoke all on function public.toggle_pin_conversation(uuid,boolean) from public, anon;
grant execute on function public.toggle_pin_conversation(uuid,boolean) to authenticated;


-- Creator-facing quality analytics use the same durable engagement sessions as
-- recommendation. Only the owner can retrieve aggregates for their own videos.
create or replace function public.get_creator_video_quality_analytics()
returns table(
  video_id uuid,
  sessions bigint,
  watch_time_ms bigint,
  average_watch_time_ms double precision,
  average_completion_rate double precision,
  completions bigint,
  replay_sessions bigint,
  replay_count bigint,
  quick_skips bigint
)
language sql
stable
security definer
set search_path = public
as $$
  select
    s.video_id,
    count(*)::bigint as sessions,
    coalesce(sum(s.watch_time_ms),0)::bigint as watch_time_ms,
    coalesce(avg(s.watch_time_ms),0)::double precision as average_watch_time_ms,
    coalesce(avg(s.completion_rate),0)::double precision as average_completion_rate,
    count(*) filter (where s.completed)::bigint as completions,
    count(*) filter (where s.replay_count > 0)::bigint as replay_sessions,
    coalesce(sum(s.replay_count),0)::bigint as replay_count,
    count(*) filter (where s.quick_skip)::bigint as quick_skips
  from public.video_engagement_sessions s
  join public.social_videos v on v.id = s.video_id
  where v.user_id = auth.uid()
    and public.social_features_allowed(auth.uid())
  group by s.video_id
  order by max(s.updated_at) desc;
$$;
revoke all on function public.get_creator_video_quality_analytics() from public, anon;
grant execute on function public.get_creator_video_quality_analytics()
  to authenticated, service_role;

notify pgrst,'reload schema';
commit;
