-- AfiliShop: classificação de público da publicação.
-- Aplicar no banco Lovable Cloud antes de usar a nova tela Android.
ALTER TABLE public.social_videos
  ADD COLUMN IF NOT EXISTS made_for_kids boolean;

COMMENT ON COLUMN public.social_videos.made_for_kids IS
  'Declaracao do criador: true = feito para criancas; false = nao feito para criancas; NULL = legado nao classificado. Nao substitui moderacao.';

CREATE INDEX IF NOT EXISTS social_videos_kids_audience_idx
  ON public.social_videos (made_for_kids)
  WHERE is_active = true;

-- Valida também clientes antigos que tentem criar publicações sem a classificação.
CREATE OR REPLACE FUNCTION public.require_social_video_audience()
RETURNS trigger
LANGUAGE plpgsql
SET search_path = public
AS $$
BEGIN
  IF NEW.made_for_kids IS NULL THEN
    RAISE EXCEPTION 'Selecione se o video foi feito para criancas.'
      USING ERRCODE = '23514';
  END IF;
  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS social_video_audience_required ON public.social_videos;
CREATE TRIGGER social_video_audience_required
BEFORE INSERT ON public.social_videos
FOR EACH ROW EXECUTE FUNCTION public.require_social_video_audience();

-- REGRA OBRIGATORIA PARA O FEED INFANTIL:
-- made_for_kids IS TRUE e moderacao aprovada.
-- Videos antigos (NULL) nao podem aparecer no feed infantil.
-- O filtro deve ser aplicado no backend/RPC que entrega videos, nunca somente no Android.
