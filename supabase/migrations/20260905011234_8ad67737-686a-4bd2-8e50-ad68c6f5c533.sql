CREATE TABLE IF NOT EXISTS public.video_saves (
  video_id uuid NOT NULL REFERENCES public.social_videos(id) ON DELETE CASCADE,
  user_id uuid NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (video_id, user_id)
);

CREATE INDEX IF NOT EXISTS idx_video_saves_user ON public.video_saves(user_id, created_at DESC);

GRANT SELECT, INSERT, DELETE ON public.video_saves TO authenticated;
GRANT ALL ON public.video_saves TO service_role;

ALTER TABLE public.video_saves ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "Users read own saves" ON public.video_saves;
CREATE POLICY "Users read own saves" ON public.video_saves
  FOR SELECT TO authenticated USING (auth.uid() = user_id);

DROP POLICY IF EXISTS "Users add own saves" ON public.video_saves;
CREATE POLICY "Users add own saves" ON public.video_saves
  FOR INSERT TO authenticated WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS "Users remove own saves" ON public.video_saves;
CREATE POLICY "Users remove own saves" ON public.video_saves
  FOR DELETE TO authenticated USING (auth.uid() = user_id);