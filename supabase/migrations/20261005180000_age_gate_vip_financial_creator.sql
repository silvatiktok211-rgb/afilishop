begin;

-- Server-side 18+ enforcement for financial, creator and VIP/affiliate surfaces.
-- Restrictive policies are additive to the existing owner/admin policies.
do $$
declare
  table_name text;
  policy_name text;
begin
  foreach table_name in array array[
    'user_points',
    'point_transactions',
    'vip_affiliate_links',
    'commercial_accounts',
    'commercial_account_documents'
  ] loop
    if to_regclass('public.'||table_name) is null then continue; end if;
    execute format('alter table public.%I enable row level security', table_name);
    policy_name := 'age18_'||table_name||'_all';
    execute format('drop policy if exists %I on public.%I', 'age18_'||table_name||'_select', table_name);
    execute format('drop policy if exists %I on public.%I', policy_name, table_name);
    execute format(
      'create policy %I on public.%I as restrictive for all to authenticated using (public.social_features_allowed(auth.uid())) with check (public.social_features_allowed(auth.uid()))',
      policy_name, table_name
    );
  end loop;
end $$;

CREATE OR REPLACE FUNCTION public.vip_get_my_ai_usage()
RETURNS TABLE(used integer, "limit" integer, remaining integer)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  uid uuid := auth.uid();
  v_used integer := 0;
  v_limit integer := 0;
BEGIN
  IF uid IS NULL THEN
    RAISE EXCEPTION 'Usuário não autenticado';
  END IF;
  IF NOT public.social_features_allowed(uid) THEN
    RAISE EXCEPTION 'age_verification_required' USING ERRCODE='42501';
  END IF;

  v_limit := public.vip_ai_daily_limit(uid);

  SELECT COALESCE(v.count, 0)
    INTO v_used
    FROM public.vip_ai_search_usage v
   WHERE v.user_id = uid
     AND v.day = CURRENT_DATE;

  v_used := COALESCE(v_used, 0);
  RETURN QUERY SELECT v_used, v_limit, GREATEST(v_limit - v_used, 0);
END;
$$;

CREATE OR REPLACE FUNCTION public.vip_consume_my_ai_search()
RETURNS TABLE(allowed boolean, used integer, "limit" integer, remaining integer)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  uid uuid := auth.uid();
  v_allowed boolean := false;
  v_used integer := 0;
  v_limit integer := 0;
BEGIN
  IF uid IS NULL THEN
    RAISE EXCEPTION 'Usuário não autenticado';
  END IF;
  IF NOT public.social_features_allowed(uid) THEN
    RAISE EXCEPTION 'age_verification_required' USING ERRCODE='42501';
  END IF;

  v_limit := public.vip_ai_daily_limit(uid);

  SELECT c.allowed, c.used
    INTO v_allowed, v_used
    FROM public.consume_vip_ai_search(uid, CURRENT_DATE, v_limit) c
   LIMIT 1;

  RETURN QUERY
  SELECT COALESCE(v_allowed, false), COALESCE(v_used, 0), v_limit,
         GREATEST(v_limit - COALESCE(v_used, 0), 0);
END;
$$;

CREATE OR REPLACE FUNCTION public.vip_publish_my_product(
  _pending_id uuid,
  _affiliate_url text,
  _snapshot jsonb,
  _category_id uuid
)
RETURNS TABLE(slot integer, ml_product_id uuid, home_product_id uuid)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  uid uuid := auth.uid();
  p public.vip_pending_publications%ROWTYPE;
  v_capacity integer;
  v_slot integer;
  v_ml_id uuid;
  v_home_id uuid;
  v_item_id text;
  v_title text;
  v_description text;
  v_price numeric;
  v_original numeric;
  v_discount integer;
  v_images_json jsonb;
  v_images text[];
  v_thumbnail text;
  v_quantity integer;
  v_available boolean;
  v_attributes jsonb;
  v_reviews jsonb;
  v_rating numeric;
  v_rating_count integer;
  v_free_shipping boolean;
  v_sold integer;
  v_source_url text;
  v_currency text;
