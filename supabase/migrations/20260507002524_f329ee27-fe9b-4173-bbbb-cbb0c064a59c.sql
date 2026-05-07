
INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES ('banners', 'banners', true, 52428800, ARRAY['image/jpeg','image/png','image/webp','image/gif','video/mp4','video/webm'])
ON CONFLICT (id) DO UPDATE SET public = true, file_size_limit = 52428800, allowed_mime_types = ARRAY['image/jpeg','image/png','image/webp','image/gif','video/mp4','video/webm'];

CREATE POLICY "Banners public read"
ON storage.objects FOR SELECT
USING (bucket_id = 'banners');

CREATE POLICY "Staff upload banners"
ON storage.objects FOR INSERT TO authenticated
WITH CHECK (bucket_id = 'banners' AND public.has_any_role(auth.uid(), ARRAY['admin'::app_role,'editor'::app_role]));

CREATE POLICY "Staff update banners"
ON storage.objects FOR UPDATE TO authenticated
USING (bucket_id = 'banners' AND public.has_any_role(auth.uid(), ARRAY['admin'::app_role,'editor'::app_role]))
WITH CHECK (bucket_id = 'banners' AND public.has_any_role(auth.uid(), ARRAY['admin'::app_role,'editor'::app_role]));

CREATE POLICY "Staff delete banners"
ON storage.objects FOR DELETE TO authenticated
USING (bucket_id = 'banners' AND public.has_any_role(auth.uid(), ARRAY['admin'::app_role,'editor'::app_role]));
