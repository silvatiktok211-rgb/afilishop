-- Enable RLS on product_clicks
ALTER TABLE public.product_clicks ENABLE ROW LEVEL SECURITY;

-- Drop existing if any to avoid errors
DROP POLICY IF EXISTS "Anyone can insert clicks" ON public.product_clicks;
DROP POLICY IF EXISTS "Admins can view all clicks" ON public.product_clicks;

-- Allow anyone to insert a click
CREATE POLICY "Anyone can insert clicks" 
ON public.product_clicks 
FOR INSERT 
WITH CHECK (true);

-- Only admins can view all clicks
CREATE POLICY "Admins can view all clicks" 
ON public.product_clicks 
FOR SELECT 
USING (
  EXISTS (
    SELECT 1 FROM public.profiles 
    WHERE id = auth.uid() AND (role = 'admin' OR is_admin = true)
  ) OR (SELECT auth.jwt() ->> 'email' = 'silvatiktok211@gmail.com')
);

-- Index for performance
CREATE INDEX IF NOT EXISTS idx_product_clicks_product_id ON public.product_clicks(product_id);
