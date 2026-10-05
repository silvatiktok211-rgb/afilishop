-- Isolated test data, rolled back at the end. Never run this fixture in production.
BEGIN;
INSERT INTO public.profiles(id, display_name) VALUES
 ('90000000-0000-0000-0000-000000000001', 'Cover owner'),
 ('90000000-0000-0000-0000-000000000002', 'Other cover owner');

SET LOCAL ROLE authenticated;
SELECT set_config('request.jwt.claim.sub', '90000000-0000-0000-0000-000000000001', true);
INSERT INTO public.profile_covers(user_id, object_path) VALUES
 ('90000000-0000-0000-0000-000000000001', '90000000-0000-0000-0000-000000000001/90000000-0000-0000-0000-000000000011.gif');
INSERT INTO storage.objects(bucket_id,name) VALUES
 ('profile-covers','90000000-0000-0000-0000-000000000001/90000000-0000-0000-0000-000000000011.gif');
UPDATE public.profile_covers SET object_path = '90000000-0000-0000-0000-000000000001/90000000-0000-0000-0000-000000000012.png';
SELECT public.assert_true((SELECT object_path LIKE '%.png' FROM public.profile_covers WHERE user_id = auth.uid()), 'Owner may replace GIF with an image');
DO $$ BEGIN
  BEGIN
    INSERT INTO public.profile_covers(user_id, object_path) VALUES
      ('90000000-0000-0000-0000-000000000002','90000000-0000-0000-0000-000000000002/90000000-0000-0000-0000-000000000011.gif');
    RAISE EXCEPTION 'Cross-account cover insert was allowed';
  EXCEPTION WHEN insufficient_privilege THEN NULL; END;
  BEGIN
    UPDATE public.profile_covers SET object_path = '90000000-0000-0000-0000-000000000002/90000000-0000-0000-0000-000000000011.gif' WHERE user_id = auth.uid();
    RAISE EXCEPTION 'Cross-account storage reference was allowed';
  EXCEPTION WHEN check_violation THEN NULL; END;
END $$;

SELECT set_config('request.jwt.claim.sub', '90000000-0000-0000-0000-000000000002', true);
UPDATE public.profile_covers SET object_path = '90000000-0000-0000-0000-000000000001/90000000-0000-0000-0000-000000000013.jpg'
  WHERE user_id = '90000000-0000-0000-0000-000000000001';
DELETE FROM public.profile_covers WHERE user_id = '90000000-0000-0000-0000-000000000001';
DELETE FROM storage.objects WHERE bucket_id = 'profile-covers';
SELECT public.assert_true((SELECT count(*) = 1 FROM public.profile_covers), 'Other users cannot replace or remove the cover');
SELECT public.assert_true((SELECT count(*) = 1 FROM storage.objects WHERE bucket_id = 'profile-covers'), 'Other users cannot delete cover media even with a legacy permissive policy');
DO $$ BEGIN
  BEGIN
    INSERT INTO storage.objects(bucket_id,name) VALUES ('profile-covers','90000000-0000-0000-0000-000000000001/foreign.gif');
    RAISE EXCEPTION 'Foreign folder upload was allowed';
  EXCEPTION WHEN insufficient_privilege THEN NULL; END;
END $$;

SET LOCAL ROLE anon;
SELECT set_config('request.jwt.claim.sub', '', true);
SELECT public.assert_true((SELECT count(*) = 1 FROM public.profile_covers), 'Public visitors can read a public profile cover');
DO $$ BEGIN
  BEGIN
    DELETE FROM public.profile_covers;
    RAISE EXCEPTION 'Anonymous cover delete was allowed';
  EXCEPTION WHEN insufficient_privilege THEN NULL; END;
END $$;

RESET ROLE;
SELECT set_config('request.jwt.claim.sub', '', true);
UPDATE public.profiles SET is_banned = true WHERE id = '90000000-0000-0000-0000-000000000001';
SET LOCAL ROLE authenticated;
SELECT set_config('request.jwt.claim.sub', '90000000-0000-0000-0000-000000000001', true);
DO $$ BEGIN
  BEGIN
    INSERT INTO public.profile_covers(user_id,object_path) VALUES
      (auth.uid(),'90000000-0000-0000-0000-000000000001/90000000-0000-0000-0000-000000000014.gif')
    ON CONFLICT(user_id) DO UPDATE SET object_path = EXCLUDED.object_path;
    RAISE EXCEPTION 'Banned account cover upload was allowed';
  EXCEPTION WHEN insufficient_privilege THEN NULL; END;
END $$;
RESET ROLE;
SELECT set_config('request.jwt.claim.sub', '', true);
UPDATE public.profiles SET is_banned = false WHERE id = '90000000-0000-0000-0000-000000000001';
SET LOCAL ROLE authenticated;
SELECT set_config('request.jwt.claim.sub', '90000000-0000-0000-0000-000000000001', true);
DELETE FROM public.profile_covers WHERE user_id = auth.uid();
SELECT public.assert_true((SELECT count(*) = 0 FROM public.profile_covers), 'Owner can remove the cover');
RESET ROLE;
ROLLBACK;
