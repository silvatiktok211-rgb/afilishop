-- AfiliShop 1.4.24 — Didit KYC age-assurance backend support.
-- Run this script in the Lovable Cloud SQL editor (project mdfmqslxlpwjczleyfjn).
-- It is additive and does not modify visual/UI resources.

begin;

-- Fail before changing anything if the existing age-assurance installation
-- is incomplete. This script never creates a replacement account database.
do $$
begin
  if to_regclass('public.account_age_assurance') is null or
     to_regprocedure('public.age_band_from_birth_date(date)') is null then
    raise exception 'Install the existing AfiliShop age-assurance prerequisites first.';
  end if;
end;
$$;

-- Every Didit session that is allowed to change AfiliShop access is created by
-- our authenticated backend first. We deliberately do NOT store session_token.
create table if not exists public.didit_verification_sessions (
  session_id uuid primary key,
  user_id uuid not null references auth.users(id) on delete cascade,
  workflow_id text,
  status text not null default 'Not Started',
  environment text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  completed_at timestamptz
);

alter table public.didit_verification_sessions enable row level security;
revoke all on public.didit_verification_sessions from public, anon, authenticated;
grant select, insert, update on public.didit_verification_sessions to service_role;

create index if not exists idx_didit_verification_sessions_user
  on public.didit_verification_sessions(user_id, created_at desc);

-- Durable idempotency/audit ledger. It intentionally stores hashes and routing
-- metadata only, not the raw identity-decision document.
create table if not exists public.didit_webhook_events (
  event_id uuid primary key,
  webhook_type text not null,
  session_id uuid,
  user_id uuid references auth.users(id) on delete set null,
  status text,
  environment text,
  payload_sha256 text not null,
  decision_sha256 text,
  state text not null default 'processing'
    check (state in ('processing','processed','failed')),
  attempts integer not null default 1 check (attempts > 0),
  first_received_at timestamptz not null default now(),
  last_received_at timestamptz not null default now(),
  processed_at timestamptz,
  last_error text
);

alter table public.didit_webhook_events enable row level security;
revoke all on public.didit_webhook_events from public, anon, authenticated;
grant select, insert, update on public.didit_webhook_events to service_role;

create index if not exists idx_didit_webhook_events_session
  on public.didit_webhook_events(session_id, last_received_at desc);

create index if not exists idx_didit_webhook_events_user
  on public.didit_webhook_events(user_id, last_received_at desc)
  where user_id is not null;

create or replace function public.claim_didit_webhook_event(
  _event_id uuid,
  _webhook_type text,
  _session_id uuid,
  _user_id uuid,
  _status text,
  _environment text,
  _payload_sha256 text,
  _decision_sha256 text default null
)
returns text
language plpgsql
security definer
set search_path = public
as $$
declare
  current_state text;
  last_seen timestamptz;
begin
  if auth.role() <> 'service_role' then
    raise exception 'Service role required' using errcode='42501';
  end if;

  insert into public.didit_webhook_events(
    event_id, webhook_type, session_id, user_id, status, environment,
    payload_sha256, decision_sha256, state
  )
  values(
    _event_id, _webhook_type, _session_id, _user_id, _status, _environment,
    _payload_sha256, _decision_sha256, 'processing'
  )
  on conflict(event_id) do nothing;

  if found then
    return 'claimed';
  end if;

  select state, last_received_at
    into current_state, last_seen
    from public.didit_webhook_events
   where event_id = _event_id
   for update;

  if current_state = 'processed' then
    update public.didit_webhook_events
       set last_received_at = now()
     where event_id = _event_id;
    return 'duplicate';
  end if;

  -- A concurrent delivery of the same event is already being processed.
  if current_state = 'processing'
     and last_seen > now() - interval '30 seconds' then
    return 'busy';
  end if;

  update public.didit_webhook_events
     set webhook_type = _webhook_type,
         session_id = _session_id,
         user_id = _user_id,
         status = _status,
         environment = _environment,
         payload_sha256 = _payload_sha256,
         decision_sha256 = _decision_sha256,
         state = 'processing',
         attempts = attempts + 1,
         last_received_at = now(),
         last_error = null
   where event_id = _event_id;

  return 'claimed';
end;
$$;

revoke all on function public.claim_didit_webhook_event(
  uuid,text,uuid,uuid,text,text,text,text
) from public, anon, authenticated;
grant execute on function public.claim_didit_webhook_event(
  uuid,text,uuid,uuid,text,text,text,text
) to service_role;

