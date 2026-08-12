-- Otimizações baseadas nas consultas de maior tráfego da home e das lives.

-- A home filtra boosts por `ends_at` e lê somente produto/peso. O índice
-- existente começa por product_id e não atende eficientemente esse predicado.
CREATE INDEX IF NOT EXISTS idx_product_boosts_ends_at_cover
  ON public.product_boosts (ends_at)
  INCLUDE (product_id, weight);

-- O contador de seguidores de uma live já usa o índice por following_id.
-- A consulta de lives ativas já usa idx_lives_is_live; nenhuma duplicação de
-- índice é criada aqui.
