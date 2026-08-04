CREATE TABLE public.ai_suggestions (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  agent text NOT NULL CHECK (agent IN ('seo','trends','moderation','recommendations')),
  level integer NOT NULL DEFAULT 6 CHECK (level BETWEEN 1 AND 6),
  entity_type text NOT NULL CHECK (entity_type IN ('product','video','comment','user','section')),
  entity_id uuid,
  entity_label text,
  seo_score integer,
  sales_potential text,
  issues jsonb NOT NULL DEFAULT '[]'::jsonb,
  current_value jsonb NOT NULL DEFAULT '{}'::jsonb,
  suggested_value jsonb NOT NULL DEFAULT '{}'::jsonb,
  reason text,
  auto_apply boolean NOT NULL DEFAULT false,
  needs_approval boolean NOT NULL DEFAULT true,
  status text NOT NULL DEFAULT 'pending' CHECK (status IN ('pending','approved','rejected','applied','failed')),
  apply_error text,
  reviewed_by uuid REFERENCES auth.users(id) ON DELETE SET NULL,
  reviewed_at timestamptz,
  applied_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX ai_suggestions_status_idx ON public.ai_suggestions (status, created_at DESC);
CREATE INDEX ai_suggestions_agent_idx ON public.ai_suggestions (agent, created_at DESC);
CREATE INDEX ai_suggestions_entity_idx ON public.ai_suggestions (entity_type, entity_id);

GRANT SELECT, INSERT, UPDATE, DELETE ON public.ai_suggestions TO authenticated;
GRANT ALL ON public.ai_suggestions TO service_role;
ALTER TABLE public.ai_suggestions ENABLE ROW LEVEL SECURITY;

CREATE POLICY "Admins manage ai suggestions"
ON public.ai_suggestions FOR ALL TO authenticated
USING (public.has_role(auth.uid(), 'admin'))
WITH CHECK (public.has_role(auth.uid(), 'admin'));

CREATE TABLE public.ai_agent_runs (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  agent text NOT NULL,
  model text,
  items_analyzed integer NOT NULL DEFAULT 0,
  suggestions_created integer NOT NULL DEFAULT 0,
  duration_ms integer,
  error text,
  run_by uuid REFERENCES auth.users(id) ON DELETE SET NULL,
  created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX ai_agent_runs_created_idx ON public.ai_agent_runs (created_at DESC);

GRANT SELECT ON public.ai_agent_runs TO authenticated;
GRANT ALL ON public.ai_agent_runs TO service_role;
ALTER TABLE public.ai_agent_runs ENABLE ROW LEVEL SECURITY;

CREATE POLICY "Admins read ai agent runs"
ON public.ai_agent_runs FOR SELECT TO authenticated
USING (public.has_role(auth.uid(), 'admin'));