
CREATE POLICY "Public read gifts bucket" ON storage.objects FOR SELECT
  USING (bucket_id = 'gifts');
CREATE POLICY "Admins insert gifts bucket" ON storage.objects FOR INSERT
  TO authenticated WITH CHECK (bucket_id = 'gifts' AND public.has_role(auth.uid(), 'admin'::public.app_role));
CREATE POLICY "Admins update gifts bucket" ON storage.objects FOR UPDATE
  TO authenticated USING (bucket_id = 'gifts' AND public.has_role(auth.uid(), 'admin'::public.app_role));
CREATE POLICY "Admins delete gifts bucket" ON storage.objects FOR DELETE
  TO authenticated USING (bucket_id = 'gifts' AND public.has_role(auth.uid(), 'admin'::public.app_role));
