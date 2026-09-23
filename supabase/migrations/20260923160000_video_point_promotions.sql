-- Native video promotion using the existing points balance as promotional coins.
-- Financial Play Billing remains separate from the promotional economy.
-- Authenticated mutations derive the user from auth.uid(); the client cannot choose another user.

CREATE TABLE IF NOT EXISTS public.video_point_promotion_campaigns (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  request_id uuid NOT NULL,
  user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  video_id uuid NOT NULL REFERENCES public.social_videos(id) ON DELETE CASCADE,
  objective text NOT NULL CHECK (objective IN ('views','profile','product')),
  duration_days integer NOT NULL CHECK (duration_days IN (1,3,7)),
  cost_points integer NOT NULL CHECK (cost_points IN (50,150,300,600)),
  status text NOT NULL DEFAULT 'active' CHECK (status IN ('active','completed','cancelled')),
  starts_at timestamptz NOT NULL DEFAULT now(),
  ends_at timestamptz NOT NULL,
  impressions bigint NOT NULL DEFAULT 0 CHECK (impressions >= 0),
  qualified_views bigint NOT NULL DEFAULT 0 CHECK (qualified_views >= 0),
  profile_visits bigint NOT NULL DEFAULT 0 CHECK (profile_visits >= 0),
  product_clicks bigint NOT NULL DEFAULT 0 CHECK (product_clicks >= 0),
  created_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE(user_id, request_id)
);

CREATE INDEX IF NOT EXISTS video_point_promotion_active_delivery
  ON public.video_point_promotion_campaigns(status, ends_at, starts_at);
