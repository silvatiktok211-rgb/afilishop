CREATE TABLE IF NOT EXISTS public.content_moderation_events (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid REFERENCES auth.users(id) ON DELETE SET NULL,
  content_id uuid,
  surface text NOT NULL CHECK (surface IN ('comment', 'direct_message')),
  decision text NOT NULL CHECK (decision IN ('allow', 'review', 'block')),
  categories text[] NOT NULL DEFAULT '{}',
  category_scores jsonb NOT NULL DEFAULT '{}'::jsonb,
  model text,
  created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS content_moderation_events_created_at_idx
  ON public.content_moderation_events (created_at DESC);
CREATE INDEX IF NOT EXISTS content_moderation_events_user_id_idx
  ON public.content_moderation_events (user_id, created_at DESC);

ALTER TABLE public.content_moderation_events ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.content_moderation_events FROM PUBLIC, anon, authenticated;
GRANT ALL ON public.content_moderation_events TO service_role;

DROP POLICY IF EXISTS "Admins can read moderation events" ON public.content_moderation_events;
CREATE POLICY "Admins can read moderation events"
  ON public.content_moderation_events
  FOR SELECT TO authenticated
  USING (
    EXISTS (
      SELECT 1 FROM public.user_roles
      WHERE user_id = auth.uid() AND role = 'admin'
    )
  );
GRANT SELECT ON public.content_moderation_events TO authenticated;
