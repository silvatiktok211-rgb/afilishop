-- Create product clicks table
CREATE TABLE IF NOT EXISTS public.product_clicks (
    id UUID NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    user_id UUID REFERENCES auth.users(id),
    product_id UUID NOT NULL REFERENCES public.products(id) ON DELETE CASCADE,
    store_name TEXT NOT NULL,
    clicked_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

-- Enable RLS
ALTER TABLE public.product_clicks ENABLE ROW LEVEL SECURITY;

-- Policies for product clicks
CREATE POLICY "Users can insert their own clicks" 
ON public.product_clicks FOR INSERT 
WITH CHECK (auth.uid() = user_id OR user_id IS NULL);

CREATE POLICY "Admins can view all clicks" 
ON public.product_clicks FOR SELECT 
USING (
  EXISTS (
    SELECT 1 FROM public.user_roles 
    WHERE user_roles.user_id = auth.uid() 
    AND user_roles.role = 'admin'
  )
);

-- Add CEP to profiles
ALTER TABLE public.profiles ADD COLUMN IF NOT EXISTS cep TEXT;

-- Index for analytics performance
CREATE INDEX IF NOT EXISTS idx_product_clicks_product_id ON public.product_clicks(product_id);
CREATE INDEX IF NOT EXISTS idx_product_clicks_clicked_at ON public.product_clicks(clicked_at);
