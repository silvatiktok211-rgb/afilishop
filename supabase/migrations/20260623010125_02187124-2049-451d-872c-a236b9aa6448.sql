
-- RLS policies for chat-media bucket: only conversation participants can read/write their conversation folder
CREATE POLICY "chat_media_insert_member"
ON storage.objects FOR INSERT TO authenticated
WITH CHECK (
  bucket_id = 'chat-media'
  AND auth.uid() IS NOT NULL
  AND EXISTS (
    SELECT 1 FROM public.conversations c
    WHERE c.id::text = split_part(name, '/', 1)
      AND (c.user_a = auth.uid() OR c.user_b = auth.uid())
  )
);

CREATE POLICY "chat_media_select_member"
ON storage.objects FOR SELECT TO authenticated
USING (
  bucket_id = 'chat-media'
  AND EXISTS (
    SELECT 1 FROM public.conversations c
    WHERE c.id::text = split_part(name, '/', 1)
      AND (c.user_a = auth.uid() OR c.user_b = auth.uid())
  )
);

CREATE POLICY "chat_media_delete_owner"
ON storage.objects FOR DELETE TO authenticated
USING (
  bucket_id = 'chat-media'
  AND owner = auth.uid()
);
