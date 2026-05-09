ALTER TABLE public.products ADD COLUMN IF NOT EXISTS old_price NUMERIC;
ALTER TABLE public.products ADD COLUMN IF NOT EXISTS discount_percentage INTEGER;