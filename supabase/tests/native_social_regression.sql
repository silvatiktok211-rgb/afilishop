\set ON_ERROR_STOP on

-- These legacy social-regression actors are adults. The 18+ gate is tested
-- separately; here we verify that existing social/moderation behavior still
-- works after the gate is enabled.
INSERT INTO auth.users(id,raw_user_meta_data) VALUES
 ('00000000-0000-0000-0000-000000000001','{"birth_date":"1990-01-01"}'::jsonb),
 ('00000000-0000-0000-0000-000000000002','{"birth_date":"1991-01-01"}'::jsonb),
 ('00000000-0000-0000-0000-000000000003','{"birth_date":"1988-01-01"}'::jsonb),
 ('00000000-0000-0000-0000-000000000004','{"birth_date":"1992-01-01"}'::jsonb);

SELECT set_config('request.jwt.claim.role','service_role',false);
SELECT public.apply_play_age_assurance('00000000-0000-0000-0000-000000000001','shared',18,null,'fixture',null);
SELECT public.apply_play_age_assurance('00000000-0000-0000-0000-000000000002','shared',18,null,'fixture',null);
SELECT public.apply_play_age_assurance('00000000-0000-0000-0000-000000000003','shared',18,null,'fixture',null);
SELECT public.apply_play_age_assurance('00000000-0000-0000-0000-000000000004','shared',18,null,'fixture',null);

INSERT INTO public.profiles(id,display_name) VALUES
 ('00000000-0000-0000-0000-000000000001','Alice'),
 ('00000000-0000-0000-0000-000000000002','Bruno'),
 ('00000000-0000-0000-0000-000000000003','Administrador'),
 ('00000000-0000-0000-0000-000000000004','Conta moderada');
INSERT INTO public.user_roles VALUES ('00000000-0000-0000-0000-000000000003','admin');
INSERT INTO public.social_videos(id,user_id,description) VALUES ('10000000-0000-0000-0000-000000000001','00000000-0000-0000-0000-000000000001','Vídeo');
INSERT INTO public.video_comments(id,video_id,user_id,content,likes_count) VALUES
 ('20000000-0000-0000-0000-000000000001','10000000-0000-0000-0000-000000000001','00000000-0000-0000-0000-000000000001','Original',987);
INSERT INTO public.conversations(id,user_a,user_b,unread_b) VALUES
 ('30000000-0000-0000-0000-000000000001','00000000-0000-0000-0000-000000000001','00000000-0000-0000-0000-000000000002',1);
INSERT INTO public.messages(id,conversation_id,sender_id,content,likes_count) VALUES
 ('40000000-0000-0000-0000-000000000001','30000000-0000-0000-0000-000000000001','00000000-0000-0000-0000-000000000001','Olá',987);
INSERT INTO public.conversations(id,user_a,user_b,status,requested_by) VALUES
 ('30000000-0000-0000-0000-000000000002','00000000-0000-0000-0000-000000000001','00000000-0000-0000-0000-000000000004','pending','00000000-0000-0000-0000-000000000001');
SELECT public.assert_true((SELECT likes_count = 0 FROM public.video_comments),'cannot seed fake comment likes');
SELECT public.assert_true((SELECT likes_count = 0 FROM public.messages),'cannot seed fake message likes');
SELECT set_config('request.jwt.claim.role','',false);
SET ROLE authenticated;
SELECT set_config('request.jwt.claim.role','authenticated',false);
SELECT set_config('request.jwt.claim.sub','00000000-0000-0000-0000-000000000002',false);
SELECT public.set_social_follow('00000000-0000-0000-0000-000000000001',true);
SELECT public.set_social_follow('00000000-0000-0000-0000-000000000001',true);
SELECT public.assert_true((SELECT count(*) = 1 FROM public.social_users_get('00000000-0000-0000-0000-000000000002',false)),'social list and idempotent follow');
SELECT public.mark_conversation_read('30000000-0000-0000-0000-000000000001');
SELECT public.assert_true((SELECT unread_b = 0 FROM public.conversations),'inbox count cleared');
SELECT public.assert_true((SELECT read_at IS NOT NULL FROM public.messages),'receipt persisted');

