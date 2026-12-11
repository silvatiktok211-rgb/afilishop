-- SQL 09: no qualified video views for guests (preserves historical counts).
BEGIN;
CREATE OR REPLACE FUNCTION public.begin_qualified_video_view(_video_id uuid, _impression_id uuid, _viewer_token text DEFAULT NULL::text, _source text DEFAULT 'feed'::text)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
DECLARE
  actor uuid := auth.uid();
  guest_id uuid;
  actor_key text;
  issued_guest text;
  token_hash text;
  attempt private.video_view_attempts%rowtype;
  last_count timestamptz;
  total bigint;
  current_time_at timestamptz := clock_timestamp();
BEGIN
  IF actor IS NULL THEN
    RETURN jsonb_build_object('ok', false, 'reason', 'login_required');
  END IF;
  SELECT views_count INTO total
  FROM public.social_videos
  WHERE id = _video_id AND is_active;

  IF NOT FOUND OR _impression_id IS NULL THEN
    RETURN jsonb_build_object(
      'ok', false,
      'reason', 'unavailable'
    );
  END IF;

  IF actor IS NOT NULL THEN
    actor_key := 'u:' || actor::text;
  ELSE
    IF nullif(_viewer_token, '') IS NULL THEN
      issued_guest := replace(
        gen_random_uuid()::text || gen_random_uuid()::text,
        '-',
        ''
      );

      token_hash := encode(
        sha256(convert_to(issued_guest, 'UTF8')),
        'hex'
      );

      INSERT INTO private.video_view_guests(token_hash)
      VALUES (token_hash)
      RETURNING viewer_id INTO guest_id;
    ELSE
      IF length(_viewer_token) <> 64 THEN
        RETURN jsonb_build_object(
          'ok', false,
          'reason', 'invalid_guest'
        );
      END IF;

      SELECT viewer_id INTO guest_id
      FROM private.video_view_guests g
      WHERE g.token_hash = encode(
        sha256(convert_to(_viewer_token, 'UTF8')),
        'hex'
      )
      AND g.expires_at > current_time_at;

      IF NOT FOUND THEN
        RETURN jsonb_build_object(
          'ok', false,
          'reason', 'invalid_guest'
        );
      END IF;
    END IF;

    actor_key := 'g:' || guest_id::text;
  END IF;

  PERFORM pg_advisory_xact_lock(
    hashtextextended(actor_key, 801)
  );

  SELECT * INTO attempt
  FROM private.video_view_attempts a
  WHERE a.viewer_key = actor_key
    AND a.video_id = _video_id
    AND a.impression_id = _impression_id;

  IF FOUND THEN
    RETURN jsonb_build_object(
      'ok', true,
      'view_token', attempt.token,
      'viewer_token', issued_guest,
      'views_count', total
    );
  END IF;

  SELECT counted_at INTO last_count
  FROM private.video_view_cooldowns
  WHERE viewer_key = actor_key
    AND video_id = _video_id;

  IF last_count > current_time_at - interval '45 minutes' THEN
    RETURN jsonb_build_object(
      'ok', true,
      'reason', 'cooldown',
      'viewer_token', issued_guest,
      'views_count', total
    );
  END IF;

  IF (
    SELECT count(*)
    FROM private.video_view_attempts
    WHERE viewer_key = actor_key
      AND started_at > current_time_at - interval '1 minute'
  ) >= 60 THEN
    RETURN jsonb_build_object(
      'ok', false,
      'reason', 'rate_limit',
      'retry_after_ms', 60000,
      'viewer_token', issued_guest,
      'views_count', total
    );
  END IF;

  INSERT INTO private.video_view_attempts(
    video_id,
    viewer_key,
    user_id,
    impression_id,
    source
  )
  VALUES (
    _video_id,
    actor_key,
    actor,
    _impression_id,
    left(coalesce(nullif(trim(_source), ''), 'feed'), 32)
  )
  RETURNING * INTO attempt;

  RETURN jsonb_build_object(
    'ok', true,
    'view_token', attempt.token,
    'viewer_token', issued_guest,
    'views_count', total
  );
END;
$function$;

CREATE OR REPLACE FUNCTION public.confirm_qualified_video_view(_view_token uuid, _watch_time_ms bigint, _viewer_token text DEFAULT NULL::text)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
DECLARE
  actor uuid := auth.uid();
  guest_id uuid;
  actor_key text;
  attempt private.video_view_attempts%rowtype;
  last_count timestamptz;
  total bigint;
  elapsed_ms bigint;
  inserted_rows integer;
  current_time_at timestamptz := clock_timestamp();
