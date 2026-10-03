BEGIN;

ALTER TABLE public.profiles ADD COLUMN IF NOT EXISTS posting_paused boolean NOT NULL DEFAULT false;
ALTER TABLE public.social_videos ADD COLUMN IF NOT EXISTS moderation_disabled boolean NOT NULL DEFAULT false;
ALTER TABLE public.products ADD COLUMN IF NOT EXISTS moderation_disabled boolean NOT NULL DEFAULT false;
ALTER TABLE public.ml_products ADD COLUMN IF NOT EXISTS moderation_disabled boolean NOT NULL DEFAULT false;
ALTER TABLE public.video_comments ADD COLUMN IF NOT EXISTS likes_count integer NOT NULL DEFAULT 0,
  ADD COLUMN IF NOT EXISTS edited_at timestamptz;
ALTER TABLE public.product_comments ADD COLUMN IF NOT EXISTS edited_at timestamptz;
ALTER TABLE public.messages ADD COLUMN IF NOT EXISTS likes_count integer NOT NULL DEFAULT 0;

CREATE OR REPLACE FUNCTION public.account_is_active(_id uuid)
RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER SET search_path = '' AS $$
  SELECT EXISTS (SELECT 1 FROM public.profiles p WHERE p.id = _id
    AND NOT coalesce(p.is_banned, false) AND p.status = 'active');
$$;
REVOKE ALL ON FUNCTION public.account_is_active(uuid) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.account_is_active(uuid) TO authenticated;

-- Restrictive policies also apply when an old permissive owner policy is present.
DO $$ DECLARE t text; BEGIN
  FOREACH t IN ARRAY ARRAY['messages','conversations','user_follows','video_likes','video_saves',
    'video_comments','product_comments','products','ml_products','social_videos','favorites'] LOOP
    EXECUTE format('CREATE POLICY account_active_gate ON public.%I AS RESTRICTIVE FOR ALL TO authenticated
      USING (public.account_is_active(auth.uid())) WITH CHECK (public.account_is_active(auth.uid()))', t);
  END LOOP;
END $$;

CREATE OR REPLACE FUNCTION public.protect_account_moderation()
RETURNS trigger LANGUAGE plpgsql SET search_path = '' AS $$
BEGIN
  IF auth.uid() IS NOT NULL AND NOT public.has_role(auth.uid(), 'admin'::public.app_role) THEN
    NEW.is_banned := OLD.is_banned;
    NEW.posting_paused := OLD.posting_paused;
    NEW.status := OLD.status;
  END IF;
  RETURN NEW;
END;
$$;
CREATE TRIGGER protect_account_moderation BEFORE UPDATE ON public.profiles
FOR EACH ROW EXECUTE FUNCTION public.protect_account_moderation();

CREATE OR REPLACE FUNCTION public.enforce_content_moderation()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE owner_id uuid; row_data jsonb := to_jsonb(NEW);
BEGIN
  owner_id := coalesce((row_data->>'user_id')::uuid, (row_data->>'created_by')::uuid);
  -- Trusted publishing services must respect pauses on the content owner's account.
  IF TG_OP = 'INSERT' AND owner_id IS NOT NULL AND NOT coalesce(public.has_role(auth.uid(), 'admin'::public.app_role), false)
    AND (NOT public.account_is_active(owner_id) OR EXISTS (
      SELECT 1 FROM public.profiles WHERE id = owner_id AND posting_paused
    )) THEN RAISE EXCEPTION 'Posting paused' USING ERRCODE = '42501'; END IF;
  IF auth.uid() IS NOT NULL AND NOT public.has_role(auth.uid(), 'admin'::public.app_role) THEN
    IF TG_OP = 'INSERT' OR (to_jsonb(NEW) - ARRAY['likes_count','comments_count','saves_count','shares_count','views_count','updated_at','last_updated'])
        IS DISTINCT FROM (to_jsonb(OLD) - ARRAY['likes_count','comments_count','saves_count','shares_count','views_count','updated_at','last_updated']) THEN
      IF NOT public.account_is_active(auth.uid()) OR EXISTS (
        SELECT 1 FROM public.profiles WHERE id = auth.uid() AND posting_paused
      ) THEN RAISE EXCEPTION 'Posting paused' USING ERRCODE = '42501'; END IF;
    END IF;
    IF TG_OP = 'INSERT' THEN NEW.moderation_disabled := false;
    ELSE NEW.moderation_disabled := OLD.moderation_disabled; END IF;
  END IF;
  -- Background synchronization must not reactivate moderated content either.
  IF NEW.moderation_disabled THEN
    IF TG_TABLE_NAME = 'social_videos' THEN NEW.is_active := false;
    ELSIF TG_TABLE_NAME = 'ml_products' THEN NEW.availability := false; END IF;
  END IF;
  RETURN NEW;
END;
$$;
CREATE TRIGGER enforce_content_moderation BEFORE INSERT OR UPDATE ON public.social_videos
FOR EACH ROW EXECUTE FUNCTION public.enforce_content_moderation();
CREATE TRIGGER enforce_content_moderation BEFORE INSERT OR UPDATE ON public.products
FOR EACH ROW EXECUTE FUNCTION public.enforce_content_moderation();
CREATE TRIGGER enforce_content_moderation BEFORE INSERT OR UPDATE ON public.ml_products
FOR EACH ROW EXECUTE FUNCTION public.enforce_content_moderation();
CREATE POLICY moderated_content_gate ON public.products AS RESTRICTIVE FOR SELECT
USING (NOT moderation_disabled OR auth.uid() = created_by OR public.has_role(auth.uid(), 'admin'::public.app_role));
CREATE POLICY moderated_content_gate ON public.ml_products AS RESTRICTIVE FOR SELECT
USING (NOT moderation_disabled OR auth.uid() = user_id OR public.has_role(auth.uid(), 'admin'::public.app_role));
CREATE POLICY moderated_content_gate ON public.social_videos AS RESTRICTIVE FOR SELECT
USING (NOT moderation_disabled OR auth.uid() = user_id OR public.has_role(auth.uid(), 'admin'::public.app_role));

CREATE TABLE public.moderation_audit (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), actor_id uuid NOT NULL,
  user_id uuid NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
  action text NOT NULL, reason text NOT NULL DEFAULT '', created_at timestamptz NOT NULL DEFAULT now()
);
ALTER TABLE public.moderation_audit ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.moderation_audit FROM anon, authenticated;
GRANT SELECT ON public.moderation_audit TO authenticated;
CREATE POLICY admins_read_audit ON public.moderation_audit FOR SELECT TO authenticated
USING (public.has_role(auth.uid(), 'admin'::public.app_role));