create or replace function public.apply_didit_age_assurance(
  _user_id uuid,
  _didit_status text,
  _verified_birth_date date default null,
  _session_id uuid default null
)
returns text
language plpgsql
security definer
set search_path = public
as $$
declare
  declared_dob date;
  declared_band text;
  verified_band text;
  normalized_status text := lower(btrim(coalesce(_didit_status,'')));
  next_status text;
begin
  if auth.role() <> 'service_role' then
    raise exception 'Service role required' using errcode='42501';
  end if;

  if _user_id is null or not exists(select 1 from auth.users where id = _user_id) then
    raise exception 'Unknown user' using errcode='22023';
  end if;

  -- Do not trust vendor_data by itself. Only a session created by our own
  -- authenticated session endpoint may change this user's access state.
  if _session_id is null or not exists(
    select 1
      from public.didit_verification_sessions
     where session_id = _session_id
       and user_id = _user_id
  ) then
    raise exception 'Unknown Didit session' using errcode='22023';
  end if;

  select declared_birth_date
    into declared_dob
    from public.account_age_assurance
   where user_id = _user_id
   for update;

  declared_band := public.age_band_from_birth_date(declared_dob);
  verified_band := public.age_band_from_birth_date(_verified_birth_date);

  next_status := case
    when normalized_status = 'approved'
         and verified_band in ('under_13','teen_13_17','age_13_17')
      then 'restricted_under_18'

    -- Preserve the existing safety rule: a previously declared minor cannot
    -- be promoted by a later external signal without a manual review.
    when normalized_status = 'approved'
         and declared_band in ('under_13','teen_13_17','age_13_17')
      then 'restricted_under_18'

    when normalized_status = 'approved'
         and verified_band = 'adult_18_plus'
      then 'verified_18_plus'

    when normalized_status in (
      'declined','in review','in progress','resubmitted','abandoned'
    )
      then 'verification_required'

    when normalized_status in ('expired','kyc expired')
      then 'age_unverified'

    else 'age_unverified'
  end;

  insert into public.account_age_assurance(
    user_id,status,verification_provider,age_lower,age_upper,install_id_hash,
    verified_at,last_checked_at,updated_at
  )
  values(
    _user_id,
    next_status,
    'didit:' || coalesce(nullif(normalized_status,''),'unknown'),
    null,
    null,
    null,
    case when next_status='verified_18_plus' then now() else null end,
    now(),
    now()
  )
  on conflict(user_id) do update set
    status = excluded.status,
    verification_provider = excluded.verification_provider,
    age_lower = null,
    age_upper = null,
    install_id_hash = null,
    verified_at = excluded.verified_at,
    last_checked_at = excluded.last_checked_at,
    updated_at = now();

  update public.didit_verification_sessions
     set status = coalesce(nullif(_didit_status,''), status),
         updated_at = now(),
         completed_at = case
           when normalized_status in ('approved','declined','expired','kyc expired','abandoned')
             then coalesce(completed_at, now())
           else completed_at
         end
   where session_id = _session_id
     and user_id = _user_id;

  return next_status;
end;
$$;

revoke all on function public.apply_didit_age_assurance(
  uuid,text,date,uuid
) from public, anon, authenticated;
grant execute on function public.apply_didit_age_assurance(
  uuid,text,date,uuid
) to service_role;

comment on table public.didit_verification_sessions is
  'Private mapping of AfiliShop users to Didit sessions created by the trusted backend; session tokens are never stored.';
comment on table public.didit_webhook_events is
  'Private Didit delivery ledger used for idempotency and operational audit; no raw identity decision is stored.';
comment on function public.apply_didit_age_assurance(uuid,text,date,uuid) is
  'Applies a server-verified Didit KYC result only when session_id is already bound to that AfiliShop user.';

notify pgrst,'reload schema';
select
  to_regclass('public.didit_verification_sessions') is not null as sessions_ready,
  to_regclass('public.didit_webhook_events') is not null as events_ready,
  to_regprocedure('public.claim_didit_webhook_event(uuid,text,uuid,uuid,text,text,text,text)') is not null as webhook_ready,
  to_regprocedure('public.apply_didit_age_assurance(uuid,text,date,uuid)') is not null as age_result_ready;
commit;