SELECT public.assert_true(
  public.set_conversation_hidden('30000000-0000-0000-0000-000000000001',true),
  'participant can remove conversation from own inbox'
);
SELECT public.assert_true(
  EXISTS(
    SELECT 1 FROM public.conversation_user_states
     WHERE conversation_id='30000000-0000-0000-0000-000000000001'
       AND user_id='00000000-0000-0000-0000-000000000002'
       AND hidden_at IS NOT NULL
  ),
  'conversation deletion is stored per user'
);
SELECT public.assert_true(
  EXISTS(
    SELECT 1 FROM public.messages
     WHERE id='40000000-0000-0000-0000-000000000001'
  ),
  'inbox deletion must preserve shared message history for safety/moderation'
);
SELECT public.assert_true(
  public.set_conversation_hidden('30000000-0000-0000-0000-000000000001',false),
  'participant can intentionally reopen a hidden conversation'
);
SELECT public.assert_true(
  NOT EXISTS(
    SELECT 1 FROM public.conversation_user_states
     WHERE conversation_id='30000000-0000-0000-0000-000000000001'
       AND user_id='00000000-0000-0000-0000-000000000002'
  ),
  'reopened conversation clears per-user hidden state'
);
SELECT * FROM public.set_social_like('video','20000000-0000-0000-0000-000000000001',true);
SELECT * FROM public.set_social_like('video','20000000-0000-0000-0000-000000000001',true);
SELECT public.assert_true((SELECT likes_count = 1 FROM public.video_comments),'idempotent like');
SELECT * FROM public.set_social_like('video','20000000-0000-0000-0000-000000000001',false);
SELECT public.assert_true((SELECT likes_count = 0 FROM public.video_comments),'unlike cannot go negative');
SELECT * FROM public.set_social_like('message','40000000-0000-0000-0000-000000000001',true);
SELECT public.assert_true((SELECT liked AND likes_count = 1 FROM public.social_likes_get('message',ARRAY['40000000-0000-0000-0000-000000000001'::uuid])),'message reaction');
DO $$ BEGIN
  BEGIN PERFORM public.edit_social_text('video','20000000-0000-0000-0000-000000000001','Forged');
    RAISE EXCEPTION 'Non-owner edit accepted'; EXCEPTION WHEN insufficient_privilege THEN NULL; END;
  BEGIN PERFORM public.edit_social_text('message','40000000-0000-0000-0000-000000000001','Forged');
    RAISE EXCEPTION 'Non-owner message edit accepted'; EXCEPTION WHEN insufficient_privilege THEN NULL; END;
  BEGIN PERFORM public.admin_moderate_user('00000000-0000-0000-0000-000000000001','ban','');
    RAISE EXCEPTION 'Non-admin moderation accepted'; EXCEPTION WHEN insufficient_privilege THEN NULL; END;
END $$;
SELECT set_config('request.jwt.claim.sub','00000000-0000-0000-0000-000000000001',false);

-- Requester gets exactly one intro message while pending.
INSERT INTO public.messages(id,conversation_id,sender_id,content)
VALUES(
  '40000000-0000-0000-0000-000000000002',
  '30000000-0000-0000-0000-000000000002',
  '00000000-0000-0000-0000-000000000001',
  'Oi, gostaria de conversar.'
);
DO $$
BEGIN
  BEGIN
    INSERT INTO public.messages(id,conversation_id,sender_id,content)
    VALUES(
      '40000000-0000-0000-0000-000000000003',
      '30000000-0000-0000-0000-000000000002',
      '00000000-0000-0000-0000-000000000001',
      'Segunda mensagem não pode.'
    );
    RAISE EXCEPTION 'ASSERTION FAILED: requester sent a second pending intro';
  EXCEPTION WHEN insufficient_privilege THEN NULL;
  END;
  BEGIN
    UPDATE public.conversations
       SET status='accepted'
     WHERE id='30000000-0000-0000-0000-000000000002';
    RAISE EXCEPTION 'ASSERTION FAILED: requester self-accepted message request';
  EXCEPTION WHEN insufficient_privilege THEN NULL;
  END;