CREATE OR REPLACE FUNCTION public.admin_moderate_user(_user_id uuid, _action text, _reason text DEFAULT '')
RETURNS boolean LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
BEGIN
  IF NOT public.has_role(auth.uid(), 'admin'::public.app_role) OR NOT public.account_is_active(auth.uid()) THEN
    RAISE EXCEPTION 'Administrator required' USING ERRCODE = '42501'; END IF;
  IF _user_id = auth.uid() OR public.has_role(_user_id, 'admin'::public.app_role) THEN
    RAISE EXCEPTION 'Cannot moderate an administrator' USING ERRCODE = '42501'; END IF;
  PERFORM 1 FROM public.profiles WHERE id = _user_id FOR UPDATE;
  IF NOT FOUND THEN RAISE EXCEPTION 'Unknown account' USING ERRCODE = '22023'; END IF;
  CASE _action
    WHEN 'ban' THEN UPDATE public.profiles SET is_banned = true, status = 'banned' WHERE id = _user_id;
    WHEN 'unban' THEN UPDATE public.profiles SET is_banned = false, status = 'active' WHERE id = _user_id;
    WHEN 'pause' THEN UPDATE public.profiles SET posting_paused = true WHERE id = _user_id;
    WHEN 'resume' THEN UPDATE public.profiles SET posting_paused = false WHERE id = _user_id;
    WHEN 'hide_content' THEN
      UPDATE public.social_videos SET moderation_disabled = true, is_active = false WHERE user_id = _user_id;
      UPDATE public.products SET moderation_disabled = true WHERE created_by = _user_id;
      UPDATE public.ml_products SET moderation_disabled = true, availability = false WHERE user_id = _user_id;
    ELSE RAISE EXCEPTION 'Unknown action' USING ERRCODE = '22023';
  END CASE;
  INSERT INTO public.moderation_audit(actor_id, user_id, action, reason)
  VALUES (auth.uid(), _user_id, _action, left(coalesce(_reason, ''), 500));
  RETURN true;
