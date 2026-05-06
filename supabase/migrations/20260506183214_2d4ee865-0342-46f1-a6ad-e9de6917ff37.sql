
-- Profiles: campos profissionais
ALTER TABLE public.profiles
  ADD COLUMN IF NOT EXISTS phone text,
  ADD COLUMN IF NOT EXISTS locale text NOT NULL DEFAULT 'pt',
  ADD COLUMN IF NOT EXISTS status text NOT NULL DEFAULT 'active' CHECK (status IN ('active','suspended','banned'));

-- Permitir admins atualizarem perfis (para suspender/banir)
CREATE POLICY "Admins update any profile" ON public.profiles
  FOR UPDATE TO authenticated
  USING (public.has_role(auth.uid(), 'admin'::app_role))
  WITH CHECK (public.has_role(auth.uid(), 'admin'::app_role));

-- Pontos: saldo agregado
CREATE TABLE public.user_points (
  user_id uuid PRIMARY KEY,
  balance integer NOT NULL DEFAULT 0,
  updated_at timestamptz NOT NULL DEFAULT now()
);
ALTER TABLE public.user_points ENABLE ROW LEVEL SECURITY;

CREATE POLICY "Users view own points" ON public.user_points
  FOR SELECT TO authenticated USING (auth.uid() = user_id);

CREATE POLICY "Admins view all points" ON public.user_points
  FOR SELECT TO authenticated USING (public.has_role(auth.uid(),'admin'::app_role));

-- Pontos: transações
CREATE TABLE public.point_transactions (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid NOT NULL,
  delta integer NOT NULL,
  reason text NOT NULL,
  ref_id uuid,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_point_tx_user ON public.point_transactions(user_id);
ALTER TABLE public.point_transactions ENABLE ROW LEVEL SECURITY;

CREATE POLICY "Users view own tx" ON public.point_transactions
  FOR SELECT TO authenticated USING (auth.uid() = user_id);

CREATE POLICY "Users insert own tx" ON public.point_transactions
  FOR INSERT TO authenticated WITH CHECK (auth.uid() = user_id);

CREATE POLICY "Admins view all tx" ON public.point_transactions
  FOR SELECT TO authenticated USING (public.has_role(auth.uid(),'admin'::app_role));

-- Trigger para manter saldo agregado
CREATE OR REPLACE FUNCTION public.handle_point_transaction()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
  INSERT INTO public.user_points(user_id, balance, updated_at)
  VALUES (NEW.user_id, NEW.delta, now())
  ON CONFLICT (user_id) DO UPDATE SET
    balance = public.user_points.balance + NEW.delta,
    updated_at = now();
  RETURN NEW;
END;
$$;

CREATE TRIGGER point_tx_apply
  AFTER INSERT ON public.point_transactions
  FOR EACH ROW EXECUTE FUNCTION public.handle_point_transaction();
