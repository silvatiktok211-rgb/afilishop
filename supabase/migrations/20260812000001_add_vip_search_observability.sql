-- Observabilidade segura para a pipeline de busca do Assistente VIP.
-- Não armazena credenciais nem payloads brutos de provedores externos.

CREATE TABLE IF NOT EXISTS public.vip_ai_search_events (
  request_id uuid PRIMARY KEY,
  user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  original_query text NOT NULL,
  intent jsonb,
  product_head text,
  filters jsonb NOT NULL DEFAULT '{}'::jsonb,
  strategy text NOT NULL DEFAULT 'strict',
  api_candidates integer NOT NULL DEFAULT 0,
  hard_filtered integer NOT NULL DEFAULT 0,
  ranked_candidates integer NOT NULL DEFAULT 0,
  final_results integer NOT NULL DEFAULT 0,
  rejection_stats jsonb NOT NULL DEFAULT '{}'::jsonb,
  duration_ms integer,
  error_code text,
  error_summary text,
  created_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT vip_ai_search_events_duration_nonnegative CHECK (duration_ms IS NULL OR duration_ms >= 0),
  CONSTRAINT vip_ai_search_events_counts_nonnegative CHECK (
    api_candidates >= 0 AND hard_filtered >= 0 AND ranked_candidates >= 0 AND final_results >= 0
  )
);

CREATE INDEX IF NOT EXISTS idx_vip_ai_search_events_user_created
  ON public.vip_ai_search_events (user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_vip_ai_search_events_created
  ON public.vip_ai_search_events (created_at DESC);
CREATE INDEX IF NOT EXISTS idx_vip_ai_search_events_error
  ON public.vip_ai_search_events (error_code, created_at DESC)
  WHERE error_code IS NOT NULL;

ALTER TABLE public.vip_ai_search_events ENABLE ROW LEVEL SECURITY;

CREATE POLICY "Admins read VIP search observability"
  ON public.vip_ai_search_events
  FOR SELECT
  TO authenticated
  USING (public.has_role(auth.uid(), 'admin'::public.app_role));

GRANT SELECT ON public.vip_ai_search_events TO authenticated;
GRANT ALL ON public.vip_ai_search_events TO service_role;