END;
$$;

CREATE OR REPLACE FUNCTION public.admin_deactivate_video(_video_id uuid)
RETURNS boolean LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE owner_id uuid;
BEGIN
  IF NOT public.has_role(auth.uid(), 'admin'::public.app_role) OR NOT public.account_is_active(auth.uid()) THEN
    RAISE EXCEPTION 'Administrator required' USING ERRCODE = '42501'; END IF;
  UPDATE public.social_videos SET is_active = false, moderation_disabled = true
  WHERE id = _video_id RETURNING user_id INTO owner_id;
  IF NOT FOUND THEN RAISE EXCEPTION 'Unknown video' USING ERRCODE = '22023'; END IF;
  INSERT INTO public.moderation_audit(actor_id, user_id, action, reason)
  VALUES (auth.uid(), owner_id, 'deactivate_video', _video_id::text);
  RETURN true;
END;
$$;

CREATE OR REPLACE FUNCTION public.admin_user_history(_user_id uuid)
RETURNS TABLE(id text, kind text, detail text, created_at timestamptz)
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = '' AS $$
BEGIN
  IF NOT public.has_role(auth.uid(), 'admin'::public.app_role) OR NOT public.account_is_active(auth.uid()) THEN
    RAISE EXCEPTION 'Administrator required' USING ERRCODE = '42501'; END IF;
  RETURN QUERY SELECT e.id, e.kind, e.detail, e.created_at FROM (
    SELECT p.id::text, 'account'::text AS kind, coalesce(p.display_name, 'Conta criada') AS detail, p.created_at
      FROM public.profiles p WHERE p.id = _user_id
    UNION ALL SELECT a.id::text, a.action, a.reason, a.created_at FROM public.moderation_audit a WHERE a.user_id = _user_id
    UNION ALL SELECT v.id::text, 'video', coalesce(v.description, '') || ' · ativo: ' || v.is_active, v.created_at
      FROM public.social_videos v WHERE v.user_id = _user_id
    UNION ALL SELECT p.id::text, 'product', p.title, p.created_at FROM public.products p WHERE p.created_by = _user_id
    UNION ALL SELECT c.id::text, 'comment', c.content, c.created_at FROM public.video_comments c WHERE c.user_id = _user_id
    UNION ALL SELECT r.id::text, 'report', r.status || ' · ' || r.reason, r.created_at FROM public.user_reports r WHERE r.reported_user_id = _user_id
    UNION ALL SELECT t.id::text, 'points', t.delta::text || ' · ' || t.reason, t.created_at FROM public.point_transactions t WHERE t.user_id = _user_id
  ) e ORDER BY e.created_at DESC, e.id LIMIT 100;
END;
$$;

-- Serialize reads with inserts; a new message arriving after the lock keeps its unread badge.
CREATE OR REPLACE FUNCTION public.mark_conversation_read(conv_id uuid)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE me uuid := auth.uid(); c public.conversations;
BEGIN
  IF NOT public.account_is_active(me) THEN RAISE EXCEPTION 'Active account required' USING ERRCODE = '42501'; END IF;
  SELECT * INTO c FROM public.conversations WHERE id = conv_id FOR UPDATE;
  IF NOT FOUND OR (c.user_a <> me AND c.user_b <> me) THEN
    RAISE EXCEPTION 'Conversation unavailable' USING ERRCODE = '42501'; END IF;
  UPDATE public.messages SET read_at = now() WHERE conversation_id = conv_id AND sender_id <> me AND read_at IS NULL;
  UPDATE public.conversations SET unread_a = CASE WHEN c.user_a = me THEN 0 ELSE unread_a END,
    unread_b = CASE WHEN c.user_b = me THEN 0 ELSE unread_b END WHERE id = conv_id;
  UPDATE public.notifications SET read_at = coalesce(read_at, now()) WHERE user_id = me
    AND link IN ('/mensagens/' || conv_id::text, '/mensagem/' || conv_id::text, '/conversation/' || conv_id::text);
