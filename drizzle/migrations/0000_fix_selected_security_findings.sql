CREATE TABLE public.live_viewers (
  live_id uuid NOT NULL REFERENCES public.lives(id) ON DELETE CASCADE,
  user_id uuid NOT NULL,
  joined_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (live_id, user_id)
);
GRANT SELECT, INSERT, DELETE ON public.live_viewers TO authenticated;
GRANT ALL ON public.live_viewers TO service_role;
ALTER TABLE public.live_viewers ENABLE ROW LEVEL SECURITY;
CREATE POLICY "Viewers manage own live presence"
ON public.live_viewers
FOR ALL
TO authenticated
USING (auth.uid() = user_id)
WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS "comment_likes_select_all" ON public.product_comment_likes;
CREATE POLICY "Comment likes follow visible products"
ON public.product_comment_likes FOR SELECT TO anon, authenticated
USING (EXISTS (
  SELECT 1 FROM public.product_comments pc
  JOIN public.products p ON p.id = pc.product_id
  WHERE pc.id = product_comment_likes.comment_id
));

DROP POLICY IF EXISTS "Offers public read" ON public.product_offers;
CREATE POLICY "Offers for visible products"
ON public.product_offers FOR SELECT TO anon, authenticated
USING (EXISTS (SELECT 1 FROM public.products p WHERE p.id = product_offers.product_id));

DROP POLICY IF EXISTS "anyone can read live chat" ON public.live_chat_messages;
CREATE POLICY "Live chat is readable while live"
ON public.live_chat_messages FOR SELECT TO anon, authenticated
USING (EXISTS (SELECT 1 FROM public.lives l WHERE l.id = live_chat_messages.live_id AND l.is_live));

DROP POLICY IF EXISTS "Authenticated can read follows" ON public.user_follows;
CREATE POLICY "Follows between public profiles are readable"
ON public.user_follows FOR SELECT TO authenticated
USING (
  EXISTS (SELECT 1 FROM public.profiles_public p WHERE p.id = user_follows.follower_id)
  AND EXISTS (SELECT 1 FROM public.profiles_public p WHERE p.id = user_follows.following_id)
);

DROP POLICY IF EXISTS "Content settings are viewable by everyone" ON public.content_settings;
DROP POLICY IF EXISTS "Public read content_settings" ON public.content_settings;
CREATE POLICY "Public content settings allowlist"
ON public.content_settings FOR SELECT TO anon, authenticated
USING (key = ANY (ARRAY['anatomy_showcase','app_icon_url','login_config','nike_air_mag_video','site_logo','splash_config']));

DROP POLICY IF EXISTS "Categories are viewable by everyone" ON public.categories;
DROP POLICY IF EXISTS "Categories public read" ON public.categories;
DROP POLICY IF EXISTS "Public categories read" ON public.categories;
CREATE POLICY "Published categories are readable"
ON public.categories FOR SELECT TO anon, authenticated
USING (slug IS NOT NULL AND length(btrim(slug)) > 0);

DROP POLICY IF EXISTS "Comments are viewable by everyone" ON public.product_comments;
CREATE POLICY "Comments on visible products are readable"
ON public.product_comments FOR SELECT TO anon, authenticated
USING (EXISTS (SELECT 1 FROM public.products p WHERE p.id = product_comments.product_id));

DROP POLICY IF EXISTS "plan_features_public_read" ON public.plan_features;
CREATE POLICY "Active plan features public read"
ON public.plan_features FOR SELECT TO anon, authenticated
USING (is_active);

DROP POLICY IF EXISTS "Price history public read" ON public.price_history;
CREATE POLICY "Price history for visible products"
ON public.price_history FOR SELECT TO anon, authenticated
USING (EXISTS (SELECT 1 FROM public.products p WHERE p.id = price_history.product_id));

DROP POLICY IF EXISTS "photos_select_all" ON public.product_photos;
CREATE POLICY "Photos on visible products are readable"
ON public.product_photos FOR SELECT TO anon, authenticated
USING (EXISTS (SELECT 1 FROM public.products p WHERE p.id = product_photos.product_id));

