ALTER TABLE public.products ADD COLUMN original_affiliate_url TEXT;
COMMENT ON COLUMN public.products.original_affiliate_url IS 'Preserves the original tracking/affiliate link pasted by the user.';
