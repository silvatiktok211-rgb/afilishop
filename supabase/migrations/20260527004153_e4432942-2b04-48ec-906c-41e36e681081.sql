ALTER TABLE public.products ADD COLUMN IF NOT EXISTS original_affiliate_url text;
ALTER TABLE public.ml_products ADD COLUMN IF NOT EXISTS original_affiliate_url text;