BEGIN
  IF actor IS NULL THEN
    RETURN jsonb_build_object('ok', false, 'reason', 'login_required');
  END IF;
  IF actor IS NOT NULL THEN
    actor_key := 'u:' || actor::text;
  ELSE
    IF _viewer_token IS NULL
       OR length(_viewer_token) <> 64 THEN
      RETURN jsonb_build_object(
        'ok', false,
        'reason', 'invalid_guest'
      );
    END IF;

    SELECT viewer_id INTO guest_id
    FROM private.video_view_guests g
    WHERE g.token_hash = encode(
      sha256(convert_to(_viewer_token, 'UTF8')),
      'hex'
    )
    AND g.expires_at > current_time_at;

    IF NOT FOUND THEN
      RETURN jsonb_build_object(
        'ok', false,
        'reason', 'invalid_guest'
      );
    END IF;

    actor_key := 'g:' || guest_id::text;
  END IF;

  PERFORM pg_advisory_xact_lock(
    hashtextextended(actor_key, 801)
  );

  SELECT * INTO attempt
  FROM private.video_view_attempts a
  WHERE a.token = _view_token
    AND a.viewer_key = actor_key
  FOR UPDATE;

  IF NOT FOUND THEN
    RETURN jsonb_build_object(
      'ok', false,
      'reason', 'invalid_token'
    );
  END IF;

  SELECT views_count INTO total
  FROM public.social_videos
  WHERE id = attempt.video_id AND is_active;

  IF NOT FOUND THEN
    RETURN jsonb_build_object(
      'ok', false,
      'reason', 'unavailable'
    );
  END IF;

  IF attempt.counted THEN
    RETURN jsonb_build_object(
      'ok', true,
      'counted', false,
      'reason', 'duplicate',
      'views_count', total
    );
  END IF;

  elapsed_ms := floor(
    extract(epoch FROM (
      current_time_at - attempt.started_at
    )) * 1000
  )::bigint;

  IF elapsed_ms > 600000 THEN
    RETURN jsonb_build_object(
      'ok', false,
      'reason', 'expired',
      'views_count', total
    );
  END IF;

  IF coalesce(_watch_time_ms, 0) < 3000 THEN
    RETURN jsonb_build_object(
      'ok', false,
      'reason', 'insufficient_play',
      'views_count', total
    );
  END IF;

  IF elapsed_ms < 3000 THEN
    RETURN jsonb_build_object(
      'ok', false,
      'reason', 'too_early',
      'retry_after_ms', 3000 - elapsed_ms,
      'views_count', total
    );
  END IF;

  IF _watch_time_ms > elapsed_ms + 500 THEN
    RETURN jsonb_build_object(
      'ok', false,
      'reason', 'invalid_time',
      'views_count', total
    );
  END IF;

  SELECT counted_at INTO last_count
  FROM private.video_view_cooldowns
  WHERE viewer_key = actor_key
    AND video_id = attempt.video_id;

  IF last_count > current_time_at - interval '45 minutes' THEN
    RETURN jsonb_build_object(
      'ok', true,
      'counted', false,
      'reason', 'cooldown',
      'views_count', total
    );
  END IF;

  IF (
    SELECT count(*)
    FROM public.video_view_events
    WHERE viewer_key = actor_key
      AND qualified_at > current_time_at - interval '1 minute'
  ) >= 20 THEN
    RETURN jsonb_build_object(
      'ok', false,
      'reason', 'rate_limit',
      'views_count', total
    );
  END IF;

  INSERT INTO public.video_view_events(
    video_id,
    user_id,
    impression_id,
    source,
    viewer_key,
    watch_time_ms,
    qualified_at
  )
  VALUES (
    attempt.video_id,
    actor,
    attempt.impression_id,
    attempt.source,
    actor_key,
    _watch_time_ms,
    current_time_at
  )
  ON CONFLICT (video_id, impression_id)
  WHERE impression_id IS NOT NULL
  DO NOTHING;

  GET DIAGNOSTICS inserted_rows = ROW_COUNT;

  IF inserted_rows = 1 THEN
    INSERT INTO private.video_view_cooldowns(
      viewer_key,
      video_id,
      counted_at
    )
    VALUES (
      actor_key,
      attempt.video_id,
      current_time_at
    )
    ON CONFLICT (viewer_key, video_id)
    DO UPDATE SET counted_at = excluded.counted_at;
  END IF;

  UPDATE private.video_view_attempts
  SET counted = true
  WHERE token = attempt.token;

  SELECT views_count INTO total
  FROM public.social_videos
  WHERE id = attempt.video_id;

  RETURN jsonb_build_object(
    'ok', true,
    'counted', inserted_rows = 1,
    'reason',
      CASE
        WHEN inserted_rows = 1 THEN 'counted'
        ELSE 'duplicate'
      END,
    'views_count', total
  );
END;
$function$;

REVOKE EXECUTE ON FUNCTION public.begin_qualified_video_view(uuid,uuid,text,text) FROM PUBLIC, anon;
REVOKE EXECUTE ON FUNCTION public.confirm_qualified_video_view(uuid,bigint,text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.begin_qualified_video_view(uuid,uuid,text,text) TO authenticated;
GRANT EXECUTE ON FUNCTION public.confirm_qualified_video_view(uuid,bigint,text) TO authenticated;

NOTIFY pgrst, 'reload schema';
COMMIT;

SELECT 'SQL 09' AS etapa,
  has_function_privilege('anon','public.begin_qualified_video_view(uuid,uuid,text,text)','EXECUTE') AS anon_pode_iniciar,
  has_function_privilege('anon','public.confirm_qualified_video_view(uuid,bigint,text)','EXECUTE') AS anon_pode_contar,
  has_function_privilege('authenticated','public.begin_qualified_video_view(uuid,uuid,text,text)','EXECUTE') AS logado_pode_iniciar,
  has_function_privilege('authenticated','public.confirm_qualified_video_view(uuid,bigint,text)','EXECUTE') AS logado_pode_contar;
