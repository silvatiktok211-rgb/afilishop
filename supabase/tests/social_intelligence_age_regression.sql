\set ON_ERROR_STOP on

-- Isolated regression checks for AfiliShop 1.4.24 social intelligence + 18+ gate.
-- Requires native_social_fixture.sql plus the 20261005 migrations.

insert into auth.users(id, raw_user_meta_data) values
  ('10000000-0000-0000-0000-000000000001', '{}'::jsonb),
  ('10000000-0000-0000-0000-000000000002', '{}'::jsonb),
  ('10000000-0000-0000-0000-000000000003', '{}'::jsonb);

insert into public.profiles(id,display_name) values
  ('10000000-0000-0000-0000-000000000001','Viewer adult'),
  ('10000000-0000-0000-0000-000000000002','Viewer minor'),
  ('10000000-0000-0000-0000-000000000003','Creator adult');

insert into public.social_videos(
  id,user_id,description,product_title,is_active,created_at
) values
  (
    '20000000-0000-0000-0000-000000000001',
    '10000000-0000-0000-0000-000000000003',
    'Review #tecnologia de celular',
    'Celular teste',
    true,
    now()
  ),
  (
    '20000000-0000-0000-0000-000000000002',
    '10000000-0000-0000-0000-000000000003',
    'Receita #cozinha',
    null,
    true,
    now() - interval '1 hour'
  );

select public.assert_true(
  (select status='age_unverified' from public.account_age_assurance
    where user_id='10000000-0000-0000-0000-000000000001'),
  'new account must start unverified until Google Play responds'
);
select public.assert_true(
  (select status='age_unverified' from public.account_age_assurance
    where user_id='10000000-0000-0000-0000-000000000002'),
  'second new account must also start unverified without manual DOB'
);

-- Read-only browsing remains available: age restriction blocks social writes,
-- not the public playback counter itself.
set role authenticated;
select set_config('request.jwt.claim.sub','10000000-0000-0000-0000-000000000002',false);
select set_config('request.jwt.claim.role','authenticated',false);
select public.assert_true(
  public.record_video_view(
    '20000000-0000-0000-0000-000000000002',
    '30000000-0000-0000-0000-000000000004',
    'feed'
  ),
  'restricted account may still contribute a public playback view in read-only mode'
);
reset role;

-- SECURITY DEFINER endpoints must fail closed even if the Android UI is bypassed.
set role authenticated;
select set_config('request.jwt.claim.sub','10000000-0000-0000-0000-000000000001',false);
select set_config('request.jwt.claim.role','authenticated',false);
do $$
begin
  begin
    perform * from public.vip_get_my_ai_usage();
    raise exception 'ASSERTION FAILED: unverified user called VIP RPC directly';
  exception when insufficient_privilege then null;
  end;
  begin
    perform public.get_creator_vip_analytics(now() - interval '30 days');
    raise exception 'ASSERTION FAILED: unverified user called creator analytics directly';
  exception when insufficient_privilege then null;
  end;
end;
$$;
reset role;

-- Declared DOB is required for comparison, but it never verifies adulthood by itself.
select public.assert_true(
  public.age_band_from_birth_date((current_date - interval '10 years')::date)='under_13',
  '<13 declaration must map to under_13'
);
select public.assert_true(
  public.age_band_from_birth_date((current_date - interval '15 years')::date)='age_13_17',
  '13-17 declaration must map to age_13_17'
);
select public.assert_true(
  public.age_band_from_birth_date((current_date - interval '25 years')::date)='adult_18_plus',
  '18+ declaration must map to adult_18_plus'
);

set role authenticated;
select set_config('request.jwt.claim.sub','10000000-0000-0000-0000-000000000001',false);
select set_config('request.jwt.claim.role','authenticated',false);
select public.assert_true(
  public.set_declared_birth_date(date '1990-01-01')='age_unverified',
  'adult declaration alone must remain unverified'
);
do $$
begin
  begin
    perform public.set_declared_birth_date(date '1991-01-01');
    raise exception 'ASSERTION FAILED: declared birth date changed after first save';
  exception when sqlstate '22023' then null;
  end;
end;
$$;
reset role;

