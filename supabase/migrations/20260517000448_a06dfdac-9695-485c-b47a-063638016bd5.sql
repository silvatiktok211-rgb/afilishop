CREATE TABLE IF NOT EXISTS public.vip_affiliate_links (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid NOT NULL,
  slot_index integer NOT NULL,
  url text,
  label text,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (user_id, slot_index)
);

ALTER TABLE public.vip_affiliate_links ENABLE ROW LEVEL SECURITY;

CREATE POLICY "Users view own affiliate links"
  ON public.vip_affiliate_links
  FOR SELECT
  TO authenticated
  USING (auth.uid() = user_id OR has_role(auth.uid(), 'admin'::app_role));

CREATE POLICY "Users insert own affiliate links"
  ON public.vip_affiliate_links
  FOR INSERT
  TO authenticated
  WITH CHECK (auth.uid() = user_id);

CREATE POLICY "Users update own affiliate links"
  ON public.vip_affiliate_links
  FOR UPDATE
  TO authenticated
  USING (auth.uid() = user_id)
  WITH CHECK (auth.uid() = user_id);

CREATE POLICY "Users delete own affiliate links"
  ON public.vip_affiliate_links
  FOR DELETE
  TO authenticated
  USING (auth.uid() = user_id);

CREATE TRIGGER trg_vip_affiliate_links_updated_at
  BEFORE UPDATE ON public.vip_affiliate_links
  FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();

CREATE INDEX IF NOT EXISTS idx_vip_affiliate_links_user ON public.vip_affiliate_links(user_id);