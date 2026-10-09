-- Run only on the separate Supabase bridge project, not on the Lovable database.
create table if not exists public.didit_webhook_events (
  event_id uuid primary key,
  webhook_type text not null,
  session_id uuid,
  vendor_data text,
  status text,
  environment text,
  body_timestamp bigint not null,
  payload_sha256 text not null,
  state text not null default 'processing'
    check (state in ('processing','processed','failed')),
  attempts integer not null default 1 check (attempts > 0),
  first_received_at timestamptz not null default now(),
  last_received_at timestamptz not null default now(),
  processed_at timestamptz,
  last_error text
);

alter table public.didit_webhook_events enable row level security;
revoke all on table public.didit_webhook_events from public, anon, authenticated;
grant select, insert, update on table public.didit_webhook_events to service_role;

create index if not exists didit_webhook_events_session_idx
  on public.didit_webhook_events(session_id, last_received_at desc);

create or replace function public.claim_didit_webhook_event(
  _event_id uuid,
  _webhook_type text,
  _session_id uuid,
  _vendor_data text,
  _status text,
  _environment text,
  _body_timestamp bigint,
  _payload_sha256 text
)
returns text
language plpgsql
security definer
set search_path = public
as $$
declare
  _state text;
  _last_received_at timestamptz;
begin
  insert into public.didit_webhook_events(
    event_id, webhook_type, session_id, vendor_data, status, environment,
    body_timestamp, payload_sha256, state
  )
  values (
    _event_id, _webhook_type, _session_id, _vendor_data, _status, _environment,
    _body_timestamp, _payload_sha256, 'processing'
  )
  on conflict (event_id) do nothing;

  if found then return 'claimed'; end if;

  select state, last_received_at
    into _state, _last_received_at
    from public.didit_webhook_events
   where event_id = _event_id
   for update;

  if _state = 'processed' then
    update public.didit_webhook_events set last_received_at = now()
     where event_id = _event_id;
    return 'duplicate';
  end if;

  if _state = 'processing'
     and _last_received_at > now() - interval '30 seconds' then
    return 'busy';
  end if;

  update public.didit_webhook_events
     set webhook_type = _webhook_type,
         session_id = _session_id,
         vendor_data = _vendor_data,
         status = _status,
         environment = _environment,
         body_timestamp = _body_timestamp,
         payload_sha256 = _payload_sha256,
         state = 'processing',
         attempts = attempts + 1,
         last_received_at = now(),
         last_error = null
   where event_id = _event_id;

  return 'claimed';
end;
$$;

revoke all on function public.claim_didit_webhook_event(
  uuid,text,uuid,text,text,text,bigint,text
) from public, anon, authenticated;
grant execute on function public.claim_didit_webhook_event(
  uuid,text,uuid,text,text,text,bigint,text
) to service_role;
