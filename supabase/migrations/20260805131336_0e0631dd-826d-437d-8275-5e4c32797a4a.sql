
CREATE TABLE public.product_ratings (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  product_id uuid NOT NULL REFERENCES public.products(id) ON DELETE CASCADE,
  user_id uuid NOT NULL,
  rating smallint NOT NULL CHECK (rating BETWEEN 1 AND 5),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (product_id, user_id)
);
GRANT SELECT, INSERT, UPDATE, DELETE ON public.product_ratings TO authenticated;
GRANT SELECT ON public.product_ratings TO anon;
GRANT ALL ON public.product_ratings TO service_role;
ALTER TABLE public.product_ratings ENABLE ROW LEVEL SECURITY;
CREATE POLICY "ratings_select_all" ON public.product_ratings FOR SELECT USING (true);
CREATE POLICY "ratings_insert_own" ON public.product_ratings FOR INSERT TO authenticated WITH CHECK (auth.uid() = user_id);
CREATE POLICY "ratings_update_own" ON public.product_ratings FOR UPDATE TO authenticated USING (auth.uid() = user_id) WITH CHECK (auth.uid() = user_id);
CREATE POLICY "ratings_delete_own_or_admin" ON public.product_ratings FOR DELETE TO authenticated USING (auth.uid() = user_id OR public.has_role(auth.uid(),'admin'));
CREATE TRIGGER trg_product_ratings_updated BEFORE UPDATE ON public.product_ratings FOR EACH ROW EXECUTE FUNCTION public.update_updated_at_column();
CREATE INDEX idx_product_ratings_product ON public.product_ratings(product_id);

ALTER TABLE public.product_comments
  ADD COLUMN IF NOT EXISTS parent_id uuid REFERENCES public.product_comments(id) ON DELETE CASCADE,
  ADD COLUMN IF NOT EXISTS image_url text;
ALTER TABLE public.product_comments ALTER COLUMN rating DROP NOT NULL;
CREATE INDEX IF NOT EXISTS idx_product_comments_parent ON public.product_comments(parent_id);

CREATE TABLE public.product_comment_likes (
  comment_id uuid NOT NULL REFERENCES public.product_comments(id) ON DELETE CASCADE,
  user_id uuid NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (comment_id, user_id)
);
GRANT SELECT, INSERT, DELETE ON public.product_comment_likes TO authenticated;
GRANT SELECT ON public.product_comment_likes TO anon;
GRANT ALL ON public.product_comment_likes TO service_role;
ALTER TABLE public.product_comment_likes ENABLE ROW LEVEL SECURITY;
CREATE POLICY "comment_likes_select_all" ON public.product_comment_likes FOR SELECT USING (true);
CREATE POLICY "comment_likes_insert_own" ON public.product_comment_likes FOR INSERT TO authenticated WITH CHECK (auth.uid() = user_id);
CREATE POLICY "comment_likes_delete_own" ON public.product_comment_likes FOR DELETE TO authenticated USING (auth.uid() = user_id);

CREATE OR REPLACE FUNCTION public.sync_product_comment_likes()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  IF TG_OP = 'INSERT' THEN
    UPDATE public.product_comments SET likes_count = COALESCE(likes_count,0) + 1 WHERE id = NEW.comment_id;
    RETURN NEW;
  ELSE
    UPDATE public.product_comments SET likes_count = GREATEST(COALESCE(likes_count,0) - 1, 0) WHERE id = OLD.comment_id;
    RETURN OLD;
  END IF;
END; $$;
CREATE TRIGGER trg_sync_comment_likes
AFTER INSERT OR DELETE ON public.product_comment_likes
FOR EACH ROW EXECUTE FUNCTION public.sync_product_comment_likes();

CREATE TABLE public.product_photos (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  product_id uuid NOT NULL REFERENCES public.products(id) ON DELETE CASCADE,
  user_id uuid NOT NULL,
  image_url text NOT NULL,
  caption text,
  likes_count integer NOT NULL DEFAULT 0,
  created_at timestamptz NOT NULL DEFAULT now()
);
GRANT SELECT, INSERT, UPDATE, DELETE ON public.product_photos TO authenticated;
GRANT SELECT ON public.product_photos TO anon;
GRANT ALL ON public.product_photos TO service_role;
ALTER TABLE public.product_photos ENABLE ROW LEVEL SECURITY;
CREATE POLICY "photos_select_all" ON public.product_photos FOR SELECT USING (true);
CREATE POLICY "photos_insert_own" ON public.product_photos FOR INSERT TO authenticated WITH CHECK (auth.uid() = user_id);
CREATE POLICY "photos_delete_own_or_admin" ON public.product_photos FOR DELETE TO authenticated USING (auth.uid() = user_id OR public.has_role(auth.uid(),'admin'));
CREATE INDEX idx_product_photos_product ON public.product_photos(product_id);

CREATE TABLE public.product_photo_likes (
  photo_id uuid NOT NULL REFERENCES public.product_photos(id) ON DELETE CASCADE,
  user_id uuid NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (photo_id, user_id)
);
GRANT SELECT, INSERT, DELETE ON public.product_photo_likes TO authenticated;
GRANT SELECT ON public.product_photo_likes TO anon;
GRANT ALL ON public.product_photo_likes TO service_role;
ALTER TABLE public.product_photo_likes ENABLE ROW LEVEL SECURITY;
CREATE POLICY "photo_likes_select_all" ON public.product_photo_likes FOR SELECT USING (true);
CREATE POLICY "photo_likes_insert_own" ON public.product_photo_likes FOR INSERT TO authenticated WITH CHECK (auth.uid() = user_id);
CREATE POLICY "photo_likes_delete_own" ON public.product_photo_likes FOR DELETE TO authenticated USING (auth.uid() = user_id);

CREATE OR REPLACE FUNCTION public.sync_product_photo_likes()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  IF TG_OP = 'INSERT' THEN
    UPDATE public.product_photos SET likes_count = likes_count + 1 WHERE id = NEW.photo_id;
    RETURN NEW;
  ELSE
    UPDATE public.product_photos SET likes_count = GREATEST(likes_count - 1, 0) WHERE id = OLD.photo_id;
    RETURN OLD;
  END IF;
END; $$;
CREATE TRIGGER trg_sync_photo_likes
AFTER INSERT OR DELETE ON public.product_photo_likes
FOR EACH ROW EXECUTE FUNCTION public.sync_product_photo_likes();