set role authenticated;
select set_config('request.jwt.claim.sub','10000000-0000-0000-0000-000000000002',false);
select set_config('request.jwt.claim.role','authenticated',false);
select public.assert_true(
  public.set_declared_birth_date((current_date - interval '15 years')::date)='restricted_under_18',
  '13-17 declaration must be restricted'
);
reset role;

set role authenticated;
select set_config('request.jwt.claim.sub','10000000-0000-0000-0000-000000000003',false);
select set_config('request.jwt.claim.role','authenticated',false);
select public.assert_true(
  public.set_declared_birth_date(date '1990-01-01')='age_unverified',
  'creator adult declaration must remain unverified until trusted Play confirmation'
);
reset role;

-- Direct REST-equivalent writes remain blocked while age is unverified.
set role authenticated;
select set_config('request.jwt.claim.sub','10000000-0000-0000-0000-000000000001',false);
select set_config('request.jwt.claim.role','authenticated',false);
do $$
begin
  begin
    insert into public.video_likes(video_id,user_id)
    values(
      '20000000-0000-0000-0000-000000000001',
      '10000000-0000-0000-0000-000000000001'
    );
    raise exception 'ASSERTION FAILED: unverified user inserted a like';
  exception
    when insufficient_privilege then null;
  end;
end;
$$;
reset role;

-- A trusted server path applies Google Play Age Signals as the access-control source.
select set_config('request.jwt.claim.role','service_role',false);
select public.assert_true(
  public.apply_play_age_assurance(
    '10000000-0000-0000-0000-000000000001',
    'shared',18,null,'test',null
  )='verified_18_plus',
  '18+ shared Play signal should verify compatible adult'
);
select public.assert_true(
  public.apply_play_age_assurance(
    '10000000-0000-0000-0000-000000000003',
    'shared',18,null,'test',null
  )='verified_18_plus',
  'creator should be verified for creator analytics'
);
select public.assert_true(
  public.apply_play_age_assurance(
    '10000000-0000-0000-0000-000000000001',
    'not_shared',null,null,null,null
  )='age_unverified',
  'NOT_SHARED must never grant adult access'
);
select public.assert_true(
  public.apply_play_age_assurance(
    '10000000-0000-0000-0000-000000000001',
    'verification_required',null,null,null,null
  )='verification_required',
  'VERIFICATION_REQUIRED must keep adult-declared account restricted'
);
select public.assert_true(
  public.apply_play_age_assurance(
    '10000000-0000-0000-0000-000000000001',
    'shared',16,17,'test',null
  )='restricted_under_18',
  'shared Play signal capped below 18 must restrict'
);
select public.assert_true(
  public.apply_play_age_assurance(
    '10000000-0000-0000-0000-000000000001',
    'shared',0,12,'test',null
  )='restricted_under_18',
  'Play under-13 range must restrict'
);
select public.assert_true(
  public.apply_play_age_assurance(
    '10000000-0000-0000-0000-000000000001',
    'shared',18,null,'test',null
  )='verified_18_plus',
  'compatible adult can recover verified access after restrictive checks'
);
select public.assert_true(
  public.apply_play_age_assurance(
    '10000000-0000-0000-0000-000000000002',
    'shared',16,17,'test',null
  )='restricted_under_18',
  'Google Play minor range must restrict social access'
);

-- Verified adult can use the social write path and duplicate membership is impossible.
set role authenticated;
select set_config('request.jwt.claim.sub','10000000-0000-0000-0000-000000000001',false);
select set_config('request.jwt.claim.role','authenticated',false);
insert into public.video_likes(video_id,user_id)
values(
  '20000000-0000-0000-0000-000000000001',
  '10000000-0000-0000-0000-000000000001'
);
insert into public.video_likes(video_id,user_id)
values(
  '20000000-0000-0000-0000-000000000001',
  '10000000-0000-0000-0000-000000000001'
)
on conflict do nothing;