BEGIN
  IF uid IS NULL THEN
    RAISE EXCEPTION 'Usuário não autenticado';
  END IF;
  IF NOT public.social_features_allowed(uid) THEN
    RAISE EXCEPTION 'age_verification_required' USING ERRCODE='42501';
  END IF;

  IF _affiliate_url IS NULL OR length(trim(_affiliate_url)) < 8 OR
     trim(_affiliate_url) !~* '^https?://([^/]+\.)?(mercadolivre\.com\.br|mercadolibre\.com|mercadolibre\.com\.[a-z]{2,3}|meli\.la)(/|$)' THEN
    RAISE EXCEPTION 'Link de afiliado do Mercado Livre inválido';
  END IF;

  SELECT * INTO p
    FROM public.vip_pending_publications
   WHERE id = _pending_id
     AND user_id = uid
   FOR UPDATE;

  IF p.id IS NULL THEN
    RAISE EXCEPTION 'Seleção VIP não encontrada';
  END IF;

  IF _snapshot IS NULL OR jsonb_typeof(_snapshot) <> 'object' THEN
    RAISE EXCEPTION 'Dados do produto ausentes';
  END IF;

  v_item_id := upper(regexp_replace(COALESCE(_snapshot->>'itemId', p.ml_product_id, ''), '[^A-Za-z0-9]', '', 'g'));
  IF v_item_id !~ '^MLB[0-9]{6,15}$' THEN
    RAISE EXCEPTION 'Item MLB inválido';
  END IF;

  v_title := trim(COALESCE(_snapshot->>'title', p.title, ''));
  v_description := COALESCE(_snapshot->>'description', '');
  v_price := COALESCE(NULLIF(_snapshot->>'price', '')::numeric, p.price, 0);
  v_original := NULLIF(_snapshot->>'originalPrice', '')::numeric;
  v_thumbnail := COALESCE(_snapshot->>'thumbnail', p.thumbnail, '');
  v_quantity := GREATEST(COALESCE(NULLIF(_snapshot->>'availableQuantity', '')::integer, 1), 0);
  v_available := COALESCE((_snapshot->>'available')::boolean, v_quantity > 0);
  v_attributes := COALESCE(_snapshot->'attributes', '[]'::jsonb);
  v_reviews := COALESCE(_snapshot->'reviews', '[]'::jsonb);
  v_rating := NULLIF(_snapshot->>'ratingAverage', '')::numeric;
  v_rating_count := NULLIF(_snapshot->>'ratingCount', '')::integer;
  v_free_shipping := COALESCE((_snapshot->>'freeShipping')::boolean, false);
  v_sold := GREATEST(COALESCE(NULLIF(_snapshot->>'soldQuantity', '')::integer, 0), 0);
  v_source_url := COALESCE(_snapshot->>'sourceUrl', p.permalink, '');
  v_currency := COALESCE(NULLIF(_snapshot->>'currency', ''), 'BRL');
  v_images_json := COALESCE(_snapshot->'images', '[]'::jsonb);

  IF v_title = '' THEN RAISE EXCEPTION 'Título do produto ausente'; END IF;
  IF v_price <= 0 THEN RAISE EXCEPTION 'Preço do produto inválido'; END IF;
  IF _category_id IS NULL OR NOT EXISTS (SELECT 1 FROM public.categories c WHERE c.id = _category_id) THEN
    RAISE EXCEPTION 'Categoria inválida';
  END IF;
  IF jsonb_typeof(v_images_json) <> 'array' OR jsonb_array_length(v_images_json) < 1 THEN
    RAISE EXCEPTION 'Produto sem fotos válidas';
  END IF;

  SELECT COALESCE(array_agg(value), ARRAY[]::text[])
    INTO v_images
    FROM jsonb_array_elements_text(v_images_json) AS t(value)
   WHERE value <> '';

  IF COALESCE(array_length(v_images, 1), 0) < 1 THEN
    RAISE EXCEPTION 'Produto sem fotos válidas';
  END IF;
  IF v_thumbnail = '' THEN v_thumbnail := v_images[1]; END IF;

  IF v_original IS NOT NULL AND v_original > v_price THEN
    v_discount := round(((v_original - v_price) / v_original) * 100)::integer;
  ELSE
    v_original := NULL;
    v_discount := 0;
  END IF;

  PERFORM pg_advisory_xact_lock(hashtext('vip_publish:' || uid::text));

  SELECT GREATEST(0, COALESCE(slots_total, 0) + COALESCE(extra_slots, 0))
    INTO v_capacity
    FROM public.user_subscriptions
   WHERE user_id = uid
     AND status = 'active'
     AND (expires_at IS NULL OR expires_at > now())
   LIMIT 1;

  IF v_capacity IS NULL OR v_capacity < 1 THEN
    RAISE EXCEPTION 'Usuário sem plano ativo com slots disponíveis';
  END IF;

  IF (SELECT count(*) FROM public.ml_products WHERE user_id = uid) >= v_capacity THEN
    RAISE EXCEPTION 'Sem slots disponíveis. Faça upgrade do seu plano.';
  END IF;

  SELECT candidate INTO v_slot
    FROM generate_series(1, v_capacity) candidate
   WHERE NOT EXISTS (
     SELECT 1 FROM public.ml_products m
      WHERE m.user_id = uid AND m.slot_number = candidate
   )
   ORDER BY candidate
   LIMIT 1;

  IF v_slot IS NULL THEN
    RAISE EXCEPTION 'Não foi possível reservar um slot';
  END IF;

  INSERT INTO public.ml_products (
    user_id, slot_number, ml_item_id, affiliate_link, original_affiliate_url,
    title, description, current_price, original_price, discount_percentage,
    images, thumbnail, availability, quantity, attributes, reviews,
    rating_average, rating_count, free_shipping, sold_quantity, last_updated
  ) VALUES (
    uid, v_slot, v_item_id, trim(_affiliate_url), trim(_affiliate_url),
    v_title, v_description, v_price, v_original, v_discount,
    v_images_json, v_thumbnail, v_available, v_quantity, v_attributes, v_reviews,
    v_rating, v_rating_count, v_free_shipping, v_sold, now()
  ) RETURNING id INTO v_ml_id;

  INSERT INTO public.products (
    title, description, price, currency, image_url, affiliate_url,
    original_affiliate_url, source_url, category_id, created_by,
    old_price, discount_percentage, images, free_shipping
  ) VALUES (
    v_title, v_description, v_price, v_currency, v_thumbnail, trim(_affiliate_url),
    trim(_affiliate_url), v_source_url, _category_id, uid,
    v_original, NULLIF(v_discount, 0), v_images, v_free_shipping
  ) RETURNING id INTO v_home_id;

  DELETE FROM public.vip_pending_publications
   WHERE id = _pending_id AND user_id = uid;

  RETURN QUERY SELECT v_slot, v_ml_id, v_home_id;
