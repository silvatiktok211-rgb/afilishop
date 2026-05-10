-- Site Settings
DROP POLICY IF EXISTS "Allow admin to manage site_settings" ON public.site_settings;
DROP POLICY IF EXISTS "Admins manage site settings" ON public.site_settings;

CREATE POLICY "Admins and editors manage site settings" 
ON public.site_settings 
FOR ALL 
USING (
  (SELECT role FROM public.profiles WHERE id = auth.uid()) IN ('admin', 'editor')
);

-- Content Settings
ALTER TABLE public.content_settings ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "Public read access to content_settings" ON public.content_settings;
CREATE POLICY "Public read access to content_settings" ON public.content_settings FOR SELECT USING (true);

DROP POLICY IF EXISTS "Admins and editors manage content settings" ON public.content_settings;
CREATE POLICY "Admins and editors manage content settings" 
ON public.content_settings 
FOR ALL 
USING (
  (SELECT role FROM public.profiles WHERE id = auth.uid()) IN ('admin', 'editor')
);
