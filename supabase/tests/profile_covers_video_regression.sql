-- Isolated regression only. Fixtures and visits are rolled back.
BEGIN;
INSERT INTO public.profiles(id,display_name) VALUES
 ('48883d13-bb16-4682-a38c-59f3fb75642e','Castiel'),
 ('90000000-0000-0000-0000-000000000001','Viewer'),
 ('90000000-0000-0000-0000-000000000002','Other administrator');
INSERT INTO public.user_roles(user_id,role) VALUES
 ('48883d13-bb16-4682-a38c-59f3fb75642e','admin'),
 ('90000000-0000-0000-0000-000000000002','admin');

SET LOCAL ROLE authenticated;
SELECT set_config('request.jwt.claim.sub','48883d13-bb16-4682-a38c-59f3fb75642e',true);
INSERT INTO public.profile_covers(user_id,object_path,duration_ms,audio_enabled) VALUES
 (auth.uid(),auth.uid()::text||'/90000000-0000-0000-0000-000000000011.mp4',5735,true);
SELECT public.assert_true((SELECT audio_enabled FROM public.profile_covers WHERE user_id=auth.uid()),'Castiel may publish an audible short cover');
SELECT public.assert_true(NOT public.claim_profile_cover_audio(auth.uid()),'Owner does not consume a visitor play');

SELECT set_config('request.jwt.claim.sub','90000000-0000-0000-0000-000000000001',true);
SELECT public.assert_true(public.claim_profile_cover_audio('48883d13-bb16-4682-a38c-59f3fb75642e'),'First account visit is audible');
SELECT public.assert_true(NOT public.claim_profile_cover_audio('48883d13-bb16-4682-a38c-59f3fb75642e'),'Second visit stays silent');
INSERT INTO public.profile_covers(user_id,object_path,duration_ms,audio_enabled) VALUES
 (auth.uid(),auth.uid()::text||'/90000000-0000-0000-0000-000000000012.mp4',5735,false);
UPDATE public.profile_covers SET duration_ms=8000 WHERE user_id=auth.uid();
SELECT public.assert_true((SELECT duration_ms=8000 FROM public.profile_covers WHERE user_id=auth.uid()),'Eight-second covers are accepted');
SELECT public.assert_true((public.profile_cover_video_config(auth.uid())->>'max_duration_ms')::integer=8000,'Authenticated upload contract uses eight seconds');
DO $$ BEGIN
  BEGIN
    UPDATE public.profile_covers SET audio_enabled=true WHERE user_id=auth.uid();
    RAISE EXCEPTION 'Ordinary visitor enabled cover audio';
  EXCEPTION WHEN check_violation THEN NULL; END;
  BEGIN
    UPDATE public.profile_covers SET duration_ms=8001 WHERE user_id=auth.uid();
    RAISE EXCEPTION 'Oversized duration was accepted';
  EXCEPTION WHEN check_violation THEN NULL; END;
  BEGIN
    UPDATE public.profile_covers SET duration_ms=NULL WHERE user_id=auth.uid();
    RAISE EXCEPTION 'Missing duration was accepted';
  EXCEPTION WHEN check_violation THEN NULL; END;
  BEGIN
    DELETE FROM public.profile_cover_audio_visits;
    RAISE EXCEPTION 'Viewer reset audio visits';
  EXCEPTION WHEN insufficient_privilege THEN NULL; END;
END $$;
UPDATE public.profile_covers SET object_path=auth.uid()::text||'/90000000-0000-0000-0000-000000000013.gif';
SELECT public.assert_true((SELECT duration_ms IS NULL AND NOT audio_enabled FROM public.profile_covers WHERE user_id=auth.uid()),'GIF replacement clears video metadata');
SELECT public.assert_true((SELECT count(*)=1 FROM public.profile_covers WHERE user_id=auth.uid()),'Replacing a cover keeps one current row');
SELECT public.assert_true((SELECT count(*)=1 FROM public.profile_cover_object_cleanup WHERE user_id=auth.uid() AND object_path LIKE '%.mp4'),'Replaced MP4 is queued for physical Storage API deletion');
SELECT public.assert_true(NOT EXISTS(SELECT 1 FROM public.profile_cover_object_cleanup q JOIN public.profile_covers c ON c.object_path=q.object_path),'Current cover is never queued for deletion');
DO $$ BEGIN
  BEGIN
    UPDATE public.profile_covers SET object_path=auth.uid()::text||'/90000000-0000-0000-0000-000000000012.mp4',duration_ms=5735 WHERE user_id=auth.uid();
    RAISE EXCEPTION 'Obsolete media was restored while deletion was pending';
  EXCEPTION WHEN check_violation THEN NULL; END;
END $$;

SELECT set_config('request.jwt.claim.sub','90000000-0000-0000-0000-000000000002',true);
SELECT public.assert_true(NOT public.profile_cover_audio_allowed(auth.uid()),'Other administrators cannot have audible covers');
SELECT public.assert_true((SELECT count(*)=0 FROM public.profile_cover_object_cleanup),'Other users cannot read deletion jobs');
DELETE FROM public.profile_cover_object_cleanup;
DO $$ BEGIN
  BEGIN
    INSERT INTO public.profile_covers(user_id,object_path,duration_ms,audio_enabled)
      VALUES(auth.uid(),auth.uid()::text||'/90000000-0000-0000-0000-000000000014.mp4',4000,true);
    RAISE EXCEPTION 'Other administrator enabled audio';
  EXCEPTION WHEN check_violation THEN NULL; END;
END $$;
SELECT public.assert_true((SELECT count(*)=0 FROM public.profile_cover_audio_visits),'Visitor history is private');
SELECT public.assert_true(public.claim_profile_cover_audio('48883d13-bb16-4682-a38c-59f3fb75642e'),'A different visitor gets their own first play');

RESET ROLE;
DELETE FROM public.user_roles WHERE user_id='48883d13-bb16-4682-a38c-59f3fb75642e';
SET LOCAL ROLE authenticated;
SELECT public.assert_true(NOT public.profile_cover_audio_allowed('48883d13-bb16-4682-a38c-59f3fb75642e'),'Revoked administrator role disables audio');
SET LOCAL ROLE anon;
SELECT set_config('request.jwt.claim.sub','',true);
SELECT public.assert_true((SELECT count(*)=2 FROM public.profile_covers),'Public covers remain visible');
SELECT public.assert_true((public.profile_cover_video_config('48883d13-bb16-4682-a38c-59f3fb75642e')->>'max_duration_ms')::integer=8000,'Public cover contract uses eight seconds');
SELECT public.assert_true(NOT has_function_privilege('anon','public.claim_profile_cover_audio(uuid)','EXECUTE'),'Anonymous callers cannot write account visit history');
RESET ROLE;
SELECT public.assert_true((SELECT count(*)=2 FROM public.profile_cover_audio_visits),'Only two authenticated first visits were recorded');
SELECT public.assert_true((SELECT count(*)=1 FROM public.profile_cover_object_cleanup),'Foreign deletion did not remove an owners cleanup job');
SELECT public.assert_true((SELECT allowed_mime_types @> ARRAY['video/mp4'] AND file_size_limit=8388608 FROM storage.buckets WHERE id='profile-covers'),'MP4 uses the existing 8 MB cover bucket');
ROLLBACK;
