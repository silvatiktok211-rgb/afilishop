
-- Grants missing on video-related public tables (RLS policies already exist and are correct)
GRANT SELECT, INSERT, UPDATE, DELETE ON public.social_videos TO authenticated;
GRANT SELECT ON public.social_videos TO anon;
GRANT ALL ON public.social_videos TO service_role;

GRANT SELECT, INSERT, UPDATE, DELETE ON public.video_comments TO authenticated;
GRANT SELECT ON public.video_comments TO anon;
GRANT ALL ON public.video_comments TO service_role;

GRANT SELECT, INSERT, UPDATE, DELETE ON public.video_likes TO authenticated;
GRANT SELECT ON public.video_likes TO anon;
GRANT ALL ON public.video_likes TO service_role;

GRANT SELECT, INSERT, UPDATE, DELETE ON public.video_shares TO authenticated;
GRANT ALL ON public.video_shares TO service_role;

GRANT SELECT, INSERT, UPDATE, DELETE ON public.video_view_events TO authenticated;
GRANT ALL ON public.video_view_events TO service_role;