select public.record_video_engagement(
  '20000000-0000-0000-0000-000000000001',
  '30000000-0000-0000-0000-000000000001',
  9000,10000,true,1,false
);
-- Retry the exact same impression: it must update one row, never double-apply affinity.
select public.record_video_engagement(
  '20000000-0000-0000-0000-000000000001',
  '30000000-0000-0000-0000-000000000001',
  9500,10000,true,1,false
);
-- Simulate an automatic loop in the same impression. Raw diagnostic time can
-- increase, but effective quality time must remain capped by duration/replay.
select public.record_video_engagement(
  '20000000-0000-0000-0000-000000000001',
  '30000000-0000-0000-0000-000000000001',
  30000,10000,true,0,false
);
select public.assert_true(
  exists(
    select 1 from public.video_engagement_sessions
     where video_id='20000000-0000-0000-0000-000000000001'
       and impression_id='30000000-0000-0000-0000-000000000001'
       and watch_time_ms=30000
       and effective_watch_time_ms=10000
  ),
  'raw watch time may exceed duration while effective quality time stays capped'
);
reset role;

select public.assert_true(
  (select count(*)=1 from public.video_likes
    where video_id='20000000-0000-0000-0000-000000000001'
      and user_id='10000000-0000-0000-0000-000000000001'),
  'one active like per user/video'
);

-- Public view identity is the playback impression, not elapsed seconds.
set role authenticated;
select set_config('request.jwt.claim.sub','10000000-0000-0000-0000-000000000001',false);
select set_config('request.jwt.claim.role','authenticated',false);
select public.assert_true(
  public.record_video_view(
    '20000000-0000-0000-0000-000000000002',
    '30000000-0000-0000-0000-000000000003',
    'feed'
  ),
  'real playback start should create a public view'
);
select public.assert_true(
  public.record_video_view(
    '20000000-0000-0000-0000-000000000002',
    '30000000-0000-0000-0000-000000000003',
    'feed'
  ),
  'retrying the same impression should be a successful no-op'
);
reset role;
select public.assert_true(
  (select count(*)=1 from public.video_view_events
    where video_id='20000000-0000-0000-0000-000000000002'
      and impression_id='30000000-0000-0000-0000-000000000003'),
  'one public view row per real playback impression'
);
select public.assert_true(
  (select views_count=1 from public.social_videos
    where id='20000000-0000-0000-0000-000000000002'),
  'public view counter should increment once for an idempotent impression'
);
select public.assert_true(
  (select count(*)=1 from public.video_engagement_sessions
    where video_id='20000000-0000-0000-0000-000000000001'
      and impression_id='30000000-0000-0000-0000-000000000001'),
  'engagement retry must stay idempotent'
);

-- Audience analytics are built from durable, deduplicated profile visits and follows.
set role authenticated;
select set_config('request.jwt.claim.sub','10000000-0000-0000-0000-000000000001',false);
select set_config('request.jwt.claim.role','authenticated',false);
select public.assert_true(
  public.record_profile_visit('10000000-0000-0000-0000-000000000003','profile'),
  'verified viewer should record creator profile visit'
);
select public.record_profile_visit('10000000-0000-0000-0000-000000000003','profile');
insert into public.user_follows(follower_id,following_id)
values(
  '10000000-0000-0000-0000-000000000001',
  '10000000-0000-0000-0000-000000000003'
)
on conflict do nothing;
reset role;

set role authenticated;
select set_config('request.jwt.claim.sub','10000000-0000-0000-0000-000000000003',false);
select set_config('request.jwt.claim.role','authenticated',false);
select public.assert_true(
  exists(
    select 1 from public.get_creator_audience_analytics(now() - interval '30 days')
     where profile_visits=1
       and unique_profile_visitors=1
       and followers_gained=1
  ),
  'creator audience analytics should use real profile visits and follows'
);
reset role;


-- User deletion scrubs participant-visible chat data while keeping a private
-- moderation archive inaccessible to normal authenticated clients.
select set_config('request.jwt.claim.role','service_role',false);
insert into public.conversations(
  id,user_a,user_b,status,requested_by,last_message_preview,last_message_at,last_message_sender
) values(
  '40000000-0000-0000-0000-000000000001',
  '10000000-0000-0000-0000-000000000001',
  '10000000-0000-0000-0000-000000000003',
  'accepted',
  '10000000-0000-0000-0000-000000000001',
  'mensagem de teste',
  now(),
  '10000000-0000-0000-0000-000000000001'
);
insert into public.messages(
  id,conversation_id,sender_id,content,created_at
) values(
  '41000000-0000-0000-0000-000000000001',
  '40000000-0000-0000-0000-000000000001',
  '10000000-0000-0000-0000-000000000001',
  'conteúdo moderável original',
  now()
);
select set_config('request.jwt.claim.role','',false);
select set_config('request.jwt.claim.sub','',false);

