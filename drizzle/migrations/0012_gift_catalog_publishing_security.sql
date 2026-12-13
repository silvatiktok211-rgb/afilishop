CREATE TABLE public.gift_publication_operations (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  request_id uuid NOT NULL DEFAULT gen_random_uuid(),
  operation text NOT NULL,
  outcome text NOT NULL,
  http_status integer NOT NULL,
  gift_id uuid,
  gift_slug text,
  version integer,
  object_path text,
  details jsonb NOT NULL DEFAULT '{}'::jsonb,
  created_at timestamptz NOT NULL DEFAULT now()
);
GRANT ALL ON public.gift_publication_operations TO service_role;
ALTER TABLE public.gift_publication_operations ENABLE ROW LEVEL SECURITY;
CREATE INDEX gift_publication_operations_created_at_idx ON public.gift_publication_operations (created_at DESC);
CREATE INDEX gift_publication_operations_gift_id_idx ON public.gift_publication_operations (gift_id, created_at DESC);

CREATE TABLE public.gift_deploy_rate_limits (
  bucket text PRIMARY KEY,
  window_started_at timestamptz NOT NULL,
  request_count integer NOT NULL
);
GRANT ALL ON public.gift_deploy_rate_limits TO service_role;
ALTER TABLE public.gift_deploy_rate_limits ENABLE ROW LEVEL SECURITY;

CREATE OR REPLACE FUNCTION public.consume_gift_deploy_rate_limit(_window_start timestamptz, _limit integer)
RETURNS integer
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  v_count integer;
BEGIN
  IF _limit < 1 OR _limit > 1000 THEN
    RAISE EXCEPTION 'invalid rate limit';
  END IF;
  INSERT INTO public.gift_deploy_rate_limits (bucket, window_started_at, request_count)
  VALUES ('gift-publisher', _window_start, 1)
  ON CONFLICT (bucket) DO UPDATE SET
    window_started_at = EXCLUDED.window_started_at,
    request_count = CASE
      WHEN public.gift_deploy_rate_limits.window_started_at = EXCLUDED.window_started_at
      THEN public.gift_deploy_rate_limits.request_count + 1
      ELSE 1
    END
  RETURNING request_count INTO v_count;
  RETURN v_count;
END;
$$;
REVOKE ALL ON FUNCTION public.consume_gift_deploy_rate_limit(timestamptz, integer) FROM public, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.consume_gift_deploy_rate_limit(timestamptz, integer) TO service_role;

CREATE POLICY "Gift catalog files are publicly readable"
ON storage.objects FOR SELECT TO anon, authenticated
USING (bucket_id = 'gift-catalog');