begin;

-- AfiliShop age-assurance hardening.
-- IMPORTANT: this migration adapts the existing public.account_age_assurance
-- structure. It does not create a replacement age system and must be applied to
-- the Lovable-managed shared database before the prepared Android flow is shipped.

do $$
begin
  if to_regclass('public.account_age_assurance') is null then
    raise exception 'account_age_assurance must exist before this migration';
  end if;
end $$;

alter table public.account_age_assurance
  add column if not exists age_band text,
  add column if not exists declared_birth_date_locked_at timestamptz;

do $$
begin
  if not exists (
    select 1
      from pg_constraint
     where conrelid='public.account_age_assurance'::regclass
       and conname='account_age_assurance_age_band_check'
  ) then
    alter table public.account_age_assurance
      add constraint account_age_assurance_age_band_check
      check (age_band is null or age_band in (
        'unknown','under_13','teen_13_17','adult_18_plus'
      ));
  end if;
end $$;

-- Backfill the new band from the canonical declared birth date already stored in
-- account_age_assurance. raw_user_meta_data is intentionally not consulted.
update public.account_age_assurance
   set age_band = case
         when declared_birth_date is null then
           case
             when status='verified_18_plus' then 'adult_18_plus'
             else 'unknown'
           end
         when declared_birth_date > current_date - interval '13 years'
           then 'under_13'
         when declared_birth_date > current_date - interval '18 years'
           then 'teen_13_17'
         else 'adult_18_plus'
       end,
       declared_birth_date_locked_at = case
         when declared_birth_date is not null
           then coalesce(declared_birth_date_locked_at, updated_at, now())
         else declared_birth_date_locked_at
       end
 where age_band is null
    or declared_birth_date_locked_at is null;

-- Fail closed for records whose canonical DOB conflicts with an old adult state.
update public.account_age_assurance
   set status='restricted_under_18',
       verified_at=null,
       updated_at=now()
 where age_band in ('under_13','teen_13_17')
   and status <> 'restricted_under_18';

-- A previously verified row without a canonical DOB must provide one before
-- continuing under the new combined DOB + Play flow.
update public.account_age_assurance
   set status='age_unverified',
       age_band='unknown',
       verified_at=null,
       updated_at=now()
 where declared_birth_date is null
   and status='verified_18_plus';

