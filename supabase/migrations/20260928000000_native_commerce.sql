-- Extends the existing AfiliShop database; keeps legacy products, subscriptions,
-- notifications, site_settings and their policies intact.
create extension if not exists pgcrypto;

create table if not exists public.users (
  id uuid primary key references auth.users(id) on delete cascade,
  name text,
  email text,
  mercadopago_user_id text,
  mercadopago_access_token text,
  mercadopago_refresh_token text,
  mercadopago_token_expires_at timestamptz,
  vip_status boolean not null default false,
  vip_expires_at timestamptz,
  created_at timestamptz not null default now()
);
alter table public.users enable row level security;
-- No client policies: payment and OAuth credentials remain service-role-only.
revoke all on public.users from anon, authenticated;

create or replace function public.sync_native_user() returns trigger
language plpgsql security definer set search_path = public, pg_temp as $$
begin
  insert into public.users (id, name, email)
  values (new.id, coalesce(new.raw_user_meta_data->>'display_name', new.raw_user_meta_data->>'name'), new.email)
  on conflict (id) do update set email = excluded.email;
  return new;
end; $$;
drop trigger if exists sync_native_user on auth.users;
create trigger sync_native_user after insert or update of email on auth.users
for each row execute function public.sync_native_user();
insert into public.users (id, name, email)
select id, coalesce(raw_user_meta_data->>'display_name', raw_user_meta_data->>'name'), email
from auth.users on conflict (id) do nothing;

create table if not exists public.store_settings (
  id uuid primary key default gen_random_uuid(),
  primary_color text check (primary_color is null or primary_color ~* '^(#[0-9a-f]{3}([0-9a-f]{3})?|rgb\([0-9, ]+\))$'),
  secondary_color text check (secondary_color is null or secondary_color ~* '^(#[0-9a-f]{3}([0-9a-f]{3})?|rgb\([0-9, ]+\))$'),
  accent_color text check (accent_color is null or accent_color ~* '^(#[0-9a-f]{3}([0-9a-f]{3})?|rgb\([0-9, ]+\))$'),
  logo_url text,
  banner_url text,
  favicon_url text
);
alter table public.store_settings enable row level security;
drop policy if exists "store settings public read" on public.store_settings;
create policy "store settings public read" on public.store_settings for select to anon, authenticated using (true);
grant select on public.store_settings to anon, authenticated;
-- Colors are intentionally NULL until the exact existing OKLCH tokens are converted.
-- The CSS remains the visual source of truth during cutover.

create table if not exists public.transactions (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  plan_id uuid not null references public.subscription_plans(id),
  mercadopago_payment_id text unique,
  amount numeric(12,2) not null check (amount >= 0),
  status text not null default 'pending' check (status in ('pending','approved','rejected','cancelled','refunded','charged_back')),
  payment_method text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create index if not exists transactions_user_created_idx on public.transactions(user_id, created_at desc);
alter table public.transactions enable row level security;
drop policy if exists "own transactions read" on public.transactions;
create policy "own transactions read" on public.transactions for select to authenticated using (user_id = (select auth.uid()));
revoke insert, update, delete on public.transactions from anon, authenticated;

-- Extend the actual catalog instead of replacing its existing fields and data.
alter table public.products add column if not exists affiliate_link text;
alter table public.products add column if not exists video_url text;
alter table public.products add column if not exists category text;
alter table public.products add column if not exists is_vip_exclusive boolean not null default false;
-- Existing products.title/price/image_url and affiliate_url remain canonical.
-- Existing notifications.body and user state tables remain canonical.

create table if not exists public.mp_oauth_states (
  nonce_hash text primary key,
  user_id uuid not null references auth.users(id) on delete cascade,
  expires_at timestamptz not null
);
alter table public.mp_oauth_states enable row level security;
revoke all on public.mp_oauth_states from anon, authenticated;

-- Called only by the server after independently fetching a signed payment from MP.
-- Locks the pre-created transaction and checks its plan, amount and status.
create or replace function public.apply_mercadopago_payment(
  p_transaction_id uuid, p_payment_id text, p_status text,
  p_amount numeric, p_payment_method text
) returns boolean language plpgsql security definer set search_path = public, pg_temp as $$
declare t public.transactions%rowtype; p public.subscription_plans%rowtype;
declare expiry timestamptz;
begin
  if auth.role() <> 'service_role' then raise exception 'service role required'; end if;
  select * into t from public.transactions where id = p_transaction_id for update;
  if not found then raise exception 'unknown transaction'; end if;
  select * into p from public.subscription_plans where id = t.plan_id;
  if not found or p.duration_days is null or p.duration_days <= 0
    or p.price_brl <> p_amount or t.amount <> p_amount then
    raise exception 'payment amount mismatch';
  end if;
  if t.mercadopago_payment_id is not null and t.mercadopago_payment_id <> p_payment_id then
    raise exception 'payment already linked';
  end if;
  if t.status = 'approved' and p_status = 'approved' then return false; end if;
  if t.status = 'approved' and p_status not in ('approved','refunded','charged_back') then return false; end if;
  if t.status in ('refunded','charged_back') then return false; end if;
  if p_status not in ('pending','approved','rejected','cancelled','refunded','charged_back') then
    raise exception 'unsupported status';
  end if;
  update public.transactions set mercadopago_payment_id = p_payment_id,
    status = p_status, payment_method = p_payment_method, updated_at = now()
  where id = t.id;
  if p_status = 'approved' and t.status <> 'approved' then
    expiry := greatest(now(), coalesce((select expires_at from public.user_subscriptions
      where user_id = t.user_id), now())) + make_interval(days => p.duration_days);
    insert into public.user_subscriptions
      (user_id, plan_id, tier, slots_total, slots_used, status, activated_at, expires_at)
    values (t.user_id, p.id, p.tier, p.slots,
      coalesce((select slots_used from public.user_subscriptions where user_id = t.user_id), 0),
      'active', now(), expiry)
    on conflict (user_id) do update set plan_id = excluded.plan_id, tier = excluded.tier,
      slots_total = excluded.slots_total, status = 'active',
      activated_at = now(), expires_at = excluded.expires_at;
    update public.users set vip_status = true, vip_expires_at = expiry where id = t.user_id;
    insert into public.notifications (user_id, title, body, type, link)
      values (t.user_id, 'Plano ativado!', 'Seu pagamento foi confirmado e o VIP está disponível.', 'admin', '/planos');
  elsif p_status in ('refunded','charged_back') and t.status = 'approved' then
    -- Manual review may be needed when other active purchases exist.
    update public.users set vip_status = false, vip_expires_at = now() where id = t.user_id;
    update public.user_subscriptions set status = 'cancelled', expires_at = now()
      where user_id = t.user_id and plan_id = t.plan_id;
  end if;
  return true;
end; $$;
revoke all on function public.apply_mercadopago_payment(uuid,text,text,numeric,text) from public, anon, authenticated;
grant execute on function public.apply_mercadopago_payment(uuid,text,text,numeric,text) to service_role;
