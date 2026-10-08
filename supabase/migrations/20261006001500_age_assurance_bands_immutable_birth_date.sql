begin;

-- AfiliShop 1.4.24
-- Age assurance hardening:
-- 1) derive neutral age bands from the declared birth date;
-- 2) keep all <18 declarations restricted;
-- 3) require a compatible trusted Play signal before VERIFIED_18_PLUS;
-- 4) make the first valid declared birth date immutable.
--
-- No raw Google age signal is persisted. Existing account_age_assurance rows
-- and status names remain compatible with the Android 1.4.24 client.

create or replace function public.age_band_from_birth_date(_birth_date date)
returns text
language sql
stable
security definer
set search_path = public
as $$
  select case
    when _birth_date is null then 'unknown'
    when _birth_date > current_date then 'unknown'
    when _birth_date < current_date - interval '125 years' then 'unknown'
    when _birth_date > current_date - interval '13 years' then 'under_13'
    when _birth_date > current_date - interval '18 years' then 'teen_13_17'
    else 'adult_18_plus'
  end;
$$;

revoke all on function public.age_band_from_birth_date(date) from public, anon;
grant execute on function public.age_band_from_birth_date(date) to authenticated, service_role;

create or replace function public.play_age_band(
  _age_lower integer,
  _age_upper integer
)
returns text
language sql
immutable
security definer
set search_path = public
as $$
  select case
    when _age_lower is not null and (_age_lower < 0 or _age_lower > 125) then 'unknown'
    when _age_upper is not null and (_age_upper < 0 or _age_upper > 125) then 'unknown'
    when _age_lower is not null and _age_upper is not null and _age_lower > _age_upper then 'unknown'
    when _age_lower is not null and _age_lower >= 18 then 'adult_18_plus'
    when _age_upper is not null and _age_upper < 13 then 'under_13'
    when _age_lower is not null and _age_lower >= 13
      and _age_upper is not null and _age_upper < 18 then 'teen_13_17'
    -- Any range fully below 18 is restricted even if it spans both minor bands.
    when _age_upper is not null and _age_upper < 18 then 'under_18'
    else 'unknown'
  end;
$$;

revoke all on function public.play_age_band(integer,integer) from public, anon;
grant execute on function public.play_age_band(integer,integer) to authenticated, service_role;

-- Birth date is write-once. A repeated write of the exact same date is
-- idempotent; changing or clearing an already declared date is rejected.
create or replace function public.prevent_declared_birth_date_change()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
  if old.declared_birth_date is not null
     and new.declared_birth_date is distinct from old.declared_birth_date then
    raise exception 'birth_date_immutable' using errcode='22023';
  end if;
  return new;
end;
$$;

revoke all on function public.prevent_declared_birth_date_change()
  from public, anon, authenticated;

drop trigger if exists trg_immutable_declared_birth_date
  on public.account_age_assurance;
create trigger trg_immutable_declared_birth_date
before update of declared_birth_date
on public.account_age_assurance
for each row execute function public.prevent_declared_birth_date_change();

-- New accounts use the same neutral bands. Declared adults are NOT considered
-- verified adults until the trusted Play path confirms them.
create or replace function public.initialize_age_assurance()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  dob date;
  band text;
begin
  begin
    dob := nullif(new.raw_user_meta_data->>'birth_date','')::date;
  exception when others then
    dob := null;
  end;

  band := public.age_band_from_birth_date(dob);
  if band = 'unknown' then dob := null; end if;

  insert into public.account_age_assurance(
    user_id,
    declared_birth_date,
    status,
    updated_at
  )
  values(
    new.id,
    dob,
    case
      when band in ('under_13','teen_13_17') then 'restricted_under_18'
      else 'age_unverified'
    end,
    now()
  )
  on conflict(user_id) do nothing;

  return new;
end;
$$;

revoke all on function public.initialize_age_assurance()
  from public, anon, authenticated;

-- Existing RPC signature is preserved. First valid DOB wins permanently.
create or replace function public.set_declared_birth_date(_birth_date date)
returns text
language plpgsql
security definer
set search_path = public
as $$
declare
  me uuid := auth.uid();
  existing_dob date;
  existing_status text;
  band text;
  next_status text;
