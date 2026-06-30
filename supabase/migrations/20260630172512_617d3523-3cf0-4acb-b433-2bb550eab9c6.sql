
-- 1) Flag por usuário: tutorial concluído
ALTER TABLE public.profiles
  ADD COLUMN IF NOT EXISTS premium_tutorial_done boolean NOT NULL DEFAULT false;

-- 2) Pedidos de slots extras (admin libera manualmente)
CREATE TABLE IF NOT EXISTS public.extra_slot_requests (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  qty integer NOT NULL CHECK (qty > 0 AND qty <= 500),
  unit_price_brl numeric(10,2) NOT NULL DEFAULT 4.90,
  total_brl numeric(10,2) NOT NULL,
  payment_method text NOT NULL CHECK (payment_method IN ('pix','google_play')),
  status text NOT NULL DEFAULT 'pending' CHECK (status IN ('pending','paid','rejected','cancelled')),
  notes text,
  resolved_at timestamptz,
  resolved_by uuid REFERENCES auth.users(id),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

GRANT SELECT, INSERT, UPDATE, DELETE ON public.extra_slot_requests TO authenticated;
GRANT ALL ON public.extra_slot_requests TO service_role;

ALTER TABLE public.extra_slot_requests ENABLE ROW LEVEL SECURITY;

CREATE POLICY "Users view own slot requests"
  ON public.extra_slot_requests FOR SELECT TO authenticated
  USING (auth.uid() = user_id OR public.has_role(auth.uid(), 'admin'::app_role));

CREATE POLICY "Users create own slot requests"
  ON public.extra_slot_requests FOR INSERT TO authenticated
  WITH CHECK (auth.uid() = user_id);

CREATE POLICY "Admins update slot requests"
  ON public.extra_slot_requests FOR UPDATE TO authenticated
  USING (public.has_role(auth.uid(), 'admin'::app_role))
  WITH CHECK (public.has_role(auth.uid(), 'admin'::app_role));

CREATE TRIGGER trg_extra_slot_requests_updated
  BEFORE UPDATE ON public.extra_slot_requests
  FOR EACH ROW EXECUTE FUNCTION public.update_updated_at_column();

-- 3) Slots adicionais já liberados (somados ao plano)
ALTER TABLE public.user_subscriptions
  ADD COLUMN IF NOT EXISTS extra_slots integer NOT NULL DEFAULT 0;

-- 4) Settings: vídeo do tutorial + WhatsApp para pacotes personalizados
INSERT INTO public.site_settings (key, value) VALUES
  ('premium_tutorial_video_url', '"https://www.youtube.com/embed/dQw4w9WgXcQ"'::jsonb),
  ('premium_support_whatsapp',   '"5511999999999"'::jsonb),
  ('premium_extra_slot_price',   '4.90'::jsonb)
ON CONFLICT (key) DO NOTHING;
