begin;

-- Vitrine patrocinada da área Premium. Toda regra financeira permanece no servidor.
create extension if not exists pgcrypto;

create table if not exists public.sponsored_ad_plans (
  id uuid primary key default gen_random_uuid(),
  code text not null unique,
  name text not null,
  duration_minutes integer not null check (duration_minutes > 0),
  price_brl numeric(10,2) not null check (price_brl >= 0),
  google_play_sku text not null unique,
  badge text,
  is_active boolean not null default true,
  sort_order integer not null default 0,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

insert into public.sponsored_ad_plans
  (code, name, duration_minutes, price_brl, google_play_sku, badge, sort_order)
values
  ('3h',  '3 horas', 180,   4.90, 'sponsored_3h',  null,              10),
  ('24h', '24 horas', 1440, 14.90, 'sponsored_24h', 'Mais escolhido', 20),
  ('3d',  '3 dias',   4320, 34.90, 'sponsored_3d',  null,              30),
  ('7d',  '7 dias',  10080, 69.90, 'sponsored_7d',  'Melhor valor',    40)
on conflict (code) do update set
  name = excluded.name,
  duration_minutes = excluded.duration_minutes,
  google_play_sku = excluded.google_play_sku,
  badge = excluded.badge,
  sort_order = excluded.sort_order,
  updated_at = now();

create table if not exists public.sponsored_ad_settings (
  singleton boolean primary key default true check (singleton),
  max_active integer not null default 5 check (max_active between 1 and 5),
  rotation_seconds integer not null default 8 check (rotation_seconds between 3 and 60),
  updated_at timestamptz not null default now(),
  updated_by uuid references auth.users(id) on delete set null
);

insert into public.sponsored_ad_settings (singleton, max_active, rotation_seconds)
values (true, 5, 8)
on conflict (singleton) do nothing;

create table if not exists public.sponsored_campaigns (
  id uuid primary key default gen_random_uuid(),
  advertiser_id uuid not null references auth.users(id) on delete cascade,
  product_source text not null check (product_source in ('products', 'ml_products')),
  product_id text not null,
  plan_id uuid not null references public.sponsored_ad_plans(id),
  plan_code text not null,
  duration_minutes integer not null check (duration_minutes > 0),
  amount_brl numeric(10,2) not null check (amount_brl >= 0),
  status text not null default 'draft' check (
    status in ('draft','pending_payment','scheduled','active','paused','completed','cancelled','rejected')
  ),
  scheduled_at timestamptz not null,
  starts_at timestamptz,
  ends_at timestamptz,
  reservation_expires_at timestamptz,
  payment_status text not null default 'pending' check (
    payment_status in ('pending','paid','declined','refunded','refund_requested')
  ),
  payment_provider text,
  payment_reference text,
  payment_order_id text,
  idempotency_key uuid not null,
  impressions bigint not null default 0 check (impressions >= 0),
  clicks bigint not null default 0 check (clicks >= 0),
  moderation_reason text,
  approved_by uuid references auth.users(id) on delete set null,
  approved_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  unique (advertiser_id, idempotency_key)
);

create table if not exists public.sponsored_payment_events (
  id uuid primary key default gen_random_uuid(),
  campaign_id uuid not null references public.sponsored_campaigns(id) on delete cascade,
  advertiser_id uuid not null references auth.users(id) on delete cascade,
  provider text not null,
  purchase_token_hash text not null,
  provider_order_id text,
  amount_brl numeric(10,2) not null,
  currency text not null default 'BRL',
  status text not null check (status in ('paid','refunded','refund_requested','voided')),
  raw jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  unique (provider, purchase_token_hash),
  unique (campaign_id)
);

create table if not exists public.sponsored_ad_events (
  id uuid primary key default gen_random_uuid(),
  campaign_id uuid not null references public.sponsored_campaigns(id) on delete cascade,
  event_type text not null check (event_type in ('impression','click')),
  actor_id uuid references auth.users(id) on delete set null,
  dedupe_key text not null,
  created_at timestamptz not null default now(),
  unique (campaign_id, event_type, dedupe_key)
);

create table if not exists public.sponsored_blocked_products (
  product_source text not null check (product_source in ('products', 'ml_products')),
  product_id text not null,
  reason text,
  blocked_by uuid references auth.users(id) on delete set null,
  created_at timestamptz not null default now(),
  primary key (product_source, product_id)
);

create index if not exists sponsored_campaigns_rotation_idx
  on public.sponsored_campaigns (status, starts_at, ends_at);
create index if not exists sponsored_campaigns_owner_idx
  on public.sponsored_campaigns (advertiser_id, created_at desc);
create index if not exists sponsored_events_campaign_idx
  on public.sponsored_ad_events (campaign_id, created_at desc);

alter table public.sponsored_ad_plans enable row level security;
alter table public.sponsored_ad_settings enable row level security;
alter table public.sponsored_campaigns enable row level security;
alter table public.sponsored_payment_events enable row level security;
alter table public.sponsored_ad_events enable row level security;
alter table public.sponsored_blocked_products enable row level security;

drop policy if exists "sponsored plans are public" on public.sponsored_ad_plans;
create policy "sponsored plans are public" on public.sponsored_ad_plans
  for select to anon, authenticated using (is_active);

drop policy if exists "sponsored settings are public" on public.sponsored_ad_settings;
create policy "sponsored settings are public" on public.sponsored_ad_settings
  for select to anon, authenticated using (true);

drop policy if exists "owners read sponsored campaigns" on public.sponsored_campaigns;
create policy "owners read sponsored campaigns" on public.sponsored_campaigns
  for select to authenticated using (advertiser_id = auth.uid());

revoke insert, update, delete on public.sponsored_ad_plans from anon, authenticated;
revoke insert, update, delete on public.sponsored_ad_settings from anon, authenticated;
revoke insert, update, delete on public.sponsored_campaigns from anon, authenticated;
revoke all on public.sponsored_payment_events from anon, authenticated;
revoke all on public.sponsored_ad_events from anon, authenticated;
revoke all on public.sponsored_blocked_products from anon, authenticated;

create or replace function public.sponsored_touch_updated_at()
returns trigger language plpgsql set search_path = public as $$
begin
  new.updated_at := now();
  return new;
end;
$$;

drop trigger if exists sponsored_plans_touch on public.sponsored_ad_plans;
create trigger sponsored_plans_touch before update on public.sponsored_ad_plans
for each row execute function public.sponsored_touch_updated_at();
drop trigger if exists sponsored_campaigns_touch on public.sponsored_campaigns;
create trigger sponsored_campaigns_touch before update on public.sponsored_campaigns
for each row execute function public.sponsored_touch_updated_at();
drop trigger if exists sponsored_payments_touch on public.sponsored_payment_events;
create trigger sponsored_payments_touch before update on public.sponsored_payment_events
for each row execute function public.sponsored_touch_updated_at();

create or replace function public.sponsored_find_next_start(
  p_requested timestamptz,
  p_duration_minutes integer,
  p_exclude_campaign uuid default null
)
returns timestamptz
language plpgsql
security definer
set search_path = public
as $$
declare
  candidate timestamptz := greatest(p_requested, now());
  candidate_end timestamptz;
  overlap_count integer;
  slot_limit integer;
  attempt integer;
begin
  select max_active into slot_limit from public.sponsored_ad_settings where singleton = true;
  slot_limit := coalesce(slot_limit, 5);
  for attempt in 1..200 loop
    candidate_end := candidate + make_interval(mins => p_duration_minutes);
    select count(*)::integer into overlap_count
    from public.sponsored_campaigns c
    where c.id is distinct from p_exclude_campaign
      and (
        c.status in ('scheduled','active','paused')
        or (c.status = 'pending_payment' and c.reservation_expires_at > now())
      )
      and coalesce(c.starts_at, c.scheduled_at) < candidate_end
      and coalesce(c.ends_at, c.scheduled_at + make_interval(mins => c.duration_minutes)) > candidate;

    if overlap_count < slot_limit then return candidate; end if;

    select min(coalesce(c.ends_at, c.scheduled_at + make_interval(mins => c.duration_minutes)))
      into candidate
    from public.sponsored_campaigns c
    where c.id is distinct from p_exclude_campaign
      and (
        c.status in ('scheduled','active','paused')
        or (c.status = 'pending_payment' and c.reservation_expires_at > now())
      )
      and coalesce(c.starts_at, c.scheduled_at) < candidate_end
      and coalesce(c.ends_at, c.scheduled_at + make_interval(mins => c.duration_minutes)) > candidate;
    candidate := coalesce(candidate, candidate_end) + interval '1 second';
  end loop;
  raise exception 'availability_scan_exhausted';
end;
$$;

create or replace function public.sponsored_create_checkout(
  p_user_id uuid,
  p_product_source text,
  p_product_id text,
  p_plan_code text,
  p_scheduled_at timestamptz,
  p_idempotency_key uuid
)
returns uuid
language plpgsql
security definer
set search_path = public
as $$
declare
  selected_plan public.sponsored_ad_plans%rowtype;
  requested_start timestamptz := greatest(p_scheduled_at, now());
  next_start timestamptz;
  existing_id uuid;
  created_id uuid;
  valid_product boolean := false;
begin
  perform pg_advisory_xact_lock(hashtext('afilishop-sponsored-slots'));
  select id into existing_id from public.sponsored_campaigns
    where advertiser_id = p_user_id and idempotency_key = p_idempotency_key;
  if existing_id is not null then return existing_id; end if;

  if public.effective_tier(p_user_id) < 1 then raise exception 'vip_required'; end if;
  if p_scheduled_at > now() + interval '90 days' then raise exception 'schedule_too_far'; end if;

  select * into selected_plan from public.sponsored_ad_plans
    where code = p_plan_code and is_active = true;
  if selected_plan.id is null then raise exception 'invalid_plan'; end if;

  if p_product_source = 'ml_products' then
    select exists(
      select 1 from public.ml_products p
      where p.id::text = p_product_id and p.user_id = p_user_id and p.availability = true
        and coalesce(nullif(trim(p.affiliate_link), ''), nullif(trim(p.original_affiliate_url), '')) is not null
    ) into valid_product;
  elsif p_product_source = 'products' then
    select exists(
      select 1 from public.products p
      where p.id::text = p_product_id and p.created_by = p_user_id
        and coalesce(nullif(trim(p.affiliate_url), ''), nullif(trim(p.original_affiliate_url), '')) is not null
    ) into valid_product;
  end if;
  if not valid_product then raise exception 'invalid_or_foreign_product'; end if;
  if exists (
    select 1 from public.sponsored_blocked_products
    where product_source = p_product_source and product_id = p_product_id
  ) then raise exception 'product_blocked'; end if;

  next_start := public.sponsored_find_next_start(requested_start, selected_plan.duration_minutes, null);
  if next_start > requested_start + interval '2 seconds' then
    raise exception 'slots_full:%', to_char(next_start at time zone 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"');
  end if;

  insert into public.sponsored_campaigns (
    advertiser_id, product_source, product_id, plan_id, plan_code,
    duration_minutes, amount_brl, status, scheduled_at,
    reservation_expires_at, payment_status, payment_provider, idempotency_key
  ) values (
    p_user_id, p_product_source, p_product_id, selected_plan.id, selected_plan.code,
    selected_plan.duration_minutes, selected_plan.price_brl, 'pending_payment', requested_start,
    now() + interval '30 minutes', 'pending', 'google_play', p_idempotency_key
  ) returning id into created_id;
  return created_id;
end;
$$;

create or replace function public.sponsored_activate_campaign(
  p_campaign_id uuid,
  p_user_id uuid,
  p_provider text,
  p_reference text,
  p_token_hash text,
  p_order_id text,
  p_raw jsonb default '{}'::jsonb
)
returns uuid
language plpgsql
security definer
set search_path = public
as $$
declare
  campaign public.sponsored_campaigns%rowtype;
  existing_campaign uuid;
  actual_start timestamptz;
begin
  perform pg_advisory_xact_lock(hashtext('afilishop-sponsored-slots'));
  select campaign_id into existing_campaign from public.sponsored_payment_events
    where provider = p_provider and purchase_token_hash = p_token_hash;
  if existing_campaign is not null then
    if existing_campaign <> p_campaign_id then raise exception 'purchase_token_reused'; end if;
    return existing_campaign;
  end if;

  select * into campaign from public.sponsored_campaigns where id = p_campaign_id for update;
  if campaign.id is null or campaign.advertiser_id <> p_user_id then raise exception 'campaign_not_found'; end if;
  if campaign.status <> 'pending_payment' or campaign.payment_status <> 'pending' then
    raise exception 'campaign_not_awaiting_payment';
  end if;

  actual_start := public.sponsored_find_next_start(greatest(campaign.scheduled_at, now()), campaign.duration_minutes, campaign.id);
  insert into public.sponsored_payment_events (
    campaign_id, advertiser_id, provider, purchase_token_hash, provider_order_id,
    amount_brl, status, raw
  ) values (
    campaign.id, campaign.advertiser_id, p_provider, p_token_hash, p_order_id,
    campaign.amount_brl, 'paid', p_raw
  );

  update public.sponsored_campaigns set
    payment_status = 'paid',
    payment_provider = p_provider,
    payment_reference = p_reference,
    payment_order_id = p_order_id,
    starts_at = actual_start,
    ends_at = actual_start + make_interval(mins => campaign.duration_minutes),
    status = case when actual_start <= now() + interval '5 seconds' then 'active' else 'scheduled' end,
    reservation_expires_at = null
  where id = campaign.id;

  insert into public.notifications (user_id, title, body, type, link)
  values (
    campaign.advertiser_id,
    'Destaque confirmado',
    case when actual_start <= now() + interval '5 seconds'
      then 'Seu produto já está participando da rotação patrocinada.'
      else 'Pagamento confirmado. Seu anúncio está agendado.' end,
    'admin',
    '/vip/meus-anuncios'
  );
  return campaign.id;
end;
$$;

create or replace function public.sponsored_refresh_campaigns()
returns void
language plpgsql
security definer
set search_path = public
as $$
begin
  update public.sponsored_campaigns set status = 'cancelled', payment_status = 'declined',
    moderation_reason = coalesce(moderation_reason, 'Reserva de pagamento expirada')
  where status = 'pending_payment' and reservation_expires_at <= now();

  update public.sponsored_campaigns set status = 'completed'
  where status in ('active','scheduled','paused') and ends_at <= now();

  update public.sponsored_campaigns set status = 'active'
  where status = 'scheduled' and payment_status = 'paid' and starts_at <= now() and ends_at > now();

  update public.sponsored_campaigns set status = 'paused', moderation_reason = 'Acesso VIP encerrado'
  where status in ('active','scheduled') and public.effective_tier(advertiser_id) < 1;

  update public.sponsored_campaigns c set status = 'cancelled', moderation_reason = 'Produto removido ou inativo'
  where c.status in ('active','scheduled','paused') and (
    (c.product_source = 'ml_products' and not exists (
      select 1 from public.ml_products p where p.id::text = c.product_id and p.availability = true
    ))
    or (c.product_source = 'products' and not exists (
      select 1 from public.products p where p.id::text = c.product_id
    ))
  );

  update public.sponsored_campaigns c set status = 'rejected', moderation_reason = 'Produto bloqueado pela administração'
  where c.status in ('active','scheduled','paused') and exists (
    select 1 from public.sponsored_blocked_products b
    where b.product_source = c.product_source and b.product_id = c.product_id
  );
end;
$$;

create or replace function public.sponsored_count_event()
returns trigger language plpgsql set search_path = public as $$
begin
  if new.event_type = 'impression' then
    update public.sponsored_campaigns set impressions = impressions + 1 where id = new.campaign_id;
  elsif new.event_type = 'click' then
    update public.sponsored_campaigns set clicks = clicks + 1 where id = new.campaign_id;
  end if;
  return new;
end;
$$;

drop trigger if exists sponsored_event_counter on public.sponsored_ad_events;
create trigger sponsored_event_counter after insert on public.sponsored_ad_events
for each row execute function public.sponsored_count_event();

revoke all on function public.sponsored_find_next_start(timestamptz, integer, uuid) from public, anon, authenticated;
revoke all on function public.sponsored_create_checkout(uuid, text, text, text, timestamptz, uuid) from public, anon, authenticated;
revoke all on function public.sponsored_activate_campaign(uuid, uuid, text, text, text, text, jsonb) from public, anon, authenticated;
revoke all on function public.sponsored_refresh_campaigns() from public, anon, authenticated;
grant execute on function public.sponsored_find_next_start(timestamptz, integer, uuid) to service_role;
grant execute on function public.sponsored_create_checkout(uuid, text, text, text, timestamptz, uuid) to service_role;
grant execute on function public.sponsored_activate_campaign(uuid, uuid, text, text, text, text, jsonb) to service_role;
grant execute on function public.sponsored_refresh_campaigns() to service_role;

notify pgrst, 'reload schema';

commit;