CREATE INDEX IF NOT EXISTS video_point_promotion_owner
  ON public.video_point_promotion_campaigns(user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS video_point_promotion_video
  ON public.video_point_promotion_campaigns(video_id, created_at DESC);

CREATE TABLE IF NOT EXISTS public.video_point_promotion_events (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  campaign_id uuid NOT NULL REFERENCES public.video_point_promotion_campaigns(id) ON DELETE CASCADE,
  viewer_key uuid NOT NULL,
  event_type text NOT NULL CHECK (event_type IN ('impression','qualified_view','profile_visit','product_click')),
  event_day date NOT NULL DEFAULT current_date,
  created_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE(campaign_id, viewer_key, event_type, event_day)
);

CREATE INDEX IF NOT EXISTS video_point_promotion_events_campaign
  ON public.video_point_promotion_events(campaign_id, created_at DESC);

CREATE TABLE IF NOT EXISTS public.video_watch_rewards (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  video_id uuid NOT NULL REFERENCES public.social_videos(id) ON DELETE CASCADE,
  reward_day date NOT NULL DEFAULT current_date,
  created_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE(user_id, video_id, reward_day)
);

CREATE INDEX IF NOT EXISTS video_watch_rewards_daily
  ON public.video_watch_rewards(user_id, reward_day);

ALTER TABLE public.video_point_promotion_campaigns ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.video_point_promotion_events ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.video_watch_rewards ENABLE ROW LEVEL SECURITY;

REVOKE ALL ON public.video_point_promotion_campaigns,
  public.video_point_promotion_events,
  public.video_watch_rewards
FROM PUBLIC, anon, authenticated;

GRANT ALL ON public.video_point_promotion_campaigns,
  public.video_point_promotion_events,
  public.video_watch_rewards
TO service_role;

CREATE OR REPLACE FUNCTION public.native_owner_point_video_promotions()
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
  _user_id uuid := auth.uid();
  _balance integer := 0;
  _count integer := 0;
  _campaigns jsonb := '[]'::jsonb;
BEGIN
  IF _user_id IS NULL THEN
    RAISE EXCEPTION 'promotion_unauthorized';
  END IF;

  SELECT COALESCE(balance,0)
  INTO _balance
  FROM public.user_points
  WHERE user_id = _user_id;

  SELECT COUNT(*)
  INTO _count
  FROM public.video_point_promotion_campaigns
  WHERE user_id = _user_id;

  SELECT COALESCE(
    jsonb_agg(
      jsonb_build_object(
        'campaignId', c.id,
        'videoId', c.video_id,
        'objective', c.objective,
        'durationDays', c.duration_days,
        'costPoints', c.cost_points,
        'status', CASE
          WHEN c.status = 'active' AND c.ends_at <= now() THEN 'completed'
          ELSE c.status
        END,
        'startsAt', c.starts_at,
        'endsAt', c.ends_at,
        'impressions', c.impressions,
        'qualifiedViews', c.qualified_views,
        'profileVisits', c.profile_visits,
        'productClicks', c.product_clicks,
        'createdAt', c.created_at
      )
      ORDER BY c.created_at DESC
    ),
    '[]'::jsonb
  )
  INTO _campaigns
  FROM (
    SELECT *
    FROM public.video_point_promotion_campaigns
    WHERE user_id = _user_id
    ORDER BY created_at DESC
    LIMIT 30
  ) c;

  RETURN jsonb_build_object(
    'ok', true,
    'pointsBalance', COALESCE(_balance,0),
    'firstBoostOfferAvailable', _count = 0,
    'campaigns', _campaigns,
    'retryable', true
  );
END;
$$;

CREATE OR REPLACE FUNCTION public.native_create_point_video_promotion(
  _request_id uuid,
  _video_id uuid,
  _objective text,
  _duration_days integer,
  _cost_points integer
) RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
  _user_id uuid := auth.uid();
  previous public.video_point_promotion_campaigns%ROWTYPE;
  owned_video public.social_videos%ROWTYPE;
  current_balance integer := 0;
  campaigns_count integer := 0;
  campaign public.video_point_promotion_campaigns%ROWTYPE;
BEGIN
  IF _user_id IS NULL THEN
    RAISE EXCEPTION 'promotion_unauthorized';
  END IF;
  IF _request_id IS NULL OR _video_id IS NULL THEN
    RAISE EXCEPTION 'promotion_invalid_request';
  END IF;
  IF _objective NOT IN ('views','profile','product') THEN
    RAISE EXCEPTION 'promotion_invalid_objective';
  END IF;
  IF _duration_days NOT IN (1,3,7) OR _cost_points NOT IN (50,150,300,600) THEN
    RAISE EXCEPTION 'promotion_invalid_budget';
  END IF;

  -- Same lock namespace used by gift spending, preventing simultaneous overspend.
  PERFORM pg_advisory_xact_lock(hashtext('points|' || _user_id::text)::bigint);

  SELECT * INTO previous
  FROM public.video_point_promotion_campaigns
  WHERE user_id = _user_id AND request_id = _request_id;

  IF previous.id IS NOT NULL THEN
    SELECT COALESCE(balance,0)
    INTO current_balance
    FROM public.user_points
    WHERE user_id = _user_id;

    RETURN jsonb_build_object(
      'campaignId', previous.id,
      'videoId', previous.video_id,
      'objective', previous.objective,
      'durationDays', previous.duration_days,
      'costPoints', previous.cost_points,
      'status', CASE WHEN previous.ends_at <= now() THEN 'completed' ELSE previous.status END,
      'startsAt', previous.starts_at,
      'endsAt', previous.ends_at,
      'pointsBalance', COALESCE(current_balance,0),
      'replayed', true
    );
  END IF;

  SELECT COUNT(*)
  INTO campaigns_count
  FROM public.video_point_promotion_campaigns
  WHERE user_id = _user_id;

  IF campaigns_count = 0 AND _cost_points <> 50 THEN
    RAISE EXCEPTION 'promotion_invalid_budget';
  END IF;
  IF campaigns_count > 0 AND _cost_points NOT IN (150,300,600) THEN
    RAISE EXCEPTION 'promotion_first_offer_unavailable';
  END IF;

  SELECT * INTO owned_video
  FROM public.social_videos
  WHERE id = _video_id
    AND user_id = _user_id
    AND is_active = true
  FOR UPDATE;

  IF owned_video.id IS NULL THEN
    RAISE EXCEPTION 'promotion_video_not_owned';
  END IF;

  IF _objective = 'product'
     AND owned_video.product_id IS NULL
     AND COALESCE(owned_video.product_external_url,'') = '' THEN
    RAISE EXCEPTION 'promotion_product_required';
  END IF;

  IF EXISTS (
    SELECT 1
    FROM public.video_point_promotion_campaigns
    WHERE user_id = _user_id
      AND video_id = _video_id
      AND status = 'active'
      AND ends_at > now()
  ) THEN
    RAISE EXCEPTION 'promotion_already_active';
  END IF;

  SELECT COALESCE(balance,0)
  INTO current_balance
  FROM public.user_points
  WHERE user_id = _user_id
  FOR UPDATE;

  IF COALESCE(current_balance,0) < _cost_points THEN
    RAISE EXCEPTION 'promotion_insufficient_points';
  END IF;

  INSERT INTO public.point_transactions(user_id, delta, reason, ref_id)
  VALUES (_user_id, -_cost_points, 'video_promotion', _video_id);

  INSERT INTO public.video_point_promotion_campaigns(
    request_id, user_id, video_id, objective, duration_days, cost_points, ends_at
  ) VALUES (
    _request_id,
    _user_id,
    _video_id,
    _objective,
    _duration_days,
    _cost_points,
    now() + make_interval(days => _duration_days)
  )
  RETURNING * INTO campaign;

  RETURN jsonb_build_object(
    'campaignId', campaign.id,
    'videoId', campaign.video_id,
    'objective', campaign.objective,
    'durationDays', campaign.duration_days,
    'costPoints', campaign.cost_points,
    'status', campaign.status,
    'startsAt', campaign.starts_at,
    'endsAt', campaign.ends_at,
    'pointsBalance', GREATEST(current_balance - _cost_points, 0),
    'replayed', false
  );
END;
$$;

CREATE OR REPLACE FUNCTION public.native_active_point_video_promotions(
  _limit integer DEFAULT 8
)
RETURNS TABLE(
  campaign_id uuid,
  video_id uuid,
  objective text,
  ends_at timestamptz
)
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
  SELECT c.id, c.video_id, c.objective, c.ends_at
  FROM public.video_point_promotion_campaigns c
  JOIN public.social_videos v
    ON v.id = c.video_id
   AND v.is_active = true
  WHERE c.status = 'active'
    AND c.starts_at <= now()
    AND c.ends_at > now()
  ORDER BY
    (c.cost_points::numeric / GREATEST(c.impressions + 1, 1)) DESC,
    c.starts_at ASC,
    c.id ASC
  LIMIT LEAST(GREATEST(COALESCE(_limit, 8), 1), 20);
$$;

CREATE OR REPLACE FUNCTION public.native_record_point_promotion_event(
  _campaign_id uuid,
  _viewer_key uuid,
  _event_type text
) RETURNS boolean
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
  inserted_id uuid;
BEGIN
  IF _campaign_id IS NULL
     OR _viewer_key IS NULL
     OR _event_type NOT IN ('impression','qualified_view','profile_visit','product_click') THEN
    RETURN false;
  END IF;

  IF NOT EXISTS (
    SELECT 1
    FROM public.video_point_promotion_campaigns
    WHERE id = _campaign_id
      AND status = 'active'
      AND starts_at <= now()
      AND ends_at > now()
  ) THEN
    RETURN false;
  END IF;

  INSERT INTO public.video_point_promotion_events(
    campaign_id, viewer_key, event_type
  ) VALUES (
    _campaign_id, _viewer_key, _event_type
  )
  ON CONFLICT(campaign_id, viewer_key, event_type, event_day) DO NOTHING
  RETURNING id INTO inserted_id;

  IF inserted_id IS NULL THEN
    RETURN false;
  END IF;

  UPDATE public.video_point_promotion_campaigns
  SET
    impressions = impressions + CASE WHEN _event_type = 'impression' THEN 1 ELSE 0 END,
    qualified_views = qualified_views + CASE WHEN _event_type = 'qualified_view' THEN 1 ELSE 0 END,
    profile_visits = profile_visits + CASE WHEN _event_type = 'profile_visit' THEN 1 ELSE 0 END,
    product_clicks = product_clicks + CASE WHEN _event_type = 'product_click' THEN 1 ELSE 0 END
  WHERE id = _campaign_id;

  RETURN true;
END;
$$;

CREATE OR REPLACE FUNCTION public.native_reward_video_watch(
  _video_id uuid
) RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
  _user_id uuid := auth.uid();
  current_balance integer := 0;
  rewarded_today integer := 0;
  inserted_id uuid;
  video_owner uuid;
  daily_cap integer := 20;
BEGIN
  IF _user_id IS NULL THEN
    RAISE EXCEPTION 'promotion_unauthorized';
  END IF;
  IF _video_id IS NULL THEN
    RETURN jsonb_build_object(
      'ok', true,
      'credited', false,
      'delta', 0,
      'pointsBalance', 0,
      'dailyRemaining', 0
    );
  END IF;

  SELECT user_id
  INTO video_owner
  FROM public.social_videos
  WHERE id = _video_id
    AND is_active = true;

  SELECT COALESCE(balance,0)
  INTO current_balance
  FROM public.user_points
  WHERE user_id = _user_id;

  IF video_owner IS NULL OR video_owner = _user_id THEN
    RETURN jsonb_build_object(
      'ok', true,
      'credited', false,
      'delta', 0,
      'pointsBalance', COALESCE(current_balance,0),
      'dailyRemaining', 0
    );
  END IF;

  PERFORM pg_advisory_xact_lock(hashtext('watch-reward|' || _user_id::text)::bigint);

  SELECT COUNT(*)
  INTO rewarded_today
  FROM public.video_watch_rewards
  WHERE user_id = _user_id
    AND reward_day = current_date;

  IF rewarded_today >= daily_cap THEN
    RETURN jsonb_build_object(
      'ok', true,
      'credited', false,
      'delta', 0,
      'pointsBalance', COALESCE(current_balance,0),
      'dailyRemaining', 0
    );
  END IF;

  INSERT INTO public.video_watch_rewards(user_id, video_id)
  VALUES (_user_id, _video_id)
  ON CONFLICT(user_id, video_id, reward_day) DO NOTHING
  RETURNING id INTO inserted_id;

  IF inserted_id IS NULL THEN
    RETURN jsonb_build_object(
      'ok', true,
      'credited', false,
      'delta', 0,
      'pointsBalance', COALESCE(current_balance,0),
      'dailyRemaining', GREATEST(daily_cap - rewarded_today, 0)
    );
  END IF;

  INSERT INTO public.point_transactions(user_id, delta, reason, ref_id)
  VALUES (_user_id, 1, 'video_watch', _video_id);

  RETURN jsonb_build_object(
    'ok', true,
    'credited', true,
    'delta', 1,
    'pointsBalance', COALESCE(current_balance,0) + 1,
    'dailyRemaining', GREATEST(daily_cap - rewarded_today - 1, 0)
  );
END;
$$;

REVOKE ALL ON FUNCTION
  public.native_owner_point_video_promotions(),
  public.native_create_point_video_promotion(uuid,uuid,text,integer,integer),
  public.native_active_point_video_promotions(integer),
  public.native_record_point_promotion_event(uuid,uuid,text),
  public.native_reward_video_watch(uuid)
FROM PUBLIC, anon, authenticated;

GRANT EXECUTE ON FUNCTION
  public.native_owner_point_video_promotions(),
  public.native_create_point_video_promotion(uuid,uuid,text,integer,integer),
  public.native_reward_video_watch(uuid)
TO authenticated;

GRANT EXECUTE ON FUNCTION
  public.native_active_point_video_promotions(integer),
  public.native_record_point_promotion_event(uuid,uuid,text)
TO anon, authenticated;

GRANT EXECUTE ON FUNCTION
  public.native_owner_point_video_promotions(),
  public.native_create_point_video_promotion(uuid,uuid,text,integer,integer),
  public.native_active_point_video_promotions(integer),
  public.native_record_point_promotion_event(uuid,uuid,text),
  public.native_reward_video_watch(uuid)
TO service_role;
