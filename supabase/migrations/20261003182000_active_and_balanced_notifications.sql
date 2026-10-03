BEGIN;
ALTER TABLE public.notifications ADD COLUMN IF NOT EXISTS is_active boolean NOT NULL DEFAULT true,
  ADD COLUMN IF NOT EXISTS expires_at timestamptz;
CREATE INDEX notifications_active_user ON public.notifications(user_id, created_at DESC) WHERE is_active;

CREATE OR REPLACE FUNCTION public.notification_route_is_valid(_link text, _viewer uuid)
RETURNS boolean LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = '' AS $$
DECLARE route text; target uuid; slug text;
BEGIN
  IF _link IS NULL OR length(_link) > 1000 THEN RETURN false; END IF;
  route := regexp_replace(_link, '^https://(afilishop[.]lovable[.]app|afilishop[.]com|www[.]afilishop[.]com)', '', 'i');
  IF route !~ '^/' OR route ~ '^//' THEN RETURN false; END IF;
  IF route ~ '^/(produto|product|produtos)/[0-9a-fA-F-]{36}$' THEN
    target := split_part(route, '/', 3)::uuid;
    RETURN EXISTS (SELECT 1 FROM public.products p WHERE p.id = target AND NOT p.moderation_disabled)
      OR EXISTS (SELECT 1 FROM public.ml_products p WHERE p.id = target AND p.availability AND NOT p.moderation_disabled);
  ELSIF route ~ '^/(perfil|profile)/[0-9a-fA-F-]{36}$' THEN
    target := split_part(route, '/', 3)::uuid;
    RETURN EXISTS (SELECT 1 FROM public.profiles_public p WHERE p.id = target);
  ELSIF route ~ '^/(videos[?]v=|videos/|video/)[0-9a-fA-F-]{36}$' THEN
    target := regexp_replace(route, '^/(videos[?]v=|videos/|video/)', '')::uuid;
    RETURN EXISTS (SELECT 1 FROM public.social_videos v WHERE v.id = target AND v.is_active AND NOT v.moderation_disabled);
  ELSIF route ~ '^/(mensagens|mensagem|conversation)/[0-9a-fA-F-]{36}$' THEN
    target := split_part(route, '/', 3)::uuid;
    RETURN EXISTS (SELECT 1 FROM public.conversations c WHERE c.id = target AND (c.user_a = _viewer OR c.user_b = _viewer));
  ELSIF route ~ '^/(loja|store)/[a-zA-Z0-9_-]+$' THEN
    slug := split_part(route, '/', 3);
    RETURN EXISTS (SELECT 1 FROM public.stores s WHERE s.slug = slug AND s.is_active);
  END IF;
  RETURN route IN ('/','/home','/videos','/perfil','/profile','/comunidade','/community','/mensagens',
    '/notificacoes','/notifications','/explorar','/explore','/buscar','/search','/postar','/upload',
    '/live','/lives','/ao-vivo','/vip','/planos','/dashboard-vip','/conta','/account',
    '/conta/configuracoes','/account/settings','/conta/perfil','/account/profile','/commercial-account','/conta-comercial');
EXCEPTION WHEN invalid_text_representation THEN RETURN false;
END;
$$;
REVOKE ALL ON FUNCTION public.notification_route_is_valid(text,uuid) FROM PUBLIC, anon, authenticated;

CREATE FUNCTION public.active_notifications_get()
RETURNS SETOF public.notifications LANGUAGE sql STABLE SECURITY DEFINER SET search_path = '' AS $$
  SELECT (jsonb_populate_record(NULL::public.notifications,
    to_jsonb(n) || jsonb_build_object('read_at', coalesce(s.read_at, n.read_at)))).*
  FROM public.notifications n
    LEFT JOIN public.notification_user_states s ON s.notification_id = n.id AND s.user_id = auth.uid()
    LEFT JOIN public.notification_preferences prefs ON prefs.user_id = auth.uid()
  WHERE public.account_is_active(auth.uid()) AND (n.user_id = auth.uid() OR n.user_id IS NULL)
    AND n.is_active AND (n.expires_at IS NULL OR n.expires_at > now()) AND s.dismissed_at IS NULL
    AND (n.created_at > now() - interval '30 days' OR n.is_system_protected)
    AND (n.type::text NOT IN ('promo','new_product','abandoned_cart','opportunity','upgrade_suggestion') OR coalesce(prefs.allow_promo, true))
    AND (n.type::text NOT IN ('price_drop','price_up','product_back','price_reduction','favorite_discount') OR coalesce(prefs.allow_price_alerts, true))
    AND public.notification_route_is_valid(n.link, auth.uid())
  ORDER BY n.created_at DESC LIMIT 80;
