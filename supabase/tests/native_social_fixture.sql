-- Isolated PostgreSQL fixture. Never run against the connected application database.
CREATE ROLE anon NOLOGIN;
CREATE ROLE authenticated NOLOGIN;
CREATE ROLE service_role NOLOGIN;
CREATE SCHEMA auth;
CREATE TABLE auth.users(
  id uuid PRIMARY KEY,
  raw_user_meta_data jsonb DEFAULT '{}'::jsonb,
  created_at timestamptz DEFAULT now()
);
CREATE FUNCTION auth.uid() RETURNS uuid LANGUAGE sql STABLE AS $$
  SELECT nullif(current_setting('request.jwt.claim.sub', true), '')::uuid;
$$;
CREATE FUNCTION auth.role() RETURNS text LANGUAGE sql STABLE AS $$
  SELECT nullif(current_setting('request.jwt.claim.role', true), '');
$$;
GRANT USAGE ON SCHEMA auth TO anon, authenticated;
CREATE TYPE public.app_role AS ENUM ('user','editor','admin');
CREATE TYPE public.notification_type AS ENUM ('admin','promo','video_comment');
CREATE TABLE public.profiles(id uuid PRIMARY KEY, display_name text, avatar_url text, bio text,
  verification_type text, is_banned boolean DEFAULT false, status text DEFAULT 'active',
  last_seen_at timestamptz, created_at timestamptz DEFAULT now());
CREATE VIEW public.profiles_public AS SELECT * FROM public.profiles WHERE NOT is_banned AND status = 'active';
CREATE TABLE public.user_roles(user_id uuid, role public.app_role);
CREATE FUNCTION public.has_role(_id uuid, _role public.app_role) RETURNS boolean
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = '' AS $$
  SELECT EXISTS (SELECT 1 FROM public.user_roles WHERE user_id = _id AND role = _role);
$$;
CREATE TABLE public.products(id uuid PRIMARY KEY, title text, category_id uuid, created_by uuid, created_at timestamptz DEFAULT now());
CREATE TABLE public.ml_products(id uuid PRIMARY KEY, title text, user_id uuid, availability boolean DEFAULT true);
CREATE TABLE public.vip_pending_publications(
  id uuid PRIMARY KEY,
  user_id uuid NOT NULL,
  ml_product_id text,
  title text,
  price numeric,
  thumbnail text,
  permalink text
);
CREATE TABLE public.vip_ai_search_usage(
  user_id uuid NOT NULL,
  day date NOT NULL,
  count integer NOT NULL DEFAULT 0,
  PRIMARY KEY(user_id,day)
);
CREATE TABLE public.social_videos(
  id uuid PRIMARY KEY,
  user_id uuid,
  description text,
  product_id uuid,
  product_title text,
  is_active boolean DEFAULT true,
  likes_count integer DEFAULT 0,
  comments_count integer DEFAULT 0,
  saves_count integer DEFAULT 0,
  shares_count integer DEFAULT 0,
  views_count integer DEFAULT 0,
  updated_at timestamptz DEFAULT now(),
  created_at timestamptz DEFAULT now()
);
CREATE TABLE public.conversations(
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_a uuid,
  user_b uuid,
  status text DEFAULT 'accepted',
  requested_by uuid,
  unread_a integer DEFAULT 0,
  unread_b integer DEFAULT 0,
  pinned_by_a boolean DEFAULT false,
  pinned_by_b boolean DEFAULT false,
  last_message_preview text,
  last_message_at timestamptz,
  created_at timestamptz DEFAULT now(),
  updated_at timestamptz DEFAULT now()
);
CREATE TABLE public.messages(id uuid PRIMARY KEY, conversation_id uuid REFERENCES public.conversations(id), sender_id uuid,
  content text, read_at timestamptz, delivered_at timestamptz, edited_at timestamptz, deleted_at timestamptz, created_at timestamptz DEFAULT now());