DROP POLICY IF EXISTS "Plans public read" ON public.subscription_plans;
CREATE POLICY "Active plans public read"
ON public.subscription_plans FOR SELECT TO anon, authenticated
USING (is_active);

DROP POLICY IF EXISTS "Public profiles are readable" ON public.profiles_public;
CREATE POLICY "Named public profiles are readable"
ON public.profiles_public FOR SELECT TO anon, authenticated
USING (display_name IS NOT NULL AND length(btrim(display_name)) > 0);

DROP POLICY IF EXISTS "Public read site_settings" ON public.site_settings;
DROP POLICY IF EXISTS "Settings are viewable by everyone" ON public.site_settings;
CREATE POLICY "Public site settings allowlist"
ON public.site_settings FOR SELECT TO anon, authenticated
USING (key = ANY (ARRAY['ads_config','ai_assistant_avatar_url','anatomy_showcase','app_icon_url','global_affiliate_link','login_config','nike_air_mag_video','premium_extra_slot_price','premium_support_whatsapp','premium_tutorial_video_url','site_logo','splash_config','whatsapp_config']));

DROP POLICY IF EXISTS "Likes public read" ON public.video_likes;
CREATE POLICY "Likes on active videos are readable"
ON public.video_likes FOR SELECT TO anon, authenticated
USING (EXISTS (SELECT 1 FROM public.social_videos v WHERE v.id = video_likes.video_id AND v.is_active));

DROP POLICY IF EXISTS "Banners are viewable by everyone" ON public.banners;

DROP POLICY IF EXISTS "Products public read" ON public.products;
DROP POLICY IF EXISTS "Public products read" ON public.products;
CREATE POLICY "Catalog products are readable"
ON public.products FOR SELECT TO anon, authenticated
USING (title IS NOT NULL AND affiliate_url IS NOT NULL);

DROP POLICY IF EXISTS "Comments public read" ON public.video_comments;
CREATE POLICY "Comments on active videos are readable"
ON public.video_comments FOR SELECT TO anon, authenticated
USING (EXISTS (SELECT 1 FROM public.social_videos v WHERE v.id = video_comments.video_id AND v.is_active));

DROP POLICY IF EXISTS "photo_likes_select_all" ON public.product_photo_likes;
CREATE POLICY "Photo likes follow visible product photos"
ON public.product_photo_likes FOR SELECT TO anon, authenticated
USING (EXISTS (
  SELECT 1 FROM public.product_photos pp
  JOIN public.products p ON p.id = pp.product_id
  WHERE pp.id = product_photo_likes.photo_id
));

DROP POLICY IF EXISTS "Lives are public" ON public.lives;
CREATE POLICY "Active lives are public"
ON public.lives FOR SELECT TO anon, authenticated
USING (is_live OR auth.uid() = host_id OR public.has_role(auth.uid(), 'admin'::public.app_role));

DROP POLICY IF EXISTS "Anyone can view gifts" ON public.live_gifts;
CREATE POLICY "Active gifts are readable"
ON public.live_gifts FOR SELECT TO anon, authenticated
USING (is_active);

DROP POLICY IF EXISTS "ratings_select_all" ON public.product_ratings;
CREATE POLICY "Ratings on visible products are readable"
ON public.product_ratings FOR SELECT TO anon, authenticated
USING (EXISTS (SELECT 1 FROM public.products p WHERE p.id = product_ratings.product_id));

DROP POLICY IF EXISTS "Public read gifts bucket" ON storage.objects;
DROP POLICY IF EXISTS "Public read gifts" ON storage.objects;
CREATE POLICY "Gift owners can read files"
ON storage.objects FOR SELECT TO authenticated
USING (bucket_id = 'gifts' AND owner_id = auth.uid()::text);

DROP POLICY IF EXISTS "Avatar images are publicly accessible" ON storage.objects;
DROP POLICY IF EXISTS "Anyone can view videos bucket files" ON storage.objects;
DROP POLICY IF EXISTS "Videos public read" ON storage.objects;
DROP POLICY IF EXISTS "Banners public read" ON storage.objects;