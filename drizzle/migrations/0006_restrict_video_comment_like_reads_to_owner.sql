ALTER POLICY public_comment_likes ON public.video_comment_likes
  TO authenticated
  USING ((SELECT auth.uid()) = user_id);
