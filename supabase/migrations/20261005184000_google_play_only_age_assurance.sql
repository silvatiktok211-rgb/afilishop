begin;

-- AfiliShop no longer asks users to type a birth date to unlock 18+ features.
-- New accounts start unverified and Google Play Age Signals is the only
-- user-facing verification source. The legacy declared_birth_date column is
-- retained for backward compatibility but is not used to grant/restrict access.

create or replace function public.initialize_age_assurance()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
  insert into public.account_age_assurance(
    user_id,
    status,
    updated_at
  )
  values(
    new.id,
    'age_unverified',
    now()
  )
  on conflict(user_id) do nothing;
  return new;
end;
$$;
revoke all on function public.initialize_age_assurance() from public, anon, authenticated;

-- Older Android builds must not be able to use the manual DOB RPC as an
-- alternative verification path.
revoke execute on function public.set_declared_birth_date(date) from authenticated;
grant execute on function public.set_declared_birth_date(date) to service_role;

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
  next_status text;
begin
  if auth.role() <> 'service_role' then
    raise exception 'Service role required' using errcode='42501';
  end if;

  next_status := case
    when lower(coalesce(_play_status,''))='verification_required'
      then 'verification_required'
    when lower(coalesce(_play_status,''))<>'shared'
      then 'age_unverified'
    when _age_lower is not null and _age_lower >= 18
      then 'verified_18_plus'
    when _age_upper is not null and _age_upper < 18
      then 'restricted_under_18'
    else 'age_unverified'
  end;

  insert into public.account_age_assurance(
    user_id,status,verification_provider,age_lower,age_upper,install_id_hash,
    verified_at,last_checked_at,updated_at
  ) values(
    _user_id,
    next_status,
    case
      when lower(coalesce(_play_status,''))='shared'
        then 'google_play:'||coalesce(_age_range_source,'unknown')
      else 'google_play'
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
revoke all on function public.apply_play_age_assurance(uuid,text,integer,integer,text,text)
  from public, anon, authenticated;
grant execute on function public.apply_play_age_assurance(uuid,text,integer,integer,text,text)
  to service_role;

comment on function public.apply_play_age_assurance(uuid,text,integer,integer,text,text) is
  'Applies Google Play Age Signals only. Manual DOB is not an access-control source.';

notify pgrst,'reload schema';
commit;