$$;

CREATE SCHEMA IF NOT EXISTS notifications_private;
REVOKE ALL ON SCHEMA notifications_private FROM PUBLIC, anon, authenticated;
CREATE TABLE notifications_private.recommendations (
  user_id uuid NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
  product_id uuid NOT NULL REFERENCES public.products(id) ON DELETE CASCADE,
  notification_id uuid REFERENCES public.notifications(id) ON DELETE SET NULL,
  created_at timestamptz NOT NULL DEFAULT now(), PRIMARY KEY(user_id, product_id)
);
CREATE INDEX recommendation_frequency ON notifications_private.recommendations(user_id, created_at DESC);
ALTER TABLE notifications_private.recommendations ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON notifications_private.recommendations FROM PUBLIC, anon, authenticated;

CREATE FUNCTION public.refresh_smart_notifications()
RETURNS boolean LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE me uuid := auth.uid(); candidate public.products; notification_id uuid;
BEGIN
  IF NOT public.account_is_active(me) THEN RETURN false; END IF;
  -- Serializes concurrent devices: repeated calls cannot bypass frequency limits.
  PERFORM pg_advisory_xact_lock(hashtextextended('smart-notifications:' || me::text, 0));
  IF EXISTS (SELECT 1 FROM public.notification_preferences WHERE user_id = me AND allow_promo = false) THEN RETURN false; END IF;
  IF EXISTS (SELECT 1 FROM notifications_private.recommendations WHERE user_id = me AND created_at > now() - interval '24 hours')
     OR (SELECT count(*) FROM notifications_private.recommendations WHERE user_id = me AND created_at > now() - interval '7 days') >= 3 THEN RETURN false; END IF;
  IF EXISTS (SELECT 1 FROM notifications_private.recommendations r JOIN public.notifications n ON n.id = r.notification_id
    LEFT JOIN public.notification_user_states s ON s.notification_id = n.id AND s.user_id = me
    WHERE r.user_id = me AND n.is_active AND n.read_at IS NULL AND s.read_at IS NULL AND s.dismissed_at IS NULL
      AND (n.expires_at IS NULL OR n.expires_at > now())) THEN RETURN false; END IF;
  -- No interest history means no recommendation. No fabricated or global blasts.
  SELECT p.* INTO candidate FROM public.products p
  WHERE NOT p.moderation_disabled AND p.created_at > now() - interval '7 days' AND p.category_id IS NOT NULL
    AND p.created_by IS DISTINCT FROM me
    AND NOT EXISTS (SELECT 1 FROM notifications_private.recommendations r WHERE r.user_id = me AND r.product_id = p.id)
    AND NOT EXISTS (SELECT 1 FROM public.product_views v WHERE v.user_id = me AND v.product_id = p.id)
    AND NOT EXISTS (SELECT 1 FROM public.favorites f WHERE f.user_id = me AND f.product_id = p.id)
    AND EXISTS (
      SELECT 1 FROM public.products interest WHERE interest.category_id = p.category_id AND (
        EXISTS (SELECT 1 FROM public.favorites f WHERE f.user_id = me AND f.product_id = interest.id)
        OR EXISTS (SELECT 1 FROM public.product_views v WHERE v.user_id = me AND v.product_id = interest.id AND v.viewed_at > now() - interval '30 days')
      )
    )
  ORDER BY p.created_at DESC, p.id LIMIT 1;
  IF NOT FOUND THEN RETURN false; END IF;
  INSERT INTO public.notifications(user_id,title,body,type,link,product_id,is_active,expires_at)
    VALUES (me,'Novidade para você',left(candidate.title,160),'promo','/produto/' || candidate.id, candidate.id,true,now() + interval '7 days')
    RETURNING id INTO notification_id;
  INSERT INTO notifications_private.recommendations(user_id,product_id,notification_id) VALUES (me,candidate.id,notification_id);
  RETURN true;
END;
$$;
REVOKE ALL ON FUNCTION public.active_notifications_get(), public.refresh_smart_notifications() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.active_notifications_get(), public.refresh_smart_notifications() TO authenticated;
NOTIFY pgrst, 'reload schema';
COMMIT;
