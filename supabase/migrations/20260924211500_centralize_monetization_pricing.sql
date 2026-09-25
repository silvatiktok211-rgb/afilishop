-- Centraliza preços monetizáveis para que o painel administrativo possa
-- alterá-los sem gerar um novo APK.
INSERT INTO public.site_settings (key, value)
VALUES
  ('premium_extra_slot_price', to_jsonb(4.90::numeric)),
  ('vip_extra_search_price', to_jsonb(3.00::numeric)),
  ('commercial_monthly_price', to_jsonb(19.90::numeric)),
  ('commercial_base_slots', to_jsonb(3::integer)),
  ('commercial_extra_slot_price', to_jsonb(4.90::numeric)),
  ('commercial_qualified_view_price', to_jsonb(0.02::numeric)),
  ('commercial_min_campaign_budget', to_jsonb(10.00::numeric))
ON CONFLICT (key) DO NOTHING;

-- A compra de buscas extras deixa de ter R$ 3,00 compilado dentro da função.
-- O valor continua com fallback seguro caso a configuração esteja ausente.
CREATE OR REPLACE FUNCTION public.vip_extra_search_unit_price()
RETURNS numeric
LANGUAGE sql
STABLE
SET search_path TO 'public'
AS $$
  SELECT COALESCE(
    (
      SELECT NULLIF(trim(both '"' from value::text), '')::numeric
      FROM public.site_settings
      WHERE key = 'vip_extra_search_price'
      LIMIT 1
    ),
    3.00::numeric
  );
$$;

COMMENT ON FUNCTION public.vip_extra_search_unit_price()
IS 'Preço unitário da busca extra VIP lido de site_settings.vip_extra_search_price.';