END $$;
SELECT set_config('request.jwt.claim.sub','00000000-0000-0000-0000-000000000004',false);
DO $$
BEGIN
  BEGIN
    INSERT INTO public.messages(id,conversation_id,sender_id,content)
    VALUES(
      '40000000-0000-0000-0000-000000000004',
      '30000000-0000-0000-0000-000000000002',
      '00000000-0000-0000-0000-000000000004',
      'Resposta antes de aceitar não pode.'
    );
    RAISE EXCEPTION 'ASSERTION FAILED: recipient replied before accepting';
  EXCEPTION WHEN insufficient_privilege THEN NULL;
  END;
END $$;
SELECT public.assert_true(
  (SELECT count(*)=1 FROM public.messages
   WHERE conversation_id='30000000-0000-0000-0000-000000000002'),
  'pending request must contain exactly one requester intro'
);
SELECT public.accept_conversation('30000000-0000-0000-0000-000000000002');
SELECT public.assert_true(
  (SELECT status='accepted' FROM public.conversations
   WHERE id='30000000-0000-0000-0000-000000000002'),
  'recipient should be able to accept pending request'
);
INSERT INTO public.messages(id,conversation_id,sender_id,content)
VALUES(
  '40000000-0000-0000-0000-000000000005',
  '30000000-0000-0000-0000-000000000002',
  '00000000-0000-0000-0000-000000000004',
  'Agora posso responder.'
);
SELECT public.assert_true(
  (SELECT count(*)=2 FROM public.messages
   WHERE conversation_id='30000000-0000-0000-0000-000000000002'),
  'accepted conversation should allow recipient reply'
);
SELECT set_config('request.jwt.claim.sub','00000000-0000-0000-0000-000000000001',false);

DO $$ BEGIN
  BEGIN UPDATE public.video_comments SET likes_count = 987;
    RAISE EXCEPTION 'Forged comment count accepted'; EXCEPTION WHEN insufficient_privilege THEN NULL; END;
  BEGIN UPDATE public.messages SET likes_count = 987;
    RAISE EXCEPTION 'Forged message count accepted'; EXCEPTION WHEN insufficient_privilege THEN NULL; END;
END $$;
SELECT public.edit_social_text('video','20000000-0000-0000-0000-000000000001','Corrigido');
SELECT public.edit_social_text('message','40000000-0000-0000-0000-000000000001','Corrigido');
SELECT public.assert_true((SELECT content = 'Corrigido' AND edited_at IS NOT NULL FROM public.messages),'owner can edit message');
SELECT set_config('request.jwt.claim.sub','00000000-0000-0000-0000-000000000004',false);
DO $$ BEGIN
  BEGIN PERFORM * FROM public.social_likes_get('message',ARRAY['40000000-0000-0000-0000-000000000001'::uuid]);
    -- The read endpoint must return zero private messages to outsiders.
    IF FOUND THEN RAISE EXCEPTION 'Private reaction leaked'; END IF;
  END;
  BEGIN PERFORM * FROM public.set_social_like('message','40000000-0000-0000-0000-000000000001',true);
    RAISE EXCEPTION 'Outsider message reaction accepted'; EXCEPTION WHEN insufficient_privilege THEN NULL; END;
