-- Create public videos storage bucket and policies
INSERT INTO storage.buckets (id, name, public)
VALUES ('videos', 'videos', true)
ON CONFLICT (id) DO NOTHING;

DO $$ BEGIN
  CREATE POLICY "Public read videos" ON storage.objects
    FOR SELECT USING (bucket_id = 'videos');
EXCEPTION WHEN duplicate_object THEN NULL; END $$;

DO $$ BEGIN
  CREATE POLICY "Authenticated upload videos" ON storage.objects
    FOR INSERT TO authenticated WITH CHECK (bucket_id = 'videos');
EXCEPTION WHEN duplicate_object THEN NULL; END $$;

DO $$ BEGIN
  CREATE POLICY "Authenticated update videos" ON storage.objects
    FOR UPDATE TO authenticated USING (bucket_id = 'videos');
EXCEPTION WHEN duplicate_object THEN NULL; END $$;

DO $$ BEGIN
  CREATE POLICY "Authenticated delete videos" ON storage.objects
    FOR DELETE TO authenticated USING (bucket_id = 'videos');
EXCEPTION WHEN duplicate_object THEN NULL; END $$;