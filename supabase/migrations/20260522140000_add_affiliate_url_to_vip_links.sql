-- Adicionar campo affiliate_url para separar o link de extração do link de afiliado
ALTER TABLE public.vip_affiliate_links ADD COLUMN IF NOT EXISTS affiliate_url TEXT;

-- Comentário para documentação
COMMENT ON COLUMN public.vip_affiliate_links.url IS 'Link original do produto no Mercado Livre (usado para extração de dados)';
COMMENT ON COLUMN public.vip_affiliate_links.affiliate_url IS 'Link de afiliado final (usado no botão de compra)';
