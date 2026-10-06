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
CREATE FUNCTION public.has_any_role(_user_id uuid, _roles public.app_role[]) RETURNS boolean
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT EXISTS (
    SELECT 1 FROM public.user_roles
     WHERE user_id=_user_id AND role = ANY(_roles)
  );
$$;

CREATE TABLE public.categories(
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  slug text UNIQUE,
  name text,
  icon text
);
CREATE TABLE public.products(
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  title text,
  description text,
  price numeric,
  currency text DEFAULT 'BRL',
  image_url text,
  affiliate_url text,
  original_affiliate_url text,
  source_url text,
  category_id uuid REFERENCES public.categories(id),
  created_by uuid,
  old_price numeric,
  discount_percentage integer,
  images text[],
  free_shipping boolean DEFAULT false,
  priority_tier integer DEFAULT 0,
  created_at timestamptz DEFAULT now()
);
CREATE TABLE public.user_subscriptions(
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid UNIQUE NOT NULL,
  tier integer NOT NULL DEFAULT 0,
  slots_total integer NOT NULL DEFAULT 1,
  slots_used integer NOT NULL DEFAULT 0,
  extra_slots integer NOT NULL DEFAULT 0,
  status text NOT NULL DEFAULT 'active',
  expires_at timestamptz,
  created_at timestamptz DEFAULT now(),
  updated_at timestamptz DEFAULT now()
);
CREATE TABLE public.ml_products(
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid,
  slot_number integer,
  ml_item_id text,
  affiliate_link text,
  original_affiliate_url text,
  title text,
  description text,
  current_price numeric,
  original_price numeric,
  discount_percentage integer,
  images jsonb DEFAULT '[]'::jsonb,
  thumbnail text,
  availability boolean DEFAULT true,
  quantity integer DEFAULT 0,
  attributes jsonb DEFAULT '[]'::jsonb,
  reviews jsonb DEFAULT '[]'::jsonb,
  rating_average numeric,
  rating_count integer,
  free_shipping boolean DEFAULT false,
  sold_quantity integer DEFAULT 0,
  last_updated timestamptz DEFAULT now()
);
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
  updated_at timestamptz DEFAULT now(),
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
  last_message_sender uuid,
  created_at timestamptz DEFAULT now(),
  updated_at timestamptz DEFAULT now()
);
CREATE TABLE public.messages(
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  conversation_id uuid REFERENCES public.conversations(id),
  sender_id uuid,
  content text,
  read_at timestamptz,
  delivered_at timestamptz,
  reply_to_id uuid,
  attachment_type text,
  attachment_url text,
  is_flagged boolean NOT NULL DEFAULT false,
  flag_reason text,
  flag_severity text,
  edited_at timestamptz,
  deleted_at timestamptz,
  created_at timestamptz DEFAULT now()
);
CREATE TABLE public.video_comments(id uuid PRIMARY KEY, video_id uuid REFERENCES public.social_videos(id), user_id uuid, content text, created_at timestamptz DEFAULT now());
CREATE TABLE public.product_comments(id uuid PRIMARY KEY, product_id uuid, user_id uuid, content text, created_at timestamptz DEFAULT now());
CREATE TABLE public.video_likes(video_id uuid, user_id uuid, created_at timestamptz DEFAULT now(), PRIMARY KEY(video_id,user_id));
CREATE TABLE public.video_saves(video_id uuid, user_id uuid, created_at timestamptz DEFAULT now(), PRIMARY KEY(video_id,user_id));
CREATE TABLE public.video_view_events(
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  video_id uuid NOT NULL REFERENCES public.social_videos(id) ON DELETE CASCADE,
  user_id uuid,
  progress_pct integer NOT NULL DEFAULT 0 CHECK (progress_pct >= 0 AND progress_pct <= 100),
  completed boolean NOT NULL DEFAULT false,
  duration_seconds integer,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE public.user_follows(follower_id uuid, following_id uuid, created_at timestamptz DEFAULT now(), PRIMARY KEY(follower_id, following_id));
CREATE TABLE public.blocked_users(
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  blocker_id uuid NOT NULL,
  blocked_id uuid NOT NULL,
  created_at timestamptz DEFAULT now(),
  UNIQUE(blocker_id, blocked_id)
);
CREATE TABLE public.favorites(user_id uuid, product_id uuid);
CREATE TABLE public.user_reports(id uuid, reported_user_id uuid, reason text, status text, created_at timestamptz);
CREATE TABLE public.point_transactions(id uuid, user_id uuid, delta integer, reason text, created_at timestamptz);
CREATE TABLE public.notifications(id uuid PRIMARY KEY DEFAULT gen_random_uuid(), user_id uuid, title text,
  body text, type public.notification_type, link text, product_id uuid, read_at timestamptz,
  created_at timestamptz DEFAULT now(), is_system_protected boolean DEFAULT false);
CREATE TABLE public.notification_user_states(notification_id uuid, user_id uuid, read_at timestamptz, dismissed_at timestamptz);
CREATE TABLE public.notification_preferences(user_id uuid PRIMARY KEY, allow_promo boolean DEFAULT true, allow_price_alerts boolean DEFAULT true);
CREATE TABLE public.product_views(
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid,
  product_id uuid,
  viewed_at timestamptz DEFAULT now()
);
CREATE TABLE public.product_clicks(
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid,
  product_id uuid,
  store_name text,
  source text DEFAULT 'android',
  clicked_at timestamptz DEFAULT now()
);
CREATE TABLE public.stores(slug text, is_active boolean DEFAULT true);
CREATE FUNCTION public.effective_tier(_user_id uuid) RETURNS integer
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT CASE
    WHEN public.has_any_role(_user_id, ARRAY['admin'::public.app_role,'editor'::public.app_role]) THEN 3
    ELSE COALESCE((
      SELECT tier FROM public.user_subscriptions
       WHERE user_id=_user_id AND status='active'
         AND (expires_at IS NULL OR expires_at > now())
       LIMIT 1
    ),0)
  END;
$$;
CREATE FUNCTION public.vip_ai_daily_limit(_user_id uuid) RETURNS integer
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT CASE WHEN public.effective_tier(_user_id) >= 0 THEN 20 ELSE 0 END;
$$;
CREATE FUNCTION public.consume_vip_ai_search(_user_id uuid, _day date, _limit integer)
RETURNS TABLE(allowed boolean, used integer)
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE next_count integer;
BEGIN
  INSERT INTO public.vip_ai_search_usage(user_id,day,count,updated_at)
  VALUES(_user_id,_day,0,now())
  ON CONFLICT(user_id,day) DO NOTHING;
  UPDATE public.vip_ai_search_usage
     SET count=count+1,updated_at=now()
   WHERE user_id=_user_id AND day=_day AND count < greatest(_limit,0)
   RETURNING count INTO next_count;
  RETURN QUERY SELECT next_count IS NOT NULL, COALESCE(next_count,0);
END;
$$;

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
