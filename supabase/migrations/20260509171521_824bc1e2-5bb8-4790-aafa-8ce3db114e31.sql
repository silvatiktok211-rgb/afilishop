-- Enable RLS just in case it was disabled
ALTER TABLE public.products ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.categories ENABLE ROW LEVEL SECURITY;

-- Drop existing select policies to ensure clean state
DROP POLICY IF EXISTS "Products public read" ON public.products;
DROP POLICY IF EXISTS "Categories public read" ON public.categories;

-- Create robust public select policies
CREATE POLICY "Products public read" 
ON public.products 
FOR SELECT 
USING (true);

CREATE POLICY "Categories public read" 
ON public.categories 
FOR SELECT 
USING (true);

-- Ensure admin policies are correct (using auth.uid() check)
-- This assumes a helper function has_role or similar exists or we use the user_roles table directly
-- Based on the linter, the project uses a custom app_role type

CREATE OR REPLACE FUNCTION public.is_admin(user_id uuid)
RETURNS boolean AS $$
BEGIN
  RETURN EXISTS (
    SELECT 1 FROM public.user_roles 
    WHERE user_id = $1 AND role = 'admin'
  );
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

CREATE OR REPLACE FUNCTION public.is_editor(user_id uuid)
RETURNS boolean AS $$
BEGIN
  RETURN EXISTS (
    SELECT 1 FROM public.user_roles 
    WHERE user_id = $1 AND role = 'editor'
  );
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;
