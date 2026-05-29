
-- ============== SOCIAL SYSTEM: FOLLOWS, VIDEOS, LIKES, COMMENTS ==============

-- 1) FOLLOWS
CREATE TABLE public.user_follows (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  follower_id uuid NOT NULL,
  following_id uuid NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE(follower_id, following_id),
  CHECK (follower_id <> following_id)
);
CREATE INDEX idx_user_follows_follower ON public.user_follows(follower_id);
CREATE INDEX idx_user_follows_following ON public.user_follows(following_id);

GRANT SELECT ON public.user_follows TO anon, authenticated;
GRANT INSERT, DELETE ON public.user_follows TO authenticated;
GRANT ALL ON public.user_follows TO service_role;

ALTER TABLE public.user_follows ENABLE ROW LEVEL SECURITY;
CREATE POLICY "Follows public read" ON public.user_follows FOR SELECT USING (true);
CREATE POLICY "Users create own follows" ON public.user_follows FOR INSERT TO authenticated WITH CHECK (auth.uid() = follower_id);
CREATE POLICY "Users delete own follows" ON public.user_follows FOR DELETE TO authenticated USING (auth.uid() = follower_id);

-- 2) SOCIAL VIDEOS
CREATE TABLE public.social_videos (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid NOT NULL,
  video_url text NOT NULL,
  thumbnail_url text,
  description text DEFAULT '',
  product_id uuid REFERENCES public.products(id) ON DELETE SET NULL,
  product_external_url text,
  product_title text,
  product_image text,
  product_price numeric,
  views_count integer NOT NULL DEFAULT 0,
  likes_count integer NOT NULL DEFAULT 0,
  comments_count integer NOT NULL DEFAULT 0,
  is_active boolean NOT NULL DEFAULT true,
  is_featured boolean NOT NULL DEFAULT false,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_social_videos_user ON public.social_videos(user_id);
CREATE INDEX idx_social_videos_created ON public.social_videos(created_at DESC);

GRANT SELECT ON public.social_videos TO anon, authenticated;
GRANT INSERT, UPDATE, DELETE ON public.social_videos TO authenticated;
GRANT ALL ON public.social_videos TO service_role;

ALTER TABLE public.social_videos ENABLE ROW LEVEL SECURITY;

-- Tier helper: VIP = tier >= 2
CREATE OR REPLACE FUNCTION public.is_vip_user(_user_id uuid)
RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT EXISTS (
    SELECT 1 FROM public.user_subscriptions
    WHERE user_id = _user_id
      AND status = 'active'
      AND tier >= 2
      AND (expires_at IS NULL OR expires_at > now())
  ) OR public.has_any_role(_user_id, ARRAY['admin'::app_role,'editor'::app_role]);
$$;

CREATE POLICY "Videos public read active" ON public.social_videos FOR SELECT USING (is_active = true OR auth.uid() = user_id OR public.has_role(auth.uid(),'admin'::app_role));
CREATE POLICY "VIP users insert videos" ON public.social_videos FOR INSERT TO authenticated WITH CHECK (auth.uid() = user_id AND public.is_vip_user(auth.uid()));
CREATE POLICY "Users update own videos" ON public.social_videos FOR UPDATE TO authenticated USING (auth.uid() = user_id) WITH CHECK (auth.uid() = user_id);
CREATE POLICY "Users delete own videos" ON public.social_videos FOR DELETE TO authenticated USING (auth.uid() = user_id);
CREATE POLICY "Admins manage videos" ON public.social_videos FOR ALL TO authenticated USING (public.has_role(auth.uid(),'admin'::app_role)) WITH CHECK (public.has_role(auth.uid(),'admin'::app_role));

-- 3) VIDEO LIKES
CREATE TABLE public.video_likes (
  video_id uuid NOT NULL REFERENCES public.social_videos(id) ON DELETE CASCADE,
  user_id uuid NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (video_id, user_id)
);
CREATE INDEX idx_video_likes_user ON public.video_likes(user_id);

GRANT SELECT ON public.video_likes TO anon, authenticated;
GRANT INSERT, DELETE ON public.video_likes TO authenticated;
GRANT ALL ON public.video_likes TO service_role;

ALTER TABLE public.video_likes ENABLE ROW LEVEL SECURITY;
CREATE POLICY "Likes public read" ON public.video_likes FOR SELECT USING (true);
CREATE POLICY "Users like" ON public.video_likes FOR INSERT TO authenticated WITH CHECK (auth.uid() = user_id);
CREATE POLICY "Users unlike" ON public.video_likes FOR DELETE TO authenticated USING (auth.uid() = user_id);

