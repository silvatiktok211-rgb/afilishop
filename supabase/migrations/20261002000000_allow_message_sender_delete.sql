-- Allow authenticated users to delete only messages they sent themselves.
DROP POLICY IF EXISTS "Senders delete own messages" ON public.messages;

CREATE POLICY "Senders delete own messages"
ON public.messages
FOR DELETE
TO authenticated
USING (sender_id = auth.uid());