END;
$$;

CREATE OR REPLACE FUNCTION public.vip_delete_my_product(_slot integer)
RETURNS boolean
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  uid uuid := auth.uid();
  v_affiliate text;
BEGIN
  IF uid IS NULL THEN RAISE EXCEPTION 'Usuário não autenticado'; END IF;
  IF NOT public.social_features_allowed(uid) THEN
    RAISE EXCEPTION 'age_verification_required' USING ERRCODE='42501';
  END IF;
  IF _slot IS NULL OR _slot < 1 THEN RETURN false; END IF;

  SELECT affiliate_link INTO v_affiliate
    FROM public.ml_products
   WHERE user_id = uid AND slot_number = _slot
   FOR UPDATE;

  IF v_affiliate IS NULL THEN RETURN false; END IF;

  DELETE FROM public.products
   WHERE created_by = uid AND affiliate_url = v_affiliate;

  DELETE FROM public.ml_products
   WHERE user_id = uid AND slot_number = _slot;

  RETURN true;
END;
$$;

REVOKE ALL ON FUNCTION public.vip_get_my_ai_usage() FROM PUBLIC;
REVOKE ALL ON FUNCTION public.vip_consume_my_ai_search() FROM PUBLIC;
REVOKE ALL ON FUNCTION public.vip_publish_my_product(uuid, text, jsonb, uuid) FROM PUBLIC;
REVOKE ALL ON FUNCTION public.vip_delete_my_product(integer) FROM PUBLIC;