END;
$$;

CREATE OR REPLACE FUNCTION public.social_users_get(_user_id uuid, _followers boolean, _query text DEFAULT '', _offset integer DEFAULT 0)
RETURNS TABLE(id uuid, display_name text, avatar_url text, bio text, verification_type text, following boolean, mutual boolean)
LANGUAGE sql STABLE SECURITY INVOKER SET search_path = '' AS $$
  SELECT p.id, p.display_name, p.avatar_url, p.bio, p.verification_type,
    EXISTS (SELECT 1 FROM public.user_follows own WHERE own.follower_id = auth.uid() AND own.following_id = p.id),
    EXISTS (SELECT 1 FROM public.user_follows own WHERE own.follower_id = auth.uid() AND own.following_id = p.id)
      AND EXISTS (SELECT 1 FROM public.user_follows back WHERE back.follower_id = p.id AND back.following_id = auth.uid())
  FROM public.user_follows f JOIN public.profiles_public p
    ON p.id = CASE WHEN _followers THEN f.follower_id ELSE f.following_id END
  WHERE CASE WHEN _followers THEN f.following_id = _user_id ELSE f.follower_id = _user_id END
    AND (nullif(trim(_query), '') IS NULL OR p.display_name ILIKE '%' || left(_query, 80) || '%')
  ORDER BY f.created_at DESC, p.id LIMIT 30 OFFSET greatest(0, least(_offset, 10000));
$$;

CREATE FUNCTION public.set_social_follow(_target_user_id uuid, _following boolean)
RETURNS boolean LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE me uuid := auth.uid();
BEGIN
  IF NOT public.account_is_active(me) OR NOT public.account_is_active(_target_user_id) OR me = _target_user_id THEN
    RAISE EXCEPTION 'Follow unavailable' USING ERRCODE = '42501'; END IF;
  IF _following IS NULL THEN RAISE EXCEPTION 'Follow state required' USING ERRCODE = '22023'; END IF;
  IF _following THEN INSERT INTO public.user_follows(follower_id,following_id) VALUES (me,_target_user_id) ON CONFLICT DO NOTHING;
  ELSE DELETE FROM public.user_follows WHERE follower_id = me AND following_id = _target_user_id; END IF;
  RETURN _following;
END;
$$;
REVOKE ALL ON FUNCTION public.set_social_follow(uuid,boolean) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.set_social_follow(uuid,boolean) TO authenticated;

CREATE TABLE public.video_comment_likes (
  comment_id uuid NOT NULL REFERENCES public.video_comments(id) ON DELETE CASCADE,
  user_id uuid NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
  created_at timestamptz NOT NULL DEFAULT now(), PRIMARY KEY(comment_id, user_id)
);
CREATE TABLE public.message_likes (
  message_id uuid NOT NULL REFERENCES public.messages(id) ON DELETE CASCADE,
  user_id uuid NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
  created_at timestamptz NOT NULL DEFAULT now(), PRIMARY KEY(message_id, user_id)
);
ALTER TABLE public.video_comment_likes ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.message_likes ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.video_comment_likes, public.message_likes FROM anon, authenticated;
GRANT SELECT ON public.video_comment_likes TO anon, authenticated;
CREATE POLICY public_comment_likes ON public.video_comment_likes FOR SELECT USING (true);
-- No direct private-message reaction reads; the RPC verifies membership.

CREATE FUNCTION public.enforce_social_like_count()
RETURNS trigger LANGUAGE plpgsql SET search_path = '' AS $$
BEGIN
  IF TG_OP = 'INSERT' THEN NEW.likes_count := 0;
  ELSIF NEW.likes_count IS DISTINCT FROM OLD.likes_count AND current_user NOT IN ('postgres', 'supabase_admin') THEN
    RAISE EXCEPTION 'Derived like count' USING ERRCODE = '42501';
  END IF;
  RETURN NEW;
END;
$$;
CREATE TRIGGER enforce_social_like_count BEFORE INSERT OR UPDATE ON public.video_comments
FOR EACH ROW EXECUTE FUNCTION public.enforce_social_like_count();
CREATE TRIGGER enforce_social_like_count BEFORE INSERT ON public.messages
FOR EACH ROW EXECUTE FUNCTION public.enforce_social_like_count();