END $$;
SELECT set_config('request.jwt.claim.sub','00000000-0000-0000-0000-000000000003',false);
SELECT public.assert_true((SELECT count(*) > 0 FROM public.admin_user_history('00000000-0000-0000-0000-000000000001')),'administrator can query account history');
SELECT public.admin_moderate_user('00000000-0000-0000-0000-000000000004','pause','Teste');
SELECT set_config('request.jwt.claim.sub','00000000-0000-0000-0000-000000000004',false);
DO $$ BEGIN
  BEGIN INSERT INTO public.social_videos(id,user_id) VALUES (gen_random_uuid(),auth.uid());
    RAISE EXCEPTION 'Paused account published'; EXCEPTION WHEN insufficient_privilege THEN NULL; END;
END $$;
UPDATE public.profiles SET posting_paused = false WHERE id = auth.uid();
SELECT public.assert_true((SELECT posting_paused FROM public.profiles WHERE id = auth.uid()),'cannot unpause yourself');
RESET ROLE;
SELECT set_config('request.jwt.claim.sub','',false);
DO $$ BEGIN
  BEGIN INSERT INTO public.social_videos(id,user_id) VALUES (gen_random_uuid(),'00000000-0000-0000-0000-000000000004');
    RAISE EXCEPTION 'Background service published for paused account'; EXCEPTION WHEN insufficient_privilege THEN NULL; END;
END $$;
SET ROLE authenticated;
SELECT set_config('request.jwt.claim.sub','00000000-0000-0000-0000-000000000003',false);
SELECT public.admin_moderate_user('00000000-0000-0000-0000-000000000004','ban','Teste');
SELECT set_config('request.jwt.claim.sub','00000000-0000-0000-0000-000000000004',false);
SELECT public.assert_true(NOT public.account_is_active(auth.uid()),'ban enforced');
DO $$ BEGIN
  BEGIN PERFORM public.app_activity(); RAISE EXCEPTION 'Banned account awarded XP'; EXCEPTION WHEN insufficient_privilege THEN NULL; END;
END $$;
SELECT set_config('request.jwt.claim.sub','00000000-0000-0000-0000-000000000003',false);
SELECT public.admin_moderate_user('00000000-0000-0000-0000-000000000004','unban','Teste');
SELECT public.admin_moderate_user('00000000-0000-0000-0000-000000000004','resume','Teste');
SELECT public.admin_deactivate_video('10000000-0000-0000-0000-000000000001');
SELECT set_config('request.jwt.claim.sub','00000000-0000-0000-0000-000000000001',false);
UPDATE public.social_videos SET is_active = true, moderation_disabled = false;
SELECT public.assert_true((SELECT NOT is_active AND moderation_disabled FROM public.social_videos),'owner cannot reactivate moderated video');
SELECT public.app_activity(); SELECT public.app_activity();
RESET ROLE;
SELECT public.assert_true((SELECT count(*) = 1 FROM profile_frames_private.xp_events WHERE kind = 'login' AND user_id = '00000000-0000-0000-0000-000000000001'),'login XP deduplicated');
UPDATE profile_frames_private.progress SET xp = 100, last_activity_at = now() - interval '4 days' WHERE user_id = '00000000-0000-0000-0000-000000000001';
INSERT INTO profile_frames_private.selections VALUES ('00000000-0000-0000-0000-000000000001','fire',now());
SELECT public.assert_true((SELECT level = 2 AND NOT benefits_active AND selected_frame_id IS NULL FROM public.profile_frames_get(ARRAY['00000000-0000-0000-0000-000000000001'::uuid])),'four days pauses cosmetics without losing level');
SET ROLE authenticated;
SELECT set_config('request.jwt.claim.sub','00000000-0000-0000-0000-000000000001',false);
SELECT public.app_activity();
SELECT public.assert_true((SELECT level = 2 AND benefits_active AND selected_frame_id = 'fire' FROM public.profile_frames_get(ARRAY[auth.uid()])),'return restores selection and XP');
DO $$ BEGIN
  BEGIN PERFORM * FROM public.profile_frame_select('wolf'); RAISE EXCEPTION 'Locked frame accepted'; EXCEPTION WHEN insufficient_privilege THEN NULL; END;
