BEGIN;

DO $$
BEGIN
  IF NOT EXISTS (
    SELECT 1
    FROM pg_constraint
    WHERE conname = 'profiles_bio_length_check'
      AND conrelid = 'public.profiles'::regclass
  ) THEN
    ALTER TABLE public.profiles
      ADD CONSTRAINT profiles_bio_length_check
      CHECK (bio IS NULL OR char_length(bio) <= 160);
  END IF;
END
$$;

CREATE INDEX IF NOT EXISTS idx_products_created_by
  ON public.products(created_by);

CREATE INDEX IF NOT EXISTS idx_product_clicks_product_clicked
  ON public.product_clicks(product_id, clicked_at DESC);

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

COMMENT ON FUNCTION public.get_creator_vip_analytics(timestamptz) IS
  'Returns private aggregate product and video analytics for the authenticated PRO/VIP creator.';

COMMIT;
