-- Atomic live viewer counters.
-- Additive migration: no table/column deletion and no data rewrite beyond future RPC calls.

CREATE OR REPLACE FUNCTION public.adjust_live_viewers(
  _live_id uuid,
  _delta integer
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  v_viewers integer;
  v_peak integer;
BEGIN
  IF _delta NOT IN (-1, 1) THEN
    RAISE EXCEPTION 'invalid viewer delta';
  END IF;

  UPDATE public.lives
  SET
    viewers_count = GREATEST(0, viewers_count + _delta),
    peak_viewers = GREATEST(
      peak_viewers,
      GREATEST(0, viewers_count + _delta)
    )
  WHERE id = _live_id
    AND (is_live OR _delta < 0)
  RETURNING viewers_count, peak_viewers
  INTO v_viewers, v_peak;

  IF NOT FOUND THEN
    RETURN jsonb_build_object('ok', false, 'error', 'live_not_active');
  END IF;

  RETURN jsonb_build_object(
    'ok', true,
    'viewers_count', v_viewers,
    'peak_viewers', v_peak
  );
END;
$$;

REVOKE ALL ON FUNCTION public.adjust_live_viewers(uuid, integer) FROM PUBLIC;
REVOKE ALL ON FUNCTION public.adjust_live_viewers(uuid, integer) FROM anon, authenticated;
GRANT EXECUTE ON FUNCTION public.adjust_live_viewers(uuid, integer) TO service_role;