END $$;
SELECT set_config('request.jwt.claim.sub','00000000-0000-0000-0000-000000000003',false);
SELECT public.assert_true((SELECT level = 4 FROM public.profile_frame_select('wolf')),'admin has all frames');
RESET ROLE;
-- Recommendation data: a viewed category and four relevant recent products.
INSERT INTO public.categories(id,slug,name)
VALUES('60000000-0000-0000-0000-000000000001','fixture-interest','Fixture interest')
ON CONFLICT (id) DO NOTHING;
INSERT INTO public.products(id,title,category_id,created_by,created_at) VALUES
 ('50000000-0000-0000-0000-000000000001','Interesse','60000000-0000-0000-0000-000000000001','00000000-0000-0000-0000-000000000001',now()-interval '10 days'),
 ('50000000-0000-0000-0000-000000000002','Novidade 1','60000000-0000-0000-0000-000000000001','00000000-0000-0000-0000-000000000001',now()),
 ('50000000-0000-0000-0000-000000000003','Novidade 2','60000000-0000-0000-0000-000000000001','00000000-0000-0000-0000-000000000001',now()),
 ('50000000-0000-0000-0000-000000000004','Novidade 3','60000000-0000-0000-0000-000000000001','00000000-0000-0000-0000-000000000001',now()),
 ('50000000-0000-0000-0000-000000000005','Novidade 4','60000000-0000-0000-0000-000000000001','00000000-0000-0000-0000-000000000001',now());
INSERT INTO public.product_views(user_id,product_id,viewed_at)
VALUES ('00000000-0000-0000-0000-000000000002','50000000-0000-0000-0000-000000000001',now());
SET ROLE authenticated;
SELECT set_config('request.jwt.claim.sub','00000000-0000-0000-0000-000000000002',false);
SELECT public.assert_true(public.refresh_smart_notifications(),'relevant recommendation generated');
SELECT public.assert_true(NOT public.refresh_smart_notifications(),'daily frequency limit');
SELECT public.assert_true((SELECT count(*) = 1 FROM public.active_notifications_get()),'valid live recommendation visible');
UPDATE public.notifications SET read_at = now();
RESET ROLE;
UPDATE notifications_private.recommendations SET created_at = now()-interval '25 hours';
SET ROLE authenticated;
SELECT public.assert_true(public.refresh_smart_notifications(),'second day recommendation');
UPDATE public.notifications SET read_at = now();
RESET ROLE;
UPDATE notifications_private.recommendations SET created_at = now()-interval '25 hours';
SET ROLE authenticated;
SELECT public.assert_true(public.refresh_smart_notifications(),'third recommendation');
UPDATE public.notifications SET read_at = now();
RESET ROLE;
UPDATE notifications_private.recommendations SET created_at = now()-interval '25 hours';
SET ROLE authenticated;
SELECT public.assert_true(NOT public.refresh_smart_notifications(),'weekly cap of three');
INSERT INTO public.notification_preferences VALUES (auth.uid(),false,true);
SELECT public.assert_true((SELECT count(*) = 0 FROM public.active_notifications_get()),'promotion opt-out respected');
RESET ROLE;
INSERT INTO public.notifications(user_id,title,type,link) VALUES
 ('00000000-0000-0000-0000-000000000002','Broken','admin','/missing'),
 ('00000000-0000-0000-0000-000000000002','External','admin','https://evil.example/profile/00000000-0000-0000-0000-000000000001'),
 ('00000000-0000-0000-0000-000000000002','Disabled video','admin','/videos?v=10000000-0000-0000-0000-000000000001');
SELECT set_config('request.jwt.claim.sub','00000000-0000-0000-0000-000000000002',false);
SELECT public.assert_true((SELECT count(*) = 0 FROM public.active_notifications_get()),'broken, external and inactive targets hidden');
SELECT 'PASS: native social regression' AS result;
