
-- Restrict videos bucket writes to staff
DROP POLICY IF EXISTS "Authenticated upload videos" ON storage.objects;
DROP POLICY IF EXISTS "Authenticated update videos" ON storage.objects;
DROP POLICY IF EXISTS "Authenticated delete videos" ON storage.objects;
DROP POLICY IF EXISTS "Public read videos" ON storage.objects;

CREATE POLICY "Staff upload videos"
ON storage.objects FOR INSERT TO authenticated
WITH CHECK (bucket_id = 'videos' AND public.has_any_role(auth.uid(), ARRAY['admin'::public.app_role, 'editor'::public.app_role]));

CREATE POLICY "Staff update videos"
ON storage.objects FOR UPDATE TO authenticated
USING (bucket_id = 'videos' AND public.has_any_role(auth.uid(), ARRAY['admin'::public.app_role, 'editor'::public.app_role]))
WITH CHECK (bucket_id = 'videos' AND public.has_any_role(auth.uid(), ARRAY['admin'::public.app_role, 'editor'::public.app_role]));

CREATE POLICY "Staff delete videos"
ON storage.objects FOR DELETE TO authenticated
USING (bucket_id = 'videos' AND public.has_any_role(auth.uid(), ARRAY['admin'::public.app_role, 'editor'::public.app_role]));

CREATE POLICY "Videos public read"
ON storage.objects FOR SELECT
USING (bucket_id = 'videos' AND storage.extension(name) IS NOT NULL);