-- 4) VIDEO COMMENTS
CREATE TABLE public.video_comments (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  video_id uuid NOT NULL REFERENCES public.social_videos(id) ON DELETE CASCADE,
  user_id uuid NOT NULL,
  content text NOT NULL CHECK (length(content) BETWEEN 1 AND 500),
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_video_comments_video ON public.video_comments(video_id, created_at DESC);

GRANT SELECT ON public.video_comments TO anon, authenticated;
GRANT INSERT, DELETE ON public.video_comments TO authenticated;
GRANT ALL ON public.video_comments TO service_role;

ALTER TABLE public.video_comments ENABLE ROW LEVEL SECURITY;
CREATE POLICY "Comments public read" ON public.video_comments FOR SELECT USING (true);
CREATE POLICY "Users create comments" ON public.video_comments FOR INSERT TO authenticated WITH CHECK (auth.uid() = user_id);
CREATE POLICY "Users delete own comments" ON public.video_comments FOR DELETE TO authenticated USING (auth.uid() = user_id OR public.has_role(auth.uid(),'admin'::app_role));

-- 5) COUNTER TRIGGERS
CREATE OR REPLACE FUNCTION public.update_video_likes_count()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  IF TG_OP = 'INSERT' THEN
    UPDATE public.social_videos SET likes_count = likes_count + 1 WHERE id = NEW.video_id;
    RETURN NEW;
  ELSIF TG_OP = 'DELETE' THEN
    UPDATE public.social_videos SET likes_count = GREATEST(likes_count - 1, 0) WHERE id = OLD.video_id;
    RETURN OLD;
  END IF;
  RETURN NULL;
END $$;
CREATE TRIGGER trg_video_likes_count
  AFTER INSERT OR DELETE ON public.video_likes
  FOR EACH ROW EXECUTE FUNCTION public.update_video_likes_count();

CREATE OR REPLACE FUNCTION public.update_video_comments_count()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  IF TG_OP = 'INSERT' THEN
    UPDATE public.social_videos SET comments_count = comments_count + 1 WHERE id = NEW.video_id;
    RETURN NEW;
  ELSIF TG_OP = 'DELETE' THEN
    UPDATE public.social_videos SET comments_count = GREATEST(comments_count - 1, 0) WHERE id = OLD.video_id;
    RETURN OLD;
  END IF;
  RETURN NULL;
END $$;
CREATE TRIGGER trg_video_comments_count
  AFTER INSERT OR DELETE ON public.video_comments
  FOR EACH ROW EXECUTE FUNCTION public.update_video_comments_count();

-- 6) STORAGE: bucket 'videos' already exists and is public. Add policies for user uploads.
CREATE POLICY "Anyone can view videos bucket files" ON storage.objects FOR SELECT USING (bucket_id = 'videos');
CREATE POLICY "VIP users upload to videos bucket" ON storage.objects FOR INSERT TO authenticated WITH CHECK (
  bucket_id = 'videos'
  AND public.is_vip_user(auth.uid())
  AND (storage.foldername(name))[1] = auth.uid()::text
);
CREATE POLICY "Users delete own videos in bucket" ON storage.objects FOR DELETE TO authenticated USING (
  bucket_id = 'videos' AND (storage.foldername(name))[1] = auth.uid()::text
);
CREATE POLICY "Admins manage videos bucket" ON storage.objects FOR ALL TO authenticated USING (
  bucket_id = 'videos' AND public.has_role(auth.uid(),'admin'::app_role)
) WITH CHECK (
  bucket_id = 'videos' AND public.has_role(auth.uid(),'admin'::app_role)
);

-- 7) Ban helper: admin can soft-delete user (already has delete_user_account, but admin version)
CREATE OR REPLACE FUNCTION public.admin_ban_user(target_user_id uuid, ban boolean)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  IF NOT public.has_role(auth.uid(),'admin'::app_role) THEN
    RAISE EXCEPTION 'Only admins can ban users';
  END IF;
  UPDATE public.profiles
  SET is_banned = ban,
      status = CASE WHEN ban THEN 'banned' ELSE 'active' END
  WHERE id = target_user_id;
END $$;

CREATE OR REPLACE FUNCTION public.admin_delete_user(target_user_id uuid)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  IF NOT public.has_role(auth.uid(),'admin'::app_role) THEN
    RAISE EXCEPTION 'Only admins can delete users';
  END IF;
  DELETE FROM public.favorites WHERE user_id = target_user_id;
  DELETE FROM public.notifications WHERE user_id = target_user_id;
  DELETE FROM public.product_clicks WHERE user_id = target_user_id;
  DELETE FROM public.user_roles WHERE user_id = target_user_id;
  DELETE FROM public.user_points WHERE user_id = target_user_id;
  DELETE FROM public.point_transactions WHERE user_id = target_user_id;
  DELETE FROM public.video_likes WHERE user_id = target_user_id;
  DELETE FROM public.video_comments WHERE user_id = target_user_id;
  DELETE FROM public.social_videos WHERE user_id = target_user_id;
  DELETE FROM public.user_follows WHERE follower_id = target_user_id OR following_id = target_user_id;
  DELETE FROM public.profiles WHERE id = target_user_id;
  DELETE FROM auth.users WHERE id = target_user_id;
END $$;