begin
  if me is null then
    raise exception 'Authentication required' using errcode='42501';
  end if;

  band := public.age_band_from_birth_date(_birth_date);
  if band = 'unknown' then
    raise exception 'Invalid birth date' using errcode='22023';
  end if;

  select declared_birth_date,status
    into existing_dob,existing_status
    from public.account_age_assurance
   where user_id=me
   for update;

  if found and existing_dob is not null then
    if existing_dob is distinct from _birth_date then
      raise exception 'birth_date_immutable' using errcode='22023';
    end if;

    -- Same DOB is an idempotent retry. Preserve trusted status, but a declared
    -- minor can never be promoted by this client-side RPC.
    if band in ('under_13','teen_13_17') then
      update public.account_age_assurance
         set status='restricted_under_18',
             verified_at=null,
             updated_at=now()
       where user_id=me
         and status <> 'restricted_under_18';
      return 'restricted_under_18';
    end if;

    return coalesce(existing_status,'age_unverified');
  end if;

  next_status := case
    when band in ('under_13','teen_13_17') then 'restricted_under_18'
    else 'age_unverified'
  end;

  insert into public.account_age_assurance(
    user_id,declared_birth_date,status,verification_provider,age_lower,age_upper,
    install_id_hash,verified_at,last_checked_at,updated_at
  )
  values(
    me,_birth_date,next_status,null,null,null,null,null,now(),now()
  )
  on conflict(user_id) do update set
    declared_birth_date = case
      when public.account_age_assurance.declared_birth_date is null
        then excluded.declared_birth_date
      else public.account_age_assurance.declared_birth_date
    end,
    status = case
      when public.account_age_assurance.declared_birth_date is null
        then excluded.status
      else public.account_age_assurance.status
    end,
    verification_provider = case
      when public.account_age_assurance.declared_birth_date is null then null
      else public.account_age_assurance.verification_provider
    end,
    age_lower = null,
    age_upper = null,
    install_id_hash = null,
    verified_at = case
      when public.account_age_assurance.declared_birth_date is null then null
      else public.account_age_assurance.verified_at
    end,
    last_checked_at = now(),
    updated_at = now();

  return next_status;
end;
$$;

revoke all on function public.set_declared_birth_date(date) from public, anon;
grant execute on function public.set_declared_birth_date(date)
  to authenticated, service_role;

-- Trusted Play result uses the stricter of declared age and Play range.
-- NOT_SHARED never unlocks adult access; VERIFICATION_REQUIRED remains locked.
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
  declared_band text;
  google_band text;
  normalized_play_status text := lower(btrim(coalesce(_play_status,'')));
  next_status text;
begin
  if auth.role() <> 'service_role' then
    raise exception 'Service role required' using errcode='42501';
  end if;

  select declared_birth_date
    into dob
    from public.account_age_assurance
   where user_id=_user_id
   for update;

  declared_band := public.age_band_from_birth_date(dob);
  google_band := public.play_age_band(_age_lower,_age_upper);

  next_status := case
    when declared_band in ('under_13','teen_13_17')
      then 'restricted_under_18'
    when declared_band <> 'adult_18_plus'
      then 'age_unverified'
    when normalized_play_status = 'verification_required'
      then 'verification_required'
    when normalized_play_status <> 'shared'
      then 'age_unverified'
    when google_band = 'adult_18_plus'
      then 'verified_18_plus'
    when google_band in ('under_13','teen_13_17','under_18')
      then 'restricted_under_18'
    else 'age_unverified'
  end;

  insert into public.account_age_assurance(
    user_id,status,verification_provider,age_lower,age_upper,install_id_hash,
    verified_at,last_checked_at,updated_at
  )
  values(
    _user_id,
    next_status,
    case
      when normalized_play_status='shared'
        then 'google_play:'||coalesce(nullif(_age_range_source,''),'unknown')
      else 'google_play:'||coalesce(nullif(normalized_play_status,''),'unknown')
    end,
    null,
    null,
    null,
    case when next_status='verified_18_plus' then now() else null end,
    now(),
    now()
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

revoke all on function public.apply_play_age_assurance(
  uuid,text,integer,integer,text,text
) from public, anon, authenticated;
grant execute on function public.apply_play_age_assurance(
  uuid,text,integer,integer,text,text
) to service_role;

-- Normalize any already-declared minors. Adult rows are deliberately not
-- promoted or downgraded here because their existing Play assurance may carry
-- stricter information than the declaration.
update public.account_age_assurance
   set status='restricted_under_18',
       verified_at=null,
       updated_at=now()
 where public.age_band_from_birth_date(declared_birth_date)
       in ('under_13','teen_13_17')
   and status <> 'restricted_under_18';

comment on function public.age_band_from_birth_date(date) is
  'Derives under_13, teen_13_17, adult_18_plus or unknown from the immutable declared birth date.';
comment on function public.play_age_band(integer,integer) is
  'Normalizes trusted Play age bounds for access-control comparison only.';
comment on function public.set_declared_birth_date(date) is
  'Stores the first valid declared birth date. Later changes are rejected.';

notify pgrst,'reload schema';
commit;
