begin;

create extension if not exists pgcrypto;

create table if not exists public.video_boost_plans (
  id uuid primary key default gen_random_uuid(),
  code text not null unique,
  name text not null,
  audience_type text not null check (audience_type in ('creator','business')),
  duration_hours integer not null check (duration_hours > 0),
  price_brl numeric(10,2) not null check (price_brl >= 0),
  google_play_sku text not null unique,
  estimated_reach_min integer not null default 0 check (estimated_reach_min >= 0),
  estimated_reach_max integer not null default 0 check (estimated_reach_max >= estimated_reach_min),
  is_active boolean not null default true,
  sort_order integer not null default 0,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

insert into public.video_boost_plans
  (code, name, audience_type, duration_hours, price_brl, google_play_sku, estimated_reach_min, estimated_reach_max, sort_order)
values
  ('creator_24h', 'Experimentar',      'creator',  24,  4.90, 'boost_creator_24h',  500,  1500,  10),
  ('creator_3d',  'Dar um gás',        'creator',  72,  9.90, 'boost_creator_3d',  1200,  3500,  20),
  ('creator_7d',  'Crescer',           'creator', 168, 19.90, 'boost_creator_7d',  3000,  8000,  30),
  ('creator_14d', 'Turbo',             'creator', 336, 34.90, 'boost_creator_14d', 6000, 15000,  40),
  ('business_24h','Teste comercial',   'business', 24,  9.90, 'boost_business_24h', 1000,  3000, 110),
  ('business_3d', 'Movimentar produto','business', 72, 24.90, 'boost_business_3d', 3000,  8000, 120),
  ('business_7d', 'Campanha',          'business',168, 49.90, 'boost_business_7d', 8000, 20000, 130),
  ('business_14d','Campanha forte',    'business',336, 89.90, 'boost_business_14d',15000,40000, 140)
on conflict (code) do update set
  name = excluded.name,
  audience_type = excluded.audience_type,
  duration_hours = excluded.duration_hours,
  price_brl = excluded.price_brl,
  google_play_sku = excluded.google_play_sku,
  estimated_reach_min = excluded.estimated_reach_min,
  estimated_reach_max = excluded.estimated_reach_max,
  sort_order = excluded.sort_order,
  updated_at = now();

create table if not exists public.video_boost_campaigns (
  id uuid primary key default gen_random_uuid(),
  advertiser_id uuid not null references auth.users(id) on delete cascade,
  video_id uuid not null references public.social_videos(id) on delete cascade,
  plan_id uuid not null references public.video_boost_plans(id),
  plan_code text not null,
  campaign_type text not null check (campaign_type in ('creator','business')),
  amount_brl numeric(10,2) not null check (amount_brl >= 0),
  duration_hours integer not null check (duration_hours > 0),
  status text not null default 'pending_payment' check (
    status in ('pending_payment','active','paused','completed','cancelled','rejected')
  ),
  payment_status text not null default 'pending' check (
    payment_status in ('pending','paid','declined','refunded')
  ),
  payment_provider text,
  payment_reference text,
  payment_order_id text,
  idempotency_key uuid not null,
  starts_at timestamptz,
  ends_at timestamptz,
  impressions bigint not null default 0 check (impressions >= 0),
  qualified_views bigint not null default 0 check (qualified_views >= 0),
  profile_visits bigint not null default 0 check (profile_visits >= 0),
  product_clicks bigint not null default 0 check (product_clicks >= 0),
  moderation_reason text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  unique (advertiser_id, idempotency_key)
);

create table if not exists public.video_boost_payment_events (
  id uuid primary key default gen_random_uuid(),
  campaign_id uuid not null references public.video_boost_campaigns(id) on delete cascade,
  advertiser_id uuid not null references auth.users(id) on delete cascade,
  provider text not null,
  purchase_token_hash text not null,
  provider_order_id text,
  amount_brl numeric(10,2) not null,
  currency text not null default 'BRL',
  created_at timestamptz not null default now(),
  unique (provider, purchase_token_hash),
  unique (campaign_id)
);

create table if not exists public.video_boost_events (
  id uuid primary key default gen_random_uuid(),
  campaign_id uuid not null references public.video_boost_campaigns(id) on delete cascade,
  event_type text not null check (event_type in ('impression','qualified_view','profile_visit','product_click')),
  actor_id uuid references auth.users(id) on delete set null,
  dedupe_key text not null,
  created_at timestamptz not null default now(),
  unique (campaign_id, event_type, dedupe_key)
);

create index if not exists video_boost_campaigns_feed_idx
  on public.video_boost_campaigns (status, starts_at, ends_at);
create index if not exists video_boost_campaigns_owner_idx
  on public.video_boost_campaigns (advertiser_id, created_at desc);
create index if not exists video_boost_events_campaign_idx
  on public.video_boost_events (campaign_id, created_at desc);

alter table public.video_boost_plans enable row level security;
alter table public.video_boost_campaigns enable row level security;
alter table public.video_boost_payment_events enable row level security;
alter table public.video_boost_events enable row level security;

drop policy if exists "video boost plans are public" on public.video_boost_plans;
create policy "video boost plans are public" on public.video_boost_plans
  for select to anon, authenticated using (is_active);

drop policy if exists "owners read video boost campaigns" on public.video_boost_campaigns;
create policy "owners read video boost campaigns" on public.video_boost_campaigns
  for select to authenticated using (advertiser_id = auth.uid());

revoke insert, update, delete on public.video_boost_plans from anon, authenticated;
revoke insert, update, delete on public.video_boost_campaigns from anon, authenticated;
revoke all on public.video_boost_payment_events from anon, authenticated;
revoke all on public.video_boost_events from anon, authenticated;

grant select on public.video_boost_plans to anon, authenticated;
grant select on public.video_boost_campaigns to authenticated;

create or replace function public.video_boost_touch_updated_at()
returns trigger language plpgsql set search_path = public as $$
begin
  new.updated_at := now();
  return new;
end;
$$;

drop trigger if exists video_boost_plans_touch on public.video_boost_plans;
create trigger video_boost_plans_touch before update on public.video_boost_plans
for each row execute function public.video_boost_touch_updated_at();

drop trigger if exists video_boost_campaigns_touch on public.video_boost_campaigns;
create trigger video_boost_campaigns_touch before update on public.video_boost_campaigns
for each row execute function public.video_boost_touch_updated_at();

create or replace function public.video_boost_refresh_campaigns()
returns void
language plpgsql
security definer
set search_path = public
as $$
begin
  update public.video_boost_campaigns
     set status = 'completed'
   where status = 'active'
     and ends_at is not null
     and ends_at <= now();
end;
$$;

create or replace function public.video_boost_create_checkout(
  _video_id uuid,
  _plan_code text,
  _idempotency_key uuid
)
returns uuid
language plpgsql
security definer
set search_path = public
as $$
declare
  uid uuid := auth.uid();
  plan public.video_boost_plans%rowtype;
  existing uuid;
  created uuid;
  video_owner uuid;
begin
  if uid is null then raise exception 'unauthorized'; end if;

  select user_id into video_owner from public.social_videos where id = _video_id and is_active = true;
  if video_owner is null or video_owner <> uid then raise exception 'video_not_owned'; end if;

  select id into existing
    from public.video_boost_campaigns
   where advertiser_id = uid and idempotency_key = _idempotency_key;
  if existing is not null then return existing; end if;

  select * into plan
    from public.video_boost_plans
   where code = _plan_code and is_active = true;
  if plan.id is null then raise exception 'invalid_plan'; end if;

  if plan.audience_type = 'business' and not exists (
    select 1 from public.stores s where s.owner_id = uid and s.is_active = true
  ) then
    raise exception 'business_profile_required';
  end if;

  insert into public.video_boost_campaigns (
    advertiser_id, video_id, plan_id, plan_code, campaign_type,
    amount_brl, duration_hours, idempotency_key
  ) values (
    uid, _video_id, plan.id, plan.code, plan.audience_type,
    plan.price_brl, plan.duration_hours, _idempotency_key
  ) returning id into created;

  return created;
end;
$$;

grant execute on function public.video_boost_create_checkout(uuid,text,uuid) to authenticated;

create or replace function public.video_boost_activate_campaign(
  _campaign_id uuid,
  _advertiser_id uuid,
  _provider text,
  _purchase_token_hash text,
  _order_id text
)
returns uuid
language plpgsql
security definer
set search_path = public
as $$
declare
  campaign public.video_boost_campaigns%rowtype;
  existing uuid;
begin
  perform pg_advisory_xact_lock(hashtext('video-boost:' || _campaign_id::text));

  select campaign_id into existing
    from public.video_boost_payment_events
   where provider = _provider and purchase_token_hash = _purchase_token_hash;
  if existing is not null then
    if existing <> _campaign_id then raise exception 'purchase_token_reused'; end if;
    return existing;
  end if;

  select * into campaign from public.video_boost_campaigns where id = _campaign_id for update;
  if campaign.id is null or campaign.advertiser_id <> _advertiser_id then raise exception 'campaign_not_found'; end if;
  if campaign.status <> 'pending_payment' or campaign.payment_status <> 'pending' then
    raise exception 'campaign_not_awaiting_payment';
  end if;

  insert into public.video_boost_payment_events (
    campaign_id, advertiser_id, provider, purchase_token_hash, provider_order_id, amount_brl
  ) values (
    campaign.id, campaign.advertiser_id, _provider, _purchase_token_hash, _order_id, campaign.amount_brl
  );

  update public.video_boost_campaigns
     set payment_status = 'paid',
         payment_provider = _provider,
         payment_reference = _purchase_token_hash,
         payment_order_id = _order_id,
         starts_at = now(),
         ends_at = now() + make_interval(hours => campaign.duration_hours),
         status = 'active'
   where id = campaign.id;

  insert into public.notifications (user_id, title, body, type, link)
  values (
    campaign.advertiser_id,
    'Impulsionamento ativado',
    'Seu vídeo já entrou na rotação de alcance do AfiliShop.',
    'admin',
    '/videos?v=' || campaign.video_id::text
  );

  return campaign.id;
end;
$$;

revoke all on function public.video_boost_activate_campaign(uuid,uuid,text,text,text) from public, anon, authenticated;
grant execute on function public.video_boost_activate_campaign(uuid,uuid,text,text,text) to service_role;

create or replace function public.video_boost_active_for_feed(_limit integer default 12)
returns table (
  campaign_id uuid,
  video_id uuid,
  campaign_type text,
  ends_at timestamptz
)
language plpgsql
security definer
set search_path = public
as $$
begin
  perform public.video_boost_refresh_campaigns();
  return query
  select c.id, c.video_id, c.campaign_type, c.ends_at
    from public.video_boost_campaigns c
    join public.social_videos v on v.id = c.video_id
   where c.status = 'active'
     and c.payment_status = 'paid'
     and c.starts_at <= now()
     and c.ends_at > now()
     and v.is_active = true
   order by c.campaign_type = 'business' desc, c.starts_at asc, c.impressions asc
   limit greatest(1, least(coalesce(_limit, 12), 30));
end;
$$;

grant execute on function public.video_boost_active_for_feed(integer) to anon, authenticated;

create or replace function public.video_boost_record_event(
  _campaign_id uuid,
  _event_type text,
  _dedupe_key text
)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare
  inserted_count integer;
begin
  if _event_type not in ('impression','qualified_view','profile_visit','product_click') then
    raise exception 'invalid_event_type';
  end if;
  if length(trim(_dedupe_key)) < 8 then raise exception 'invalid_dedupe_key'; end if;

  if not exists (
    select 1 from public.video_boost_campaigns c
     where c.id = _campaign_id
       and c.status = 'active'
       and c.payment_status = 'paid'
       and c.starts_at <= now()
       and c.ends_at > now()
  ) then return false; end if;

  insert into public.video_boost_events (campaign_id, event_type, actor_id, dedupe_key)
  values (_campaign_id, _event_type, auth.uid(), _dedupe_key)
  on conflict (campaign_id, event_type, dedupe_key) do nothing;
  get diagnostics inserted_count = row_count;

  if inserted_count = 1 then
    update public.video_boost_campaigns
       set impressions = impressions + case when _event_type = 'impression' then 1 else 0 end,
           qualified_views = qualified_views + case when _event_type = 'qualified_view' then 1 else 0 end,
           profile_visits = profile_visits + case when _event_type = 'profile_visit' then 1 else 0 end,
           product_clicks = product_clicks + case when _event_type = 'product_click' then 1 else 0 end
     where id = _campaign_id;
  end if;

  return inserted_count = 1;
end;
$$;

grant execute on function public.video_boost_record_event(uuid,text,text) to anon, authenticated;

notify pgrst, 'reload schema';
commit;
