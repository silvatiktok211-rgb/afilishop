-- 1. Pending publications (Assistente VIP)
CREATE TABLE public.vip_pending_publications (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  ml_product_id TEXT NOT NULL,
  permalink TEXT,
  title TEXT,
  thumbnail TEXT,
  price NUMERIC,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX vip_pending_publications_user_idx ON public.vip_pending_publications(user_id, created_at DESC);
GRANT SELECT, INSERT, UPDATE, DELETE ON public.vip_pending_publications TO authenticated;
GRANT ALL ON public.vip_pending_publications TO service_role;
ALTER TABLE public.vip_pending_publications ENABLE ROW LEVEL SECURITY;
CREATE POLICY "Users manage own pending publications"
  ON public.vip_pending_publications FOR ALL
  USING (auth.uid() = user_id) WITH CHECK (auth.uid() = user_id);

-- 2. Daily AI search usage
CREATE TABLE public.vip_ai_search_usage (
  user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  day DATE NOT NULL DEFAULT (now() AT TIME ZONE 'utc')::date,
  count INTEGER NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (user_id, day)
);
GRANT SELECT ON public.vip_ai_search_usage TO authenticated;
GRANT ALL ON public.vip_ai_search_usage TO service_role;
ALTER TABLE public.vip_ai_search_usage ENABLE ROW LEVEL SECURITY;
CREATE POLICY "Users read own AI search usage"
  ON public.vip_ai_search_usage FOR SELECT
  USING (auth.uid() = user_id);

-- 3. AI notification dispatch (structure only; not wired to UI yet)
CREATE TABLE public.ai_notification_dispatch (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  payload JSONB NOT NULL,
  reason TEXT,
  sent_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  opened_at TIMESTAMPTZ,
  clicked_at TIMESTAMPTZ
);
CREATE INDEX ai_notification_dispatch_user_idx ON public.ai_notification_dispatch(user_id, sent_at DESC);
GRANT SELECT ON public.ai_notification_dispatch TO authenticated;
GRANT ALL ON public.ai_notification_dispatch TO service_role;
ALTER TABLE public.ai_notification_dispatch ENABLE ROW LEVEL SECURITY;
CREATE POLICY "Users read own AI dispatches"
  ON public.ai_notification_dispatch FOR SELECT
  USING (auth.uid() = user_id);

-- 4. AI notification feedback events
CREATE TABLE public.ai_notification_feedback (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  dispatch_id UUID REFERENCES public.ai_notification_dispatch(id) ON DELETE CASCADE,
  event TEXT NOT NULL,
  at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ai_notification_feedback_user_idx ON public.ai_notification_feedback(user_id, at DESC);
GRANT SELECT, INSERT ON public.ai_notification_feedback TO authenticated;
GRANT ALL ON public.ai_notification_feedback TO service_role;
ALTER TABLE public.ai_notification_feedback ENABLE ROW LEVEL SECURITY;
CREATE POLICY "Users write own AI feedback"
  ON public.ai_notification_feedback FOR INSERT
  WITH CHECK (auth.uid() = user_id);
CREATE POLICY "Users read own AI feedback"
  ON public.ai_notification_feedback FOR SELECT
  USING (auth.uid() = user_id);