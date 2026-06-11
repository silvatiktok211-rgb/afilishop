CREATE TABLE public.live_chat_messages (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  live_id uuid NOT NULL REFERENCES public.lives(id) ON DELETE CASCADE,
  user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  message text NOT NULL CHECK (char_length(message) BETWEEN 1 AND 300),
  created_at timestamptz NOT NULL DEFAULT now()
);

GRANT SELECT, INSERT ON public.live_chat_messages TO authenticated;
GRANT SELECT ON public.live_chat_messages TO anon;
GRANT ALL ON public.live_chat_messages TO service_role;

ALTER TABLE public.live_chat_messages ENABLE ROW LEVEL SECURITY;

CREATE POLICY "anyone can read live chat" ON public.live_chat_messages
  FOR SELECT USING (true);

CREATE POLICY "auth users can post" ON public.live_chat_messages
  FOR INSERT TO authenticated WITH CHECK (auth.uid() = user_id);

CREATE POLICY "host or admin can delete" ON public.live_chat_messages
  FOR DELETE TO authenticated USING (
    auth.uid() = user_id
    OR EXISTS (SELECT 1 FROM public.lives l WHERE l.id = live_id AND l.host_id = auth.uid())
    OR public.has_role(auth.uid(), 'admin')
  );

CREATE INDEX idx_live_chat_live_created ON public.live_chat_messages(live_id, created_at DESC);

ALTER PUBLICATION supabase_realtime ADD TABLE public.live_chat_messages;
ALTER TABLE public.live_chat_messages REPLICA IDENTITY FULL;