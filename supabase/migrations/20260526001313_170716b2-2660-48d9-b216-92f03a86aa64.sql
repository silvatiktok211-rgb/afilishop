-- Tighten notifications UPDATE: only allow toggling read_at
DROP POLICY IF EXISTS "Users update own notifications" ON public.notifications;
CREATE POLICY "Users update own notifications"
ON public.notifications
FOR UPDATE
TO authenticated
USING (user_id = auth.uid())
WITH CHECK (
  user_id = auth.uid()
  AND is_system_protected IS NOT DISTINCT FROM (SELECT n.is_system_protected FROM public.notifications n WHERE n.id = notifications.id)
  AND title IS NOT DISTINCT FROM (SELECT n.title FROM public.notifications n WHERE n.id = notifications.id)
  AND body IS NOT DISTINCT FROM (SELECT n.body FROM public.notifications n WHERE n.id = notifications.id)
  AND type IS NOT DISTINCT FROM (SELECT n.type FROM public.notifications n WHERE n.id = notifications.id)
  AND link IS NOT DISTINCT FROM (SELECT n.link FROM public.notifications n WHERE n.id = notifications.id)
  AND product_id IS NOT DISTINCT FROM (SELECT n.product_id FROM public.notifications n WHERE n.id = notifications.id)
  AND created_at IS NOT DISTINCT FROM (SELECT n.created_at FROM public.notifications n WHERE n.id = notifications.id)
);

-- Add WITH CHECK to product_comments UPDATE to prevent reassigning user_id
DROP POLICY IF EXISTS "Users can update their own comments" ON public.product_comments;
CREATE POLICY "Users can update their own comments"
ON public.product_comments
FOR UPDATE
USING (auth.uid() = user_id)
WITH CHECK (auth.uid() = user_id);