CREATE TABLE public.video_comments(id uuid PRIMARY KEY, video_id uuid REFERENCES public.social_videos(id), user_id uuid, content text, created_at timestamptz DEFAULT now());
CREATE TABLE public.product_comments(id uuid PRIMARY KEY, product_id uuid, user_id uuid, content text, created_at timestamptz DEFAULT now());
CREATE TABLE public.video_likes(video_id uuid, user_id uuid, created_at timestamptz DEFAULT now(), PRIMARY KEY(video_id,user_id));
CREATE TABLE public.video_saves(video_id uuid, user_id uuid, created_at timestamptz DEFAULT now(), PRIMARY KEY(video_id,user_id));
CREATE TABLE public.video_view_events(
  video_id uuid,
  user_id uuid,
  created_at timestamptz DEFAULT now()
);
CREATE TABLE public.user_follows(follower_id uuid, following_id uuid, created_at timestamptz DEFAULT now(), PRIMARY KEY(follower_id, following_id));
CREATE TABLE public.favorites(user_id uuid, product_id uuid);
CREATE TABLE public.user_reports(id uuid, reported_user_id uuid, reason text, status text, created_at timestamptz);
CREATE TABLE public.point_transactions(id uuid, user_id uuid, delta integer, reason text, created_at timestamptz);
CREATE TABLE public.notifications(id uuid PRIMARY KEY DEFAULT gen_random_uuid(), user_id uuid, title text,
  body text, type public.notification_type, link text, product_id uuid, read_at timestamptz,
  created_at timestamptz DEFAULT now(), is_system_protected boolean DEFAULT false);
CREATE TABLE public.notification_user_states(notification_id uuid, user_id uuid, read_at timestamptz, dismissed_at timestamptz);
CREATE TABLE public.notification_preferences(user_id uuid PRIMARY KEY, allow_promo boolean DEFAULT true, allow_price_alerts boolean DEFAULT true);
CREATE TABLE public.product_views(user_id uuid, product_id uuid, viewed_at timestamptz DEFAULT now());
CREATE TABLE public.stores(slug text, is_active boolean DEFAULT true);
CREATE FUNCTION public.is_blocked_between(_a uuid, _b uuid) RETURNS boolean LANGUAGE sql AS $$ SELECT false; $$;
CREATE FUNCTION public.enforce_message_receipt_only_updates() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RETURN NEW; END; $$;
CREATE TRIGGER trg_enforce_message_receipt_only_updates BEFORE UPDATE ON public.messages
FOR EACH ROW EXECUTE FUNCTION public.enforce_message_receipt_only_updates();
DO $$ DECLARE t text; BEGIN
  FOREACH t IN ARRAY ARRAY['messages','conversations','user_follows','video_likes','video_saves',
    'video_comments','product_comments','products','ml_products','social_videos','favorites'] LOOP
    EXECUTE format('ALTER TABLE public.%I ENABLE ROW LEVEL SECURITY', t);
    EXECUTE format('CREATE POLICY fixture_permissive ON public.%I FOR ALL USING (true) WITH CHECK (true)', t);
  END LOOP;
END $$;
GRANT SELECT,INSERT,UPDATE,DELETE ON ALL TABLES IN SCHEMA public TO authenticated;
GRANT SELECT ON ALL TABLES IN SCHEMA public TO anon;
REVOKE ALL ON public.user_roles FROM authenticated, anon;
CREATE FUNCTION public.assert_true(value boolean, message text) RETURNS void LANGUAGE plpgsql AS $$
BEGIN IF value IS DISTINCT FROM true THEN RAISE EXCEPTION 'ASSERTION FAILED: %', message; END IF; END;
$$;

-- Minimal Storage fixture for profile cover authorization tests.
CREATE SCHEMA storage;
CREATE TABLE storage.buckets(id text PRIMARY KEY, name text, public boolean, file_size_limit bigint, allowed_mime_types text[]);
CREATE TABLE storage.objects(id uuid PRIMARY KEY DEFAULT gen_random_uuid(), bucket_id text REFERENCES storage.buckets(id), name text, UNIQUE(bucket_id,name));
CREATE FUNCTION storage.foldername(name text) RETURNS text[] LANGUAGE sql IMMUTABLE AS $$
  SELECT string_to_array(regexp_replace(name, '/[^/]*$', ''), '/');
$$;
ALTER TABLE storage.objects ENABLE ROW LEVEL SECURITY;
-- Simulate a legacy permissive rule so the new restrictive owner gates are tested.
CREATE POLICY fixture_storage_permissive ON storage.objects FOR ALL USING (true) WITH CHECK (true);
GRANT USAGE ON SCHEMA storage TO anon, authenticated;
GRANT SELECT,INSERT,UPDATE,DELETE ON storage.objects TO anon, authenticated;
