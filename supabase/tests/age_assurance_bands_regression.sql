\set ON_ERROR_STOP on

-- Regression coverage for 20261006001500_age_assurance_bands_immutable_birth_date.sql.
-- Runs only against the isolated fixture database used by CI; never against the
-- Lovable-managed shared database.

insert into auth.users(id, raw_user_meta_data) values
  (
    '40000000-0000-0000-0000-000000000001',
    '{"birth_date":"1990-01-01"}'::jsonb
  ),
  (
    '40000000-0000-0000-0000-000000000002',
    '{}'::jsonb
  ),
  (
    '40000000-0000-0000-0000-000000000003',
    '{}'::jsonb
  );

-- raw_user_meta_data is not the canonical DOB source anymore.
select public.assert_true(
  exists(
    select 1
      from public.account_age_assurance
     where user_id='40000000-0000-0000-0000-000000000001'
       and declared_birth_date is null
       and age_band='unknown'
       and status='age_unverified'
  ),
  'new auth user metadata must not populate canonical birth date'
);

-- Adult: canonical DOB is set once, then Play can verify 18+.
set role authenticated;
select set_config('request.jwt.claim.sub','40000000-0000-0000-0000-000000000001',false);
select set_config('request.jwt.claim.role','authenticated',false);
select public.assert_true(
  public.set_declared_birth_date('1990-01-01'::date)='age_unverified',
  'adult DOB alone must not grant social access'
);
do $$
begin
  begin
    perform public.set_declared_birth_date('1991-01-01'::date);
    raise exception 'ASSERTION FAILED: birth date was changed after lock';
  exception
    when insufficient_privilege then null;
  end;
end;
$$;
reset role;

select set_config('request.jwt.claim.role','service_role',false);
select public.assert_true(
  public.apply_play_age_assurance(
    '40000000-0000-0000-0000-000000000001',
    'shared',18,null,'test',null
  )='verified_18_plus',
  'matching adult DOB and Play range should verify adult'
);
select public.assert_true(
  exists(
    select 1 from public.account_age_assurance
     where user_id='40000000-0000-0000-0000-000000000001'
       and age_band='adult_18_plus'
       and status='verified_18_plus'
       and age_lower is null
       and age_upper is null
       and install_id_hash is null
  ),
  'adult row should persist only normalized minimal age state'
);

-- Child under 13.
set role authenticated;
select set_config('request.jwt.claim.sub','40000000-0000-0000-0000-000000000002',false);
select set_config('request.jwt.claim.role','authenticated',false);
select public.assert_true(
  public.set_declared_birth_date((current_date - interval '8 years')::date)='restricted_under_18',
  'under-13 declaration must restrict immediately'
);
reset role;
select public.assert_true(
  exists(
    select 1 from public.account_age_assurance
     where user_id='40000000-0000-0000-0000-000000000002'
       and age_band='under_13'
       and status='restricted_under_18'
  ),
  'under-13 account should retain distinct normalized band'
);

-- Teen 13-17.
set role authenticated;
select set_config('request.jwt.claim.sub','40000000-0000-0000-0000-000000000003',false);
select set_config('request.jwt.claim.role','authenticated',false);
select public.assert_true(
  public.set_declared_birth_date((current_date - interval '15 years')::date)='restricted_under_18',
  '13-17 declaration must restrict immediately'
);
reset role;
select public.assert_true(
  exists(
    select 1 from public.account_age_assurance
     where user_id='40000000-0000-0000-0000-000000000003'
       and age_band='teen_13_17'
       and status='restricted_under_18'
  ),
  'teen account should retain distinct normalized band'
);

-- More restrictive result wins when declared adult conflicts with Play.
select set_config('request.jwt.claim.role','service_role',false);
select public.assert_true(
  public.apply_play_age_assurance(
    '40000000-0000-0000-0000-000000000001',
    'shared',13,17,'test',null
  )='restricted_under_18',
  'teen Play range must override conflicting adult declaration'
);
select public.assert_true(
  exists(
    select 1 from public.account_age_assurance
     where user_id='40000000-0000-0000-0000-000000000001'
       and age_band='teen_13_17'
       and status='restricted_under_18'
  ),
  'conflict should persist the more restrictive normalized band'
);
