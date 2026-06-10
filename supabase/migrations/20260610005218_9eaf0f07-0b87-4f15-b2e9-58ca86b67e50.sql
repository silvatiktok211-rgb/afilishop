
CREATE TABLE public.live_gifts (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  name text NOT NULL,
  emoji text,
  video_url text,
  cost_points integer NOT NULL DEFAULT 0 CHECK (cost_points >= 0),
  sort_order integer NOT NULL DEFAULT 0,
  is_active boolean NOT NULL DEFAULT true,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);
GRANT SELECT ON public.live_gifts TO anon, authenticated;
GRANT ALL ON public.live_gifts TO service_role;
ALTER TABLE public.live_gifts ENABLE ROW LEVEL SECURITY;
CREATE POLICY "Anyone can view gifts" ON public.live_gifts FOR SELECT USING (true);
CREATE POLICY "Admins manage gifts" ON public.live_gifts FOR ALL
  USING (public.has_role(auth.uid(), 'admin'::public.app_role))
  WITH CHECK (public.has_role(auth.uid(), 'admin'::public.app_role));
CREATE TRIGGER trg_live_gifts_updated_at
  BEFORE UPDATE ON public.live_gifts
  FOR EACH ROW EXECUTE FUNCTION public.update_updated_at_column();

CREATE TABLE public.live_gift_sends (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  live_id uuid NOT NULL REFERENCES public.lives(id) ON DELETE CASCADE,
  sender_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  gift_id uuid NOT NULL REFERENCES public.live_gifts(id) ON DELETE RESTRICT,
  quantity integer NOT NULL DEFAULT 1 CHECK (quantity > 0),
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_live_gift_sends_live ON public.live_gift_sends(live_id, created_at DESC);
GRANT SELECT ON public.live_gift_sends TO anon, authenticated;
GRANT INSERT ON public.live_gift_sends TO authenticated;
GRANT ALL ON public.live_gift_sends TO service_role;
ALTER TABLE public.live_gift_sends ENABLE ROW LEVEL SECURITY;
CREATE POLICY "Anyone can view gift sends" ON public.live_gift_sends FOR SELECT USING (true);
CREATE POLICY "Authenticated can send gifts" ON public.live_gift_sends FOR INSERT
  TO authenticated WITH CHECK (auth.uid() = sender_id);