-- New auth users receive an empty assurance row only. User metadata is not an
-- authoritative age source and is never copied into declared_birth_date.
create or replace function public.initialize_age_assurance()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
  insert into public.account_age_assurance(
    user_id,status,age_band,updated_at
  ) values (
    new.id,'age_unverified','unknown',now()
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

-- The declared birth date can be set once. Re-sending the same value is
-- idempotent; changing it requires a future audited support/admin path rather
-- than a client RPC.
create or replace function public.set_declared_birth_date(_birth_date date)
returns text
language plpgsql
security definer
set search_path = public
as $$
declare
  me uuid := auth.uid();
  existing_dob date;
  current_status text;
  next_band text;
  next_status text;
begin
  if me is null then
    raise exception 'Authentication required' using errcode='42501';
  end if;
  if _birth_date is null
     or _birth_date > current_date
     or _birth_date < current_date - interval '125 years' then
    raise exception 'Invalid birth date' using errcode='22023';
  end if;

  insert into public.account_age_assurance(user_id,status,age_band,updated_at)
  values(me,'age_unverified','unknown',now())
  on conflict(user_id) do nothing;

  select declared_birth_date,status
    into existing_dob,current_status
    from public.account_age_assurance
   where user_id=me
   for update;

  if existing_dob is not null then
    if existing_dob <> _birth_date then
      raise exception 'birth_date_locked' using errcode='42501';
    end if;
    return current_status;
  end if;

  next_band := case
    when _birth_date > current_date - interval '13 years' then 'under_13'
    when _birth_date > current_date - interval '18 years' then 'teen_13_17'
    else 'adult_18_plus'
  end;

  next_status := case
    when next_band in ('under_13','teen_13_17') then 'restricted_under_18'
    when current_status='verified_18_plus' then 'verified_18_plus'
    else 'age_unverified'
  end;

  update public.account_age_assurance
     set declared_birth_date=_birth_date,
         declared_birth_date_locked_at=now(),
         age_band=next_band,
         status=next_status,
         verified_at=case
           when next_status='verified_18_plus' then coalesce(verified_at,now())
           else null
         end,
         last_checked_at=now(),
         updated_at=now()
   where user_id=me;

  return next_status;
end;
$$;
revoke all on function public.set_declared_birth_date(date) from public, anon;
grant execute on function public.set_declared_birth_date(date) to authenticated;

-- Combine canonical DOB and Google Play age range using the more restrictive
-- result. Raw Google age values remain transient and are not persisted.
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
  declared_band text := 'unknown';
  play_band text := 'unknown';
  effective_band text := 'unknown';
  normalized_play_status text := lower(coalesce(_play_status,''));
  next_status text := 'age_unverified';
begin
  if auth.role() <> 'service_role' then
    raise exception 'Service role required' using errcode='42501';
  end if;

  select declared_birth_date into dob
    from public.account_age_assurance
   where user_id=_user_id;

  declared_band := case
    when dob is null then 'unknown'
    when dob > current_date - interval '13 years' then 'under_13'
    when dob > current_date - interval '18 years' then 'teen_13_17'
    else 'adult_18_plus'
  end;

  if normalized_play_status='shared' then
    play_band := case
      when _age_upper is not null and _age_upper < 13 then 'under_13'
      when _age_upper is not null and _age_upper < 18
           and coalesce(_age_lower,13) >= 13 then 'teen_13_17'
      when _age_lower is not null and _age_lower >= 18 then 'adult_18_plus'
      else 'unknown'
    end;
  end if;

  effective_band := case
    when declared_band='under_13' or play_band='under_13' then 'under_13'
    when declared_band='teen_13_17' or play_band='teen_13_17' then 'teen_13_17'
    when declared_band='adult_18_plus' and play_band='adult_18_plus' then 'adult_18_plus'
    when declared_band='adult_18_plus' then 'adult_18_plus'
    else 'unknown'
  end;

  next_status := case
    when effective_band in ('under_13','teen_13_17') then 'restricted_under_18'
    when dob is null then 'age_unverified'
    when normalized_play_status='verification_required' then 'verification_required'
    when normalized_play_status<>'shared' then 'age_unverified'
    when declared_band='adult_18_plus' and play_band='adult_18_plus'
      then 'verified_18_plus'
    else 'verification_required'
  end;

  insert into public.account_age_assurance(
    user_id,status,age_band,verification_provider,age_lower,age_upper,
    install_id_hash,verified_at,last_checked_at,updated_at
  ) values(
    _user_id,next_status,effective_band,
    case
      when normalized_play_status='shared'
        then 'google_play:'||coalesce(_age_range_source,'unknown')
      else 'google_play'
    end,
    null,null,null,
    case when next_status='verified_18_plus' then now() else null end,
    now(),now()
  )
  on conflict(user_id) do update set
    status=excluded.status,
    age_band=excluded.age_band,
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

-- Access remains fail-closed: only a verified adult gets social/creator/financial
-- write access. The age_band exists to distinguish under-13 from 13-17 safely.
create or replace function public.social_features_allowed(_user_id uuid)
returns boolean
language sql
stable
security definer
set search_path = public
as $$
  select coalesce((
    select status='verified_18_plus'
      from public.account_age_assurance
     where user_id=_user_id
       and (
         auth.role()='service_role'
         or (auth.uid() is not null and auth.uid()=_user_id)
       )
  ),false);
$$;
revoke all on function public.social_features_allowed(uuid) from public, anon;
grant execute on function public.social_features_allowed(uuid)
  to authenticated, service_role;

notify pgrst,'reload schema';
commit;
