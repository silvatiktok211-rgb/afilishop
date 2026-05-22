ALTER TABLE public.ml_products ADD COLUMN IF NOT EXISTS original_affiliate_url TEXT;
COMMENT ON COLUMN public.ml_products.original_affiliate_url IS 'URL original colada pelo usuário (pode ser meli.la) para preservação do link de afiliado real';
