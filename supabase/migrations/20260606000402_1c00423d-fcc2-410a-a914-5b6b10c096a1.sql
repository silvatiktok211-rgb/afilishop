
-- video_view_events: tracking de retenção
CREATE TABLE public.video_view_events (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  video_id uuid NOT NULL,
  user_id uuid,
  progress_pct integer NOT NULL DEFAULT 0 CHECK (progress_pct >= 0 AND progress_pct <= 100),
  completed boolean NOT NULL DEFAULT false,
  duration_seconds integer,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_vve_video ON public.video_view_events(video_id, created_at DESC);
CREATE INDEX idx_vve_user ON public.video_view_events(user_id, created_at DESC);

GRANT SELECT, INSERT ON public.video_view_events TO authenticated;
GRANT INSERT ON public.video_view_events TO anon;
GRANT ALL ON public.video_view_events TO service_role;

ALTER TABLE public.video_view_events ENABLE ROW LEVEL SECURITY;

CREATE POLICY "Anyone can insert view events"
  ON public.video_view_events FOR INSERT
  TO anon, authenticated
  WITH CHECK (true);

CREATE POLICY "Owners view their video events"
  ON public.video_view_events FOR SELECT
  TO authenticated
  USING (
    EXISTS (SELECT 1 FROM public.social_videos sv WHERE sv.id = video_id AND sv.user_id = auth.uid())
    OR public.has_role(auth.uid(), 'admin'::app_role)
  );

-- video_shares: tracking de compartilhamentos
CREATE TABLE public.video_shares (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  video_id uuid NOT NULL,
  user_id uuid,
  channel text NOT NULL DEFAULT 'native',
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_vs_video ON public.video_shares(video_id, created_at DESC);

GRANT SELECT, INSERT ON public.video_shares TO authenticated;
GRANT INSERT ON public.video_shares TO anon;
GRANT ALL ON public.video_shares TO service_role;

ALTER TABLE public.video_shares ENABLE ROW LEVEL SECURITY;

CREATE POLICY "Anyone can insert shares"
  ON public.video_shares FOR INSERT
  TO anon, authenticated
  WITH CHECK (true);

CREATE POLICY "Shares public read"
  ON public.video_shares FOR SELECT
  TO anon, authenticated
  USING (true);
