-- Ensure site_settings has the necessary keys
INSERT INTO public.site_settings (key, value)
VALUES 
  ('global_affiliate_link', '"https://www.mercadolivre.com.br"'),
  ('ads_config', '{"ads_enabled": true, "disabled_regions": []}'),
  ('site_logo', '{"type": "text", "content": "AS", "full_name": "AFILESHOP"}')
ON CONFLICT (key) DO NOTHING;

-- Ensure profiles table has proper columns for management
ALTER TABLE public.profiles ADD COLUMN IF NOT EXISTS role TEXT DEFAULT 'user';
ALTER TABLE public.profiles ADD COLUMN IF NOT EXISTS is_banned BOOLEAN DEFAULT false;
ALTER TABLE public.profiles ADD COLUMN IF NOT EXISTS status TEXT DEFAULT 'active';

-- Safe policy creation
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE policyname = 'Admins can manage profiles' AND tablename = 'profiles') THEN
        CREATE POLICY "Admins can manage profiles" 
        ON public.profiles 
        FOR ALL 
        USING (
          (SELECT role FROM public.profiles WHERE id = auth.uid()) = 'admin'
        );
    END IF;
END
$$;

-- Ensure banners table exists and has proper structure
CREATE TABLE IF NOT EXISTS public.banners (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  type TEXT NOT NULL DEFAULT 'image',
  media_url TEXT NOT NULL,
  title TEXT,
  subtitle TEXT,
  link_url TEXT,
  sort_order INTEGER DEFAULT 0,
  is_active BOOLEAN DEFAULT true,
  created_at TIMESTAMP WITH TIME ZONE DEFAULT now(),
  created_by UUID REFERENCES auth.users(id)
);

ALTER TABLE public.banners ENABLE ROW LEVEL SECURITY;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE policyname = 'Banners are viewable by everyone' AND tablename = 'banners') THEN
        CREATE POLICY "Banners are viewable by everyone" ON public.banners FOR SELECT USING (true);
    END IF;
    
    IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE policyname = 'Admins/Editors can manage banners' AND tablename = 'banners') THEN
        CREATE POLICY "Admins/Editors can manage banners" 
        ON public.banners 
        FOR ALL 
        USING (
          (SELECT role FROM public.profiles WHERE id = auth.uid()) IN ('admin', 'editor')
        );
    END IF;
END
$$;
