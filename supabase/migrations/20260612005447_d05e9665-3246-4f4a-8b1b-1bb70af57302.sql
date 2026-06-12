
DROP POLICY IF EXISTS "Public read gifts" ON storage.objects;
CREATE POLICY "Public read gifts" ON storage.objects
  FOR SELECT
  USING (bucket_id = 'gifts');