GRANT EXECUTE ON FUNCTION public.vip_get_my_ai_usage() TO authenticated;
GRANT EXECUTE ON FUNCTION public.vip_consume_my_ai_search() TO authenticated;
GRANT EXECUTE ON FUNCTION public.vip_publish_my_product(uuid, text, jsonb, uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION public.vip_delete_my_product(integer) TO authenticated;


CREATE OR REPLACE FUNCTION public.get_creator_vip_analytics(
  _since timestamptz DEFAULT (now() - interval '30 days')
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  _user_id uuid := auth.uid();
  _product_views bigint := 0;
  _product_clicks bigint := 0;
  _video_views bigint := 0;
  _lifetime_video_views bigint := 0;
  _lifetime_video_likes bigint := 0;
  _product_count bigint := 0;
  _video_count bigint := 0;
  _top_products jsonb := '[]'::jsonb;
BEGIN
  IF _user_id IS NULL THEN
    RAISE EXCEPTION 'Authentication required';
  END IF;

  IF NOT public.social_features_allowed(_user_id) THEN
    RAISE EXCEPTION 'age_verification_required' USING ERRCODE='42501';
  END IF;

  IF public.effective_tier(_user_id) < 2
     AND NOT public.has_any_role(
       _user_id,
       ARRAY['admin'::public.app_role, 'editor'::public.app_role]
     ) THEN
    RAISE EXCEPTION 'VIP creator analytics required';
  END IF;

  IF _since IS NULL OR _since > now() THEN
    _since := now() - interval '30 days';
  END IF;

  -- Prevent callers from requesting an unbounded history window.
  _since := GREATEST(_since, now() - interval '366 days');

  WITH owned_products AS (
    SELECT id
    FROM public.products
    WHERE created_by = _user_id
  ),
  views_by_product AS (
    SELECT pv.product_id, count(*)::bigint AS views
    FROM public.product_views pv
    JOIN owned_products op ON op.id = pv.product_id
    WHERE pv.viewed_at >= _since
    GROUP BY pv.product_id
  ),
  clicks_by_product AS (
    SELECT pc.product_id, count(*)::bigint AS clicks
    FROM public.product_clicks pc
    JOIN owned_products op ON op.id = pc.product_id
    WHERE pc.clicked_at >= _since
    GROUP BY pc.product_id
  )
  SELECT
    count(op.id)::bigint,
    coalesce(sum(v.views), 0)::bigint,
    coalesce(sum(c.clicks), 0)::bigint
  INTO _product_count, _product_views, _product_clicks
  FROM owned_products op
  LEFT JOIN views_by_product v ON v.product_id = op.id
  LEFT JOIN clicks_by_product c ON c.product_id = op.id;

  WITH owned_products AS (
    SELECT id, title, image_url
    FROM public.products
    WHERE created_by = _user_id
  ),
  views_by_product AS (
    SELECT pv.product_id, count(*)::bigint AS views
    FROM public.product_views pv
    JOIN owned_products op ON op.id = pv.product_id
    WHERE pv.viewed_at >= _since
    GROUP BY pv.product_id
  ),
  clicks_by_product AS (
    SELECT pc.product_id, count(*)::bigint AS clicks
    FROM public.product_clicks pc
    JOIN owned_products op ON op.id = pc.product_id
    WHERE pc.clicked_at >= _since
    GROUP BY pc.product_id
  )
  SELECT coalesce(
    jsonb_agg(
      jsonb_build_object(
        'id', ranked.id,
        'title', ranked.title,
        'image_url', ranked.image_url,
        'views', ranked.views,
        'clicks', ranked.clicks,
        'ctr_pct', ranked.ctr_pct
      )
      ORDER BY ranked.clicks DESC, ranked.views DESC, ranked.title
    ),
    '[]'::jsonb
  )
  INTO _top_products
  FROM (
    SELECT
      op.id,
      op.title,
      op.image_url,
      coalesce(v.views, 0)::bigint AS views,
      coalesce(c.clicks, 0)::bigint AS clicks,
      CASE
        WHEN coalesce(v.views, 0) > 0
          THEN round((coalesce(c.clicks, 0)::numeric / v.views::numeric) * 100, 1)
        ELSE 0
      END AS ctr_pct
    FROM owned_products op
    LEFT JOIN views_by_product v ON v.product_id = op.id
    LEFT JOIN clicks_by_product c ON c.product_id = op.id
    ORDER BY clicks DESC, views DESC, op.title
    LIMIT 5
  ) ranked;

  SELECT
    count(*)::bigint,
    coalesce(sum(views_count), 0)::bigint,
    coalesce(sum(likes_count), 0)::bigint
  INTO _video_count, _lifetime_video_views, _lifetime_video_likes
  FROM public.social_videos
  WHERE user_id = _user_id;

  SELECT count(*)::bigint
  INTO _video_views
  FROM public.video_view_events vve
  JOIN public.social_videos sv ON sv.id = vve.video_id
  WHERE sv.user_id = _user_id
    AND vve.created_at >= _since;

  RETURN jsonb_build_object(
    'product_views', _product_views,
    'product_clicks', _product_clicks,
    'product_ctr_pct', CASE
      WHEN _product_views > 0
        THEN round((_product_clicks::numeric / _product_views::numeric) * 100, 1)
      ELSE 0
    END,
    'video_views', _video_views,
    'lifetime_video_views', _lifetime_video_views,
    'lifetime_video_likes', _lifetime_video_likes,
    'product_count', _product_count,
    'video_count', _video_count,
    'top_products', _top_products,
    'generated_at', now()
  );
END;
$$;

REVOKE ALL ON FUNCTION public.get_creator_vip_analytics(timestamptz) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.get_creator_vip_analytics(timestamptz) TO authenticated, service_role;


revoke all on function public.get_creator_vip_analytics(timestamptz) from public, anon;
grant execute on function public.get_creator_vip_analytics(timestamptz) to authenticated, service_role;

notify pgrst,'reload schema';
commit;
