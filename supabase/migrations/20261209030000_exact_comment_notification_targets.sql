BEGIN;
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
  ELSIF route ~ '^/videos[?]v=[0-9a-fA-F-]{36}&commentId=[0-9a-fA-F-]{36}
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

 THEN
    target := split_part(split_part(route, '&', 1), '=', 2)::uuid;
    RETURN EXISTS (SELECT 1 FROM public.social_videos v
      WHERE v.id = target AND v.is_active AND NOT v.moderation_disabled)
      AND EXISTS (SELECT 1 FROM public.video_comments c WHERE c.video_id = target
        AND c.id = split_part(route, 'commentId=', 2)::uuid);
  ELSIF route ~ '^/(videos[?]v=|videos/|video/)[0-9a-fA-F-]{36}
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

 THEN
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


CREATE OR REPLACE FUNCTION public.notify_on_video_comment()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  owner_id uuid;
  parent_author uuid;
  who_name text;
  preview text;
BEGIN
  SELECT user_id INTO owner_id
    FROM public.social_videos
   WHERE id = NEW.video_id;

  SELECT COALESCE(NULLIF(trim(display_name), ''), 'Alguém')
    INTO who_name
    FROM public.profiles
   WHERE id = NEW.user_id;
  who_name := COALESCE(who_name, 'Alguém');
  preview := left(COALESCE(NEW.content, ''), 80);

  IF NEW.parent_id IS NOT NULL THEN
    SELECT user_id INTO parent_author
      FROM public.video_comments
     WHERE id = NEW.parent_id;

    IF parent_author IS NOT NULL AND parent_author <> NEW.user_id THEN
      PERFORM public.upsert_social_notification(
        parent_author,
        'video_reply:comment:' || NEW.id::text,
        'video_reply'::public.notification_type,
        NEW.user_id,
        who_name || ' respondeu ao seu comentário',
        who_name || ' respondeu {count} vezes ao seu comentário',
        preview,
        '/videos?v=' || NEW.video_id::text || '&commentId=' || NEW.id::text
      );
    END IF;
  END IF;

  IF owner_id IS NOT NULL
     AND owner_id <> NEW.user_id
     AND (
       NEW.parent_id IS NULL
       OR owner_id <> COALESCE(parent_author, '00000000-0000-0000-0000-000000000000'::uuid)
     )
  THEN
    PERFORM public.upsert_social_notification(
      owner_id,
      'video_comment:comment:' || NEW.id::text,
      'video_comment'::public.notification_type,
      NEW.user_id,
      who_name || ' comentou no seu vídeo',
      who_name || ' comentou {count} vezes no seu vídeo',
      preview,
      '/videos?v=' || NEW.video_id::text || '&commentId=' || NEW.id::text
    );
  END IF;

  RETURN NEW;
EXCEPTION WHEN OTHERS THEN
  RAISE WARNING 'Video-comment notification skipped: %', SQLERRM;
  RETURN NEW;
END;
$;

REVOKE ALL ON FUNCTION public.notify_on_video_comment() FROM PUBLIC, anon, authenticated;
NOTIFY pgrst, 'reload schema';
COMMIT;
