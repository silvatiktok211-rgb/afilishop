CREATE OR REPLACE FUNCTION public.vip_ml_proxy_request(_path text)
RETURNS bigint
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, net
AS $$
DECLARE
  uid uuid := auth.uid();
  token text;
  v_request_id bigint;
  allowed boolean := false;
BEGIN
  IF uid IS NULL THEN RAISE EXCEPTION 'Usuário não autenticado'; END IF;
  IF COALESCE(public.effective_tier(uid), 0) < 1 AND NOT public.has_role(uid, 'admin'::public.app_role) THEN
    RAISE EXCEPTION 'Recurso exclusivo para VIP';
  END IF;
  IF _path IS NULL OR length(_path) < 2 OR length(_path) > 2000 OR left(_path, 1) <> '/' THEN
    RAISE EXCEPTION 'Rota inválida';
  END IF;
  IF _path LIKE '%://%' OR _path LIKE '%..%' OR _path ~ '[\r\n]' THEN
    RAISE EXCEPTION 'Rota inválida';
  END IF;

  allowed :=
       _path ~ '^/items/MLB[0-9]{6,15}($|/(sale_price|prices|description)(\?|$))'
    OR _path ~ '^/products/MLB[0-9]{6,15}($|/items(\?|$))'
    OR _path ~ '^/products/search\?'
    OR _path ~ '^/sites/MLB/(domain_discovery/search|search)\?'
    OR _path ~ '^/categories/MLB[0-9]+$'
    OR _path ~ '^/user-products/MLBU[0-9]{4,18}$'
    OR _path ~ '^/users/[0-9]+/items/search\?';

  IF NOT allowed THEN RAISE EXCEPTION 'Rota do Mercado Livre não permitida'; END IF;

  SELECT access_token INTO token
    FROM public.ml_integration
   WHERE status = 'connected' AND access_token IS NOT NULL AND length(access_token) > 10
   ORDER BY updated_at DESC LIMIT 1;

  IF token IS NULL THEN
    SELECT access_token INTO token
      FROM public.ml_config
     WHERE is_active = true AND access_token IS NOT NULL AND length(access_token) > 10
     ORDER BY updated_at DESC LIMIT 1;
  END IF;

  IF token IS NULL THEN RAISE EXCEPTION 'Mercado Livre não conectado'; END IF;

  SELECT net.http_get(
    url := 'https://api.mercadolibre.com' || _path,
    headers := jsonb_build_object('Authorization', 'Bearer ' || token, 'Accept', 'application/json'),
    timeout_milliseconds := 12000
  ) INTO v_request_id;

  INSERT INTO public.vip_ml_proxy_requests(request_id, user_id)
  VALUES (v_request_id, uid)
  ON CONFLICT (request_id) DO UPDATE SET user_id = EXCLUDED.user_id, created_at = now();

  DELETE FROM public.vip_ml_proxy_requests WHERE created_at < now() - interval '15 minutes';
  RETURN v_request_id;
END;
$$;

REVOKE ALL ON FUNCTION public.vip_ml_proxy_request(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.vip_ml_proxy_request(text) TO authenticated;