CREATE OR REPLACE FUNCTION public.edit_social_text(_kind text, _id uuid, _content text)
RETURNS boolean LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE me uuid := auth.uid(); value text := trim(_content);
BEGIN
  IF NOT public.account_is_active(me) THEN RAISE EXCEPTION 'Active account required' USING ERRCODE = '42501'; END IF;
  IF value IS NULL OR length(value) < 1 OR length(value) > (CASE WHEN _kind = 'message' THEN 4000 ELSE 500 END) THEN
    RAISE EXCEPTION 'Invalid text' USING ERRCODE = '22023'; END IF;
  CASE _kind
    WHEN 'video' THEN UPDATE public.video_comments SET content = value, edited_at = now()
      WHERE id = _id AND user_id = me AND EXISTS (SELECT 1 FROM public.social_videos v WHERE v.id = video_id AND v.is_active);
    WHEN 'product' THEN UPDATE public.product_comments SET content = value, edited_at = now() WHERE id = _id AND user_id = me;
    WHEN 'message' THEN UPDATE public.messages m SET content = value, edited_at = now()
      WHERE m.id = _id AND m.sender_id = me AND m.deleted_at IS NULL
        AND EXISTS (SELECT 1 FROM public.conversations c WHERE c.id = m.conversation_id
          AND (c.user_a = me OR c.user_b = me) AND c.status = 'accepted'
          AND NOT public.is_blocked_between(c.user_a, c.user_b));
    ELSE RAISE EXCEPTION 'Unknown kind' USING ERRCODE = '22023';
  END CASE;
  IF NOT FOUND THEN RAISE EXCEPTION 'Text unavailable or not owned' USING ERRCODE = '42501'; END IF;
  RETURN true;
END;
$$;

CREATE OR REPLACE FUNCTION public.set_social_like(_kind text, _id uuid, _liked boolean)
RETURNS TABLE(id uuid, liked boolean, likes_count integer)
LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE me uuid := auth.uid(); total integer;
BEGIN
  IF NOT public.account_is_active(me) THEN RAISE EXCEPTION 'Active account required' USING ERRCODE = '42501'; END IF;
  IF _liked IS NULL THEN RAISE EXCEPTION 'Like state required' USING ERRCODE = '22023'; END IF;
  IF _kind = 'video' THEN
    PERFORM 1 FROM public.video_comments c JOIN public.social_videos v ON v.id = c.video_id
      WHERE c.id = _id AND v.is_active FOR UPDATE OF c;
    IF NOT FOUND THEN RAISE EXCEPTION 'Comment unavailable' USING ERRCODE = '42501'; END IF;
    IF _liked THEN INSERT INTO public.video_comment_likes VALUES (_id, me, now()) ON CONFLICT DO NOTHING;
    ELSE DELETE FROM public.video_comment_likes WHERE comment_id = _id AND user_id = me; END IF;
    SELECT count(*)::integer INTO total FROM public.video_comment_likes WHERE comment_id = _id;
    UPDATE public.video_comments SET likes_count = total WHERE public.video_comments.id = _id;
  ELSIF _kind = 'message' THEN
    PERFORM 1 FROM public.messages m JOIN public.conversations c ON c.id = m.conversation_id
      WHERE m.id = _id AND m.deleted_at IS NULL AND (c.user_a = me OR c.user_b = me)
        AND c.status = 'accepted' AND NOT public.is_blocked_between(c.user_a, c.user_b) FOR UPDATE OF m;
    IF NOT FOUND THEN RAISE EXCEPTION 'Message unavailable' USING ERRCODE = '42501'; END IF;
    IF _liked THEN INSERT INTO public.message_likes VALUES (_id, me, now()) ON CONFLICT DO NOTHING;
    ELSE DELETE FROM public.message_likes WHERE message_id = _id AND user_id = me; END IF;
    SELECT count(*)::integer INTO total FROM public.message_likes WHERE message_id = _id;
    UPDATE public.messages SET likes_count = total WHERE public.messages.id = _id;
  ELSE RAISE EXCEPTION 'Unknown kind' USING ERRCODE = '22023'; END IF;
  RETURN QUERY SELECT _id, _liked, total;
