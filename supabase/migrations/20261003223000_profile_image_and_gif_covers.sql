-- Additive profile cover contract. Apply to the existing shared AfiliShop backend.
BEGIN;

CREATE TABLE IF NOT EXISTS public.profile_covers (
  user_id uuid PRIMARY KEY REFERENCES public.profiles(id) ON DELETE CASCADE,
  object_path text NOT NULL UNIQUE,
  CONSTRAINT profile_cover_owned_path CHECK (
    split_part(object_path, '/', 1) = user_id::text
    AND object_path ~ '^[0-9a-f-]{36}/[0-9a-f-]{36}[.](jpg|png|gif|webp)$'
  )
);
ALTER TABLE public.profile_covers ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.profile_covers FROM PUBLIC, anon, authenticated;
GRANT SELECT ON public.profile_covers TO anon, authenticated;
GRANT INSERT, UPDATE, DELETE ON public.profile_covers TO authenticated;

DROP POLICY IF EXISTS profile_covers_public_read ON public.profile_covers;
CREATE POLICY profile_covers_public_read ON public.profile_covers
FOR SELECT TO anon, authenticated
USING (EXISTS (SELECT 1 FROM public.profiles_public p WHERE p.id = user_id));
DROP POLICY IF EXISTS profile_covers_owner_insert ON public.profile_covers;
CREATE POLICY profile_covers_owner_insert ON public.profile_covers
FOR INSERT TO authenticated
WITH CHECK (user_id = auth.uid() AND public.account_is_active(auth.uid()));
DROP POLICY IF EXISTS profile_covers_owner_update ON public.profile_covers;
CREATE POLICY profile_covers_owner_update ON public.profile_covers
FOR UPDATE TO authenticated
USING (user_id = auth.uid() AND public.account_is_active(auth.uid()))
WITH CHECK (user_id = auth.uid() AND public.account_is_active(auth.uid()));
DROP POLICY IF EXISTS profile_covers_owner_delete ON public.profile_covers;
CREATE POLICY profile_covers_owner_delete ON public.profile_covers
FOR DELETE TO authenticated USING (user_id = auth.uid());

INSERT INTO storage.buckets(id, name, public, file_size_limit, allowed_mime_types)
VALUES ('profile-covers', 'profile-covers', true, 8388608,
  ARRAY['image/jpeg','image/png','image/gif','image/webp'])
ON CONFLICT (id) DO UPDATE SET
  public = EXCLUDED.public, file_size_limit = EXCLUDED.file_size_limit,
  allowed_mime_types = EXCLUDED.allowed_mime_types;

DROP POLICY IF EXISTS profile_cover_objects_owner ON storage.objects;
CREATE POLICY profile_cover_objects_owner ON storage.objects FOR ALL TO authenticated
USING (bucket_id = 'profile-covers' AND (storage.foldername(name))[1] = auth.uid()::text)
WITH CHECK (bucket_id = 'profile-covers' AND (storage.foldername(name))[1] = auth.uid()::text
  AND public.account_is_active(auth.uid()));

-- Existing permissive storage policies must not let another user overwrite a cover.
-- Other buckets keep their original rules.
DROP POLICY IF EXISTS profile_cover_storage_insert_gate ON storage.objects;
CREATE POLICY profile_cover_storage_insert_gate ON storage.objects AS RESTRICTIVE
FOR INSERT TO anon, authenticated WITH CHECK (
  bucket_id <> 'profile-covers' OR ((storage.foldername(name))[1] = auth.uid()::text
    AND public.account_is_active(auth.uid()))
);
DROP POLICY IF EXISTS profile_cover_storage_update_gate ON storage.objects;
CREATE POLICY profile_cover_storage_update_gate ON storage.objects AS RESTRICTIVE
FOR UPDATE TO anon, authenticated
USING (bucket_id <> 'profile-covers' OR (storage.foldername(name))[1] = auth.uid()::text)
WITH CHECK (bucket_id <> 'profile-covers' OR ((storage.foldername(name))[1] = auth.uid()::text
  AND public.account_is_active(auth.uid())));
DROP POLICY IF EXISTS profile_cover_storage_delete_gate ON storage.objects;
CREATE POLICY profile_cover_storage_delete_gate ON storage.objects AS RESTRICTIVE
FOR DELETE TO anon, authenticated
USING (bucket_id <> 'profile-covers' OR (storage.foldername(name))[1] = auth.uid()::text);

NOTIFY pgrst, 'reload schema';
COMMIT;
