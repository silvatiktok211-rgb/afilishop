-- Garantir que as tabelas de configuração tenham RLS habilitado
ALTER TABLE public.site_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.content_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.banners ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.categories ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.products ENABLE ROW LEVEL SECURITY;

-- Políticas para site_settings
DROP POLICY IF EXISTS "Public site settings read" ON public.site_settings;
CREATE POLICY "Public site settings read" ON public.site_settings
FOR SELECT USING (true);

DROP POLICY IF EXISTS "Admins manage site settings" ON public.site_settings;
CREATE POLICY "Admins manage site settings" ON public.site_settings
FOR ALL USING (has_role(auth.uid(), 'admin'::app_role));

-- Políticas para content_settings
DROP POLICY IF EXISTS "Public content settings read" ON public.content_settings;
CREATE POLICY "Public content settings read" ON public.content_settings
FOR SELECT USING (true);

DROP POLICY IF EXISTS "Admins manage content settings" ON public.content_settings;
CREATE POLICY "Admins manage content settings" ON public.content_settings
FOR ALL USING (has_role(auth.uid(), 'admin'::app_role));

-- Políticas para banners (ajustar leitura pública)
DROP POLICY IF EXISTS "Banners public read" ON public.banners;
CREATE POLICY "Banners public read" ON public.banners
FOR SELECT USING (is_active = true);

DROP POLICY IF EXISTS "Admins manage banners" ON public.banners;
CREATE POLICY "Admins manage banners" ON public.banners
FOR ALL USING (has_role(auth.uid(), 'admin'::app_role));

-- Garantir leitura pública de produtos e categorias
DROP POLICY IF EXISTS "Public categories read" ON public.categories;
CREATE POLICY "Public categories read" ON public.categories
FOR SELECT USING (true);

DROP POLICY IF EXISTS "Public products read" ON public.products;
CREATE POLICY "Public products read" ON public.products
FOR SELECT USING (true);
