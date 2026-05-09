-- Table for general app content (texts, messages)
CREATE TABLE IF NOT EXISTS public.content_settings (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  key TEXT UNIQUE NOT NULL,
  value JSONB NOT NULL,
  updated_at TIMESTAMPTZ DEFAULT now()
);

-- Enable RLS
ALTER TABLE public.content_settings ENABLE ROW LEVEL SECURITY;

-- Public read access
CREATE POLICY "Public can view content settings" 
ON public.content_settings FOR SELECT 
USING (true);

-- Admin write access
CREATE POLICY "Admins can manage content settings" 
ON public.content_settings FOR ALL 
TO authenticated
USING (
  EXISTS (
    SELECT 1 FROM user_roles 
    WHERE user_id = auth.uid() AND role = 'admin'
  )
);

-- Insert initial settings
INSERT INTO public.content_settings (key, value) VALUES
('welcome_message', '{"title": "Bem-vindo à Afile Shop!", "subtitle": "Crie sua conta agora para salvar favoritos e ganhar pontos."}'),
('system_alert', '{"enabled": false, "message": "Estamos em manutenção programada.", "type": "info"}'),
('home_branding', '{"title": "AFILESHOP", "subtitle": "Conexão Segura • Ofertas Reais"}')
ON CONFLICT (key) DO NOTHING;