END;
$$;

CREATE OR REPLACE FUNCTION public.social_likes_get(_kind text, _ids uuid[])
RETURNS TABLE(id uuid, liked boolean, likes_count integer)
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = '' AS $$
BEGIN
  IF coalesce(cardinality(_ids), 0) > 200 THEN RAISE EXCEPTION 'Too many records' USING ERRCODE = '22023'; END IF;
  IF _kind = 'video' THEN
    RETURN QUERY SELECT c.id, EXISTS (SELECT 1 FROM public.video_comment_likes l WHERE l.comment_id = c.id AND l.user_id = auth.uid()), c.likes_count
      FROM public.video_comments c JOIN public.social_videos v ON v.id = c.video_id WHERE c.id = ANY(_ids) AND v.is_active;
  ELSIF _kind = 'message' THEN
    IF NOT public.account_is_active(auth.uid()) THEN RAISE EXCEPTION 'Active account required' USING ERRCODE = '42501'; END IF;
    RETURN QUERY SELECT m.id, EXISTS (SELECT 1 FROM public.message_likes l WHERE l.message_id = m.id AND l.user_id = auth.uid()), m.likes_count
      FROM public.messages m JOIN public.conversations c ON c.id = m.conversation_id
      WHERE m.id = ANY(_ids) AND m.deleted_at IS NULL AND (c.user_a = auth.uid() OR c.user_b = auth.uid());
  ELSE RAISE EXCEPTION 'Unknown kind' USING ERRCODE = '22023'; END IF;
END;
$$;

-- Receipt-only trigger already prevents recipients from editing another author's text.
-- Reactions have their own definer RPC; allow its derived counter through that guard.
CREATE OR REPLACE FUNCTION public.enforce_message_receipt_only_updates()
RETURNS trigger LANGUAGE plpgsql SET search_path = '' AS $$
BEGIN
  IF NEW.likes_count IS DISTINCT FROM OLD.likes_count AND current_user NOT IN ('postgres', 'supabase_admin') THEN
    RAISE EXCEPTION 'Derived like count' USING ERRCODE = '42501'; END IF;
  IF auth.uid() IS NOT NULL AND auth.uid() <> OLD.sender_id THEN
    IF (to_jsonb(NEW) - ARRAY['read_at','delivered_at','likes_count']) IS DISTINCT FROM
       (to_jsonb(OLD) - ARRAY['read_at','delivered_at','likes_count']) THEN
      RAISE EXCEPTION 'Recipients may update only receipts' USING ERRCODE = '42501'; END IF;
    -- Only the definer RPC (running as the function owner) may change the counter.
    IF NEW.likes_count IS DISTINCT FROM OLD.likes_count AND current_user NOT IN ('postgres', 'supabase_admin') THEN
      RAISE EXCEPTION 'Derived like count' USING ERRCODE = '42501'; END IF;
  END IF;
  RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION public.admin_moderate_user(uuid,text,text), public.admin_deactivate_video(uuid),
  public.admin_user_history(uuid), public.mark_conversation_read(uuid), public.edit_social_text(text,uuid,text),
  public.set_social_like(text,uuid,boolean), public.social_likes_get(text,uuid[]),
  public.social_users_get(uuid,boolean,text,integer) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.admin_moderate_user(uuid,text,text), public.admin_deactivate_video(uuid),
  public.admin_user_history(uuid), public.mark_conversation_read(uuid), public.edit_social_text(text,uuid,text),
  public.set_social_like(text,uuid,boolean) TO authenticated;
GRANT EXECUTE ON FUNCTION public.social_likes_get(text,uuid[]), public.social_users_get(uuid,boolean,text,integer) TO anon, authenticated;

DO $$ BEGIN
  IF EXISTS (SELECT 1 FROM pg_publication WHERE pubname = 'supabase_realtime') THEN
    IF NOT EXISTS (SELECT 1 FROM pg_publication_tables WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'social_videos') THEN
      ALTER PUBLICATION supabase_realtime ADD TABLE public.social_videos;
    END IF;
  END IF;
END $$;
NOTIFY pgrst, 'reload schema';
COMMIT;
