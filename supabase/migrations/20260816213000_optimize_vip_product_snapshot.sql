-- Mantém uma única captura completa do produto escolhido pelo Assistente VIP.
-- A busca usa apenas o resumo do catálogo; a Home lê exclusivamente estes
-- dados persistidos, sem consultar o Mercado Livre durante a navegação.

ALTER TABLE public.vip_pending_publications
  ADD COLUMN IF NOT EXISTS product_snapshot jsonb;

ALTER TABLE public.ml_products
  ADD COLUMN IF NOT EXISTS attributes jsonb NOT NULL DEFAULT '[]'::jsonb,
  ADD COLUMN IF NOT EXISTS reviews jsonb NOT NULL DEFAULT '[]'::jsonb,
  ADD COLUMN IF NOT EXISTS rating_average numeric(3,2),
  ADD COLUMN IF NOT EXISTS rating_count integer,
  ADD COLUMN IF NOT EXISTS free_shipping boolean NOT NULL DEFAULT false,
  ADD COLUMN IF NOT EXISTS sold_quantity integer NOT NULL DEFAULT 0;

COMMENT ON COLUMN public.vip_pending_publications.product_snapshot IS
  'Dados completos capturados uma vez após a escolha do produto e reutilizados na publicação.';

COMMENT ON COLUMN public.ml_products.attributes IS
  'Ficha técnica persistida para a Home não depender da API do Mercado Livre.';

COMMENT ON COLUMN public.ml_products.reviews IS
  'Amostra de avaliações persistida no momento da publicação.';
