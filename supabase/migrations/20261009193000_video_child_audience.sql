-- Aplicado manualmente no Lovable Cloud em 2026-10-09.
-- Idempotente: preserva as publicacoes antigas sem classificacao.
ALTER TABLE public.social_videos ADD COLUMN IF NOT EXISTS made_for_kids boolean;
COMMENT ON COLUMN public.social_videos.made_for_kids IS 'TRUE: feito para criancas; FALSE: nao feito para criancas; NULL: legado sem classificacao';
CREATE INDEX IF NOT EXISTS idx_social_videos_made_for_kids ON public.social_videos (made_for_kids);
-- Importante: filtro por idade deve ser aplicado na RPC/backend antes de disponibilizar feed infantil.
