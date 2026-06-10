
ALTER PUBLICATION supabase_realtime ADD TABLE public.lives;
ALTER PUBLICATION supabase_realtime ADD TABLE public.live_gift_sends;
ALTER TABLE public.lives REPLICA IDENTITY FULL;
ALTER TABLE public.live_gift_sends REPLICA IDENTITY FULL;
