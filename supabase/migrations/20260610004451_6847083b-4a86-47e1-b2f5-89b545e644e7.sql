
CREATE TABLE public.lives (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  host_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  channel text NOT NULL UNIQUE,
  title text,
  cover_url text,
  is_live boolean NOT NULL DEFAULT true,
  viewers_count integer NOT NULL DEFAULT 0,
  peak_viewers integer NOT NULL DEFAULT 0,
  started_at timestamptz NOT NULL DEFAULT now(),
  ended_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX idx_lives_is_live ON public.lives(is_live, started_at DESC);
CREATE INDEX idx_lives_host ON public.lives(host_id);

GRANT SELECT ON public.lives TO anon;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.lives TO authenticated;
GRANT ALL ON public.lives TO service_role;

ALTER TABLE public.lives ENABLE ROW LEVEL SECURITY;

CREATE POLICY "Lives are public" ON public.lives FOR SELECT USING (true);
CREATE POLICY "Host can update own live" ON public.lives FOR UPDATE USING (auth.uid() = host_id);
CREATE POLICY "Host can delete own live" ON public.lives FOR DELETE USING (auth.uid() = host_id);
-- INSERT is done via server function with service role; no client INSERT policy needed.
