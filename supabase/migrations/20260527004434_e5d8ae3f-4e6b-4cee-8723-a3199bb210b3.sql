DROP POLICY IF EXISTS "Users can insert their own clicks" ON public.product_clicks;

CREATE POLICY "Authenticated users insert own clicks"
ON public.product_clicks
FOR INSERT
TO authenticated
WITH CHECK (auth.uid() = user_id);

CREATE POLICY "Users view own clicks"
ON public.product_clicks
FOR SELECT
TO authenticated
USING (auth.uid() = user_id);