set role authenticated;
select set_config('request.jwt.claim.sub','10000000-0000-0000-0000-000000000001',false);
select set_config('request.jwt.claim.role','authenticated',false);
select public.assert_true(
  public.delete_own_message('41000000-0000-0000-0000-000000000001'),
  'message owner should be able to delete own message'
);
select public.assert_true(
  exists(
    select 1 from public.messages
     where id='41000000-0000-0000-0000-000000000001'
       and deleted_at is not null
       and content='Mensagem excluída'
       and attachment_url is null
  ),
  'message deletion must scrub participant-facing payload'
);
reset role;

select public.assert_true(
  exists(
    select 1 from public.message_moderation_archive
     where message_id='41000000-0000-0000-0000-000000000001'
       and content='conteúdo moderável original'
  ),
  'message moderation archive should retain the original payload privately'
);
select public.assert_true(
  exists(
    select 1 from public.user_interest_affinity
     where user_id='10000000-0000-0000-0000-000000000001'
       and entity_type in ('creator','hashtag','keyword')
       and signal_count > 0
  ),
  'watch/like behavior should build dynamic observable-entity affinity'
);

-- The personalized feed should return active content without fixed topic scores.
set role authenticated;
select set_config('request.jwt.claim.sub','10000000-0000-0000-0000-000000000001',false);
select set_config('request.jwt.claim.role','authenticated',false);
select public.assert_true(
  exists(
    select 1 from public.get_personalized_video_feed(20,0)
     where video_id='20000000-0000-0000-0000-000000000001'
  ),
  'personalized feed should include eligible active content'
);
reset role;

-- Blocking a creator is a hard exclusion, not merely a small negative ranking signal.
insert into public.blocked_users(blocker_id,blocked_id)
values(
  '10000000-0000-0000-0000-000000000001',
  '10000000-0000-0000-0000-000000000003'
)
on conflict do nothing;

set role authenticated;
select set_config('request.jwt.claim.sub','10000000-0000-0000-0000-000000000001',false);
select set_config('request.jwt.claim.role','authenticated',false);
select public.assert_true(
  not exists(
    select 1
      from public.get_personalized_video_feed(20,0) feed
      join public.social_videos video on video.id=feed.video_id
     where video.user_id='10000000-0000-0000-0000-000000000003'
  ),
  'blocked creators must be absent from personalized feed candidates'
);
reset role;

delete from public.blocked_users
 where blocker_id='10000000-0000-0000-0000-000000000001'
   and blocked_id='10000000-0000-0000-0000-000000000003';

-- A fresh public view creates a short configurable cooldown for the same item.
insert into public.video_view_events(video_id,user_id,impression_id,created_at)
values(
  '20000000-0000-0000-0000-000000000001',
  '10000000-0000-0000-0000-000000000001',
  '30000000-0000-0000-0000-000000000002',
  now()
);
set role authenticated;
select set_config('request.jwt.claim.sub','10000000-0000-0000-0000-000000000001',false);
select set_config('request.jwt.claim.role','authenticated',false);
select public.assert_true(
  not exists(
    select 1 from public.get_personalized_video_feed(20,0)
     where video_id='20000000-0000-0000-0000-000000000001'
  ),
  'recently viewed video should respect feed cooldown'
);
reset role;

-- Creator quality analytics can only expose the current creator's own videos.
set role authenticated;
select set_config('request.jwt.claim.sub','10000000-0000-0000-0000-000000000003',false);
select set_config('request.jwt.claim.role','authenticated',false);
select public.assert_true(
  exists(
    select 1
      from public.get_creator_video_quality_analytics()
     where video_id='20000000-0000-0000-0000-000000000001'
       and sessions=1
       and completions=1
  ),
  'creator analytics should aggregate watch quality from durable sessions'
);
reset role;
