-- Security hardening for points and live gifts.
-- 1) Block direct client inserts into point_transactions.
-- 2) Make point awards atomic and server-only.
-- 3) Make live-gift point spending atomic and server-only.

DROP POLICY IF EXISTS "Users insert own tx" ON public.point_transactions;
REVOKE INSERT ON TABLE public.point_transactions FROM anon, authenticated;

CREATE OR REPLACE FUNCTION public.award_points_guarded(
  _user_id uuid,
  _reason text,
  _ref_id uuid,
  _delta integer,
  _throttle_seconds integer
)
RETURNS TABLE(allowed boolean, delta integer)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  _recent boolean;
BEGIN
  IF _user_id IS NULL OR _delta <= 0 OR _throttle_seconds < 0 THEN
    RETURN QUERY SELECT false, 0;
    RETURN;
  END IF;

  PERFORM pg_advisory_xact_lock(
    hashtext(_user_id::text || '|' || coalesce(_reason, '') || '|' || coalesce(_ref_id::text, ''))::bigint
  );

  SELECT EXISTS (
    SELECT 1
    FROM public.point_transactions pt
    WHERE pt.user_id = _user_id
      AND pt.reason = _reason
      AND pt.created_at >= now() - make_interval(secs => _throttle_seconds)
      AND (_ref_id IS NULL OR pt.ref_id = _ref_id)
  ) INTO _recent;

  IF _recent THEN
    RETURN QUERY SELECT false, 0;
    RETURN;
  END IF;

  INSERT INTO public.point_transactions(user_id, delta, reason, ref_id)
  VALUES (_user_id, _delta, _reason, _ref_id);

  RETURN QUERY SELECT true, _delta;
END;
$$;

REVOKE ALL ON FUNCTION public.award_points_guarded(uuid, text, uuid, integer, integer) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.award_points_guarded(uuid, text, uuid, integer, integer) TO service_role;

CREATE OR REPLACE FUNCTION public.send_live_gift_guarded(
  _user_id uuid,
  _live_id uuid,
  _gift_id uuid,
  _quantity integer
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  _gift public.live_gifts%ROWTYPE;
  _balance integer := 0;
  _total integer := 0;
  _live_active boolean := false;
BEGIN
  IF _user_id IS NULL OR _live_id IS NULL OR _gift_id IS NULL OR _quantity < 1 OR _quantity > 99 THEN
    RETURN jsonb_build_object('ok', false, 'error', 'invalid_request');
  END IF;

  SELECT is_live INTO _live_active
  FROM public.lives
  WHERE id = _live_id;

  IF coalesce(_live_active, false) IS NOT TRUE THEN
    RETURN jsonb_build_object('ok', false, 'error', 'live_not_active');
  END IF;

  SELECT * INTO _gift
  FROM public.live_gifts
  WHERE id = _gift_id AND is_active = true;

  IF NOT FOUND THEN
    RETURN jsonb_build_object('ok', false, 'error', 'gift_unavailable');
  END IF;

  _total := coalesce(_gift.cost_points, 0) * _quantity;

  IF _total > 0 THEN
    PERFORM pg_advisory_xact_lock(hashtext('points|' || _user_id::text)::bigint);

    SELECT balance INTO _balance
    FROM public.user_points
    WHERE user_id = _user_id
    FOR UPDATE;

    _balance := coalesce(_balance, 0);
    IF _balance < _total THEN
      RETURN jsonb_build_object(
        'ok', false,
        'error', 'insufficient_points',
        'required', _total,
        'balance', _balance
      );
    END IF;

    INSERT INTO public.point_transactions(user_id, delta, reason, ref_id)
    VALUES (_user_id, -_total, 'live_gift', _live_id);
  END IF;

  INSERT INTO public.live_gift_sends(live_id, sender_id, gift_id, quantity)
  VALUES (_live_id, _user_id, _gift_id, _quantity);

  RETURN jsonb_build_object('ok', true, 'cost', _total);
END;
$$;

REVOKE ALL ON FUNCTION public.send_live_gift_guarded(uuid, uuid, uuid, integer) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.send_live_gift_guarded(uuid, uuid, uuid, integer) TO service_role;
