
CREATE TABLE IF NOT EXISTS public.vip_ai_search_history (
  id UUID NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
  user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  ml_product_id TEXT NOT NULL,
  shown_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_vip_ai_search_history_user_shown
  ON public.vip_ai_search_history (user_id, shown_at DESC);

CREATE INDEX IF NOT EXISTS idx_vip_ai_search_history_user_product
  ON public.vip_ai_search_history (user_id, ml_product_id);

GRANT SELECT ON public.vip_ai_search_history TO authenticated;
GRANT ALL ON public.vip_ai_search_history TO service_role;

ALTER TABLE public.vip_ai_search_history ENABLE ROW LEVEL SECURITY;

CREATE POLICY "Users read their own AI search history"
  ON public.vip_ai_search_history
  FOR SELECT
  TO authenticated
  USING (auth.uid() = user_id);
