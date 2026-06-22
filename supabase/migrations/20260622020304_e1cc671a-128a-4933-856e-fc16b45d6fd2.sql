
-- =====================================================================
-- COMUNIDADE: Chat social evoluído (Fase 1)
-- =====================================================================

-- 1) Evolução de tabelas existentes -----------------------------------
ALTER TABLE public.messages
  ADD COLUMN IF NOT EXISTS reply_to_id uuid REFERENCES public.messages(id) ON DELETE SET NULL,
  ADD COLUMN IF NOT EXISTS delivered_at timestamptz,
  ADD COLUMN IF NOT EXISTS attachment_url text,
  ADD COLUMN IF NOT EXISTS attachment_type text,
  ADD COLUMN IF NOT EXISTS is_flagged boolean NOT NULL DEFAULT false,
  ADD COLUMN IF NOT EXISTS flag_reason text,
  ADD COLUMN IF NOT EXISTS flag_severity text,
  ADD COLUMN IF NOT EXISTS deleted_at timestamptz,
  ADD COLUMN IF NOT EXISTS edited_at timestamptz;

CREATE INDEX IF NOT EXISTS idx_messages_conv_created ON public.messages(conversation_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_messages_search ON public.messages USING gin (to_tsvector('portuguese', coalesce(content,'')));

ALTER TABLE public.conversations
  ADD COLUMN IF NOT EXISTS pinned_by_a boolean NOT NULL DEFAULT false,
  ADD COLUMN IF NOT EXISTS pinned_by_b boolean NOT NULL DEFAULT false,
  ADD COLUMN IF NOT EXISTS last_message_preview text,
  ADD COLUMN IF NOT EXISTS last_message_sender uuid,
  ADD COLUMN IF NOT EXISTS unread_a integer NOT NULL DEFAULT 0,
  ADD COLUMN IF NOT EXISTS unread_b integer NOT NULL DEFAULT 0;

ALTER TABLE public.profiles
  ADD COLUMN IF NOT EXISTS last_seen_at timestamptz,
  ADD COLUMN IF NOT EXISTS bio text;

-- 2) Bloqueios ---------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.blocked_users (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  blocker_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  blocked_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  created_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (blocker_id, blocked_id),
  CHECK (blocker_id <> blocked_id)
);
GRANT SELECT, INSERT, DELETE ON public.blocked_users TO authenticated;
GRANT ALL ON public.blocked_users TO service_role;
ALTER TABLE public.blocked_users ENABLE ROW LEVEL SECURITY;
CREATE POLICY "own blocks - select" ON public.blocked_users
  FOR SELECT TO authenticated USING (auth.uid() = blocker_id);
CREATE POLICY "own blocks - insert" ON public.blocked_users
  FOR INSERT TO authenticated WITH CHECK (auth.uid() = blocker_id);
CREATE POLICY "own blocks - delete" ON public.blocked_users
  FOR DELETE TO authenticated USING (auth.uid() = blocker_id);
CREATE POLICY "admins read all blocks" ON public.blocked_users
  FOR SELECT TO authenticated USING (public.has_role(auth.uid(),'admin'::app_role));
CREATE INDEX IF NOT EXISTS idx_blocked_blocker ON public.blocked_users(blocker_id);
CREATE INDEX IF NOT EXISTS idx_blocked_blocked ON public.blocked_users(blocked_id);

-- 3) Reações em mensagens ---------------------------------------------
CREATE TABLE IF NOT EXISTS public.message_reactions (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  message_id uuid NOT NULL REFERENCES public.messages(id) ON DELETE CASCADE,
  user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  emoji text NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (message_id, user_id, emoji)
);
GRANT SELECT, INSERT, DELETE ON public.message_reactions TO authenticated;
GRANT ALL ON public.message_reactions TO service_role;
ALTER TABLE public.message_reactions ENABLE ROW LEVEL SECURITY;
CREATE POLICY "reactions visible to conv members" ON public.message_reactions
  FOR SELECT TO authenticated USING (
    EXISTS (
      SELECT 1 FROM public.messages m
      JOIN public.conversations c ON c.id = m.conversation_id
      WHERE m.id = message_reactions.message_id
        AND (c.user_a = auth.uid() OR c.user_b = auth.uid())
    )
  );
CREATE POLICY "react own" ON public.message_reactions
  FOR INSERT TO authenticated WITH CHECK (
    user_id = auth.uid() AND EXISTS (
      SELECT 1 FROM public.messages m
      JOIN public.conversations c ON c.id = m.conversation_id
      WHERE m.id = message_reactions.message_id
        AND (c.user_a = auth.uid() OR c.user_b = auth.uid())
        AND c.status = 'accepted'
    )
  );
CREATE POLICY "remove own reaction" ON public.message_reactions
  FOR DELETE TO authenticated USING (user_id = auth.uid());
CREATE INDEX IF NOT EXISTS idx_reactions_message ON public.message_reactions(message_id);

-- 4) Denúncia de usuários (separado de conversa) ----------------------
CREATE TABLE IF NOT EXISTS public.user_reports (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  reporter_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  reported_user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  conversation_id uuid REFERENCES public.conversations(id) ON DELETE SET NULL,
  reason text NOT NULL,
  status text NOT NULL DEFAULT 'pending',
  created_at timestamptz NOT NULL DEFAULT now(),
  CHECK (reporter_id <> reported_user_id)
);
GRANT SELECT, INSERT ON public.user_reports TO authenticated;
GRANT ALL ON public.user_reports TO service_role;
ALTER TABLE public.user_reports ENABLE ROW LEVEL SECURITY;
CREATE POLICY "report own" ON public.user_reports
  FOR INSERT TO authenticated WITH CHECK (auth.uid() = reporter_id);
CREATE POLICY "see own reports" ON public.user_reports
  FOR SELECT TO authenticated USING (auth.uid() = reporter_id OR public.has_role(auth.uid(),'admin'::app_role));

-- 5) Flags de moderação IA (alertas para admin) -----------------------
CREATE TABLE IF NOT EXISTS public.message_flags (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  message_id uuid NOT NULL REFERENCES public.messages(id) ON DELETE CASCADE,
  conversation_id uuid NOT NULL REFERENCES public.conversations(id) ON DELETE CASCADE,
  sender_id uuid NOT NULL,
  category text NOT NULL,
  severity text NOT NULL,
  reason text,
  reviewed boolean NOT NULL DEFAULT false,
  created_at timestamptz NOT NULL DEFAULT now()
);
GRANT SELECT, INSERT, UPDATE ON public.message_flags TO authenticated;
GRANT ALL ON public.message_flags TO service_role;
ALTER TABLE public.message_flags ENABLE ROW LEVEL SECURITY;
CREATE POLICY "admins only flags" ON public.message_flags
  FOR ALL TO authenticated USING (public.has_role(auth.uid(),'admin'::app_role))
  WITH CHECK (public.has_role(auth.uid(),'admin'::app_role));
CREATE INDEX IF NOT EXISTS idx_flags_created ON public.message_flags(created_at DESC);
CREATE INDEX IF NOT EXISTS idx_flags_severity ON public.message_flags(severity, reviewed);

-- 6) Helpers e RPCs ---------------------------------------------------

-- Verifica bloqueio em qualquer direção
CREATE OR REPLACE FUNCTION public.is_blocked_between(_a uuid, _b uuid)
RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT EXISTS (
    SELECT 1 FROM public.blocked_users
    WHERE (blocker_id = _a AND blocked_id = _b)
       OR (blocker_id = _b AND blocked_id = _a)
  );
$$;

-- Bloquear usuário (apaga conversa? não — só impede novas mensagens)
CREATE OR REPLACE FUNCTION public.block_user(target_user_id uuid)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me uuid := auth.uid();
BEGIN
  IF me IS NULL THEN RAISE EXCEPTION 'Not authenticated'; END IF;
  IF me = target_user_id THEN RAISE EXCEPTION 'Cannot block yourself'; END IF;
  INSERT INTO public.blocked_users (blocker_id, blocked_id)
    VALUES (me, target_user_id) ON CONFLICT DO NOTHING;
END $$;

CREATE OR REPLACE FUNCTION public.unblock_user(target_user_id uuid)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  IF auth.uid() IS NULL THEN RAISE EXCEPTION 'Not authenticated'; END IF;
  DELETE FROM public.blocked_users
    WHERE blocker_id = auth.uid() AND blocked_id = target_user_id;
END $$;

-- Atualiza start_conversation para respeitar bloqueio
CREATE OR REPLACE FUNCTION public.start_conversation(target_user_id uuid)
RETURNS uuid LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me uuid := auth.uid(); a uuid; b uuid; conv_id uuid; mutual boolean;
BEGIN
  IF me IS NULL THEN RAISE EXCEPTION 'Not authenticated'; END IF;
  IF target_user_id = me THEN RAISE EXCEPTION 'Cannot message yourself'; END IF;
  IF public.is_blocked_between(me, target_user_id) THEN
    RAISE EXCEPTION 'Conversa indisponível';
  END IF;
  IF me < target_user_id THEN a := me; b := target_user_id;
  ELSE a := target_user_id; b := me; END IF;
  SELECT id INTO conv_id FROM public.conversations WHERE user_a = a AND user_b = b;
  IF conv_id IS NOT NULL THEN RETURN conv_id; END IF;
  mutual := EXISTS (SELECT 1 FROM public.user_follows WHERE follower_id = me AND following_id = target_user_id)
        AND EXISTS (SELECT 1 FROM public.user_follows WHERE follower_id = target_user_id AND following_id = me);
  INSERT INTO public.conversations (user_a, user_b, status, requested_by)
    VALUES (a, b, CASE WHEN mutual THEN 'accepted' ELSE 'pending' END, me)
    RETURNING id INTO conv_id;
  RETURN conv_id;
END $$;

-- Trigger: bloquear inserção se bloqueado + atualizar preview/unread
CREATE OR REPLACE FUNCTION public.before_message_insert()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE c public.conversations;
BEGIN
  SELECT * INTO c FROM public.conversations WHERE id = NEW.conversation_id;
  IF c.id IS NULL THEN RAISE EXCEPTION 'Conversa inexistente'; END IF;
  IF public.is_blocked_between(c.user_a, c.user_b) THEN
    RAISE EXCEPTION 'Usuário bloqueado';
  END IF;
  RETURN NEW;
END $$;
DROP TRIGGER IF EXISTS trg_before_message_insert ON public.messages;
CREATE TRIGGER trg_before_message_insert
  BEFORE INSERT ON public.messages
  FOR EACH ROW EXECUTE FUNCTION public.before_message_insert();

CREATE OR REPLACE FUNCTION public.after_message_insert()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE c public.conversations; preview text;
BEGIN
  SELECT * INTO c FROM public.conversations WHERE id = NEW.conversation_id;
  preview := CASE
    WHEN NEW.attachment_url IS NOT NULL AND NEW.attachment_type = 'image' THEN '📷 Imagem'
    WHEN NEW.attachment_url IS NOT NULL AND NEW.attachment_type = 'audio' THEN '🎤 Áudio'
    WHEN NEW.attachment_url IS NOT NULL THEN '📎 Anexo'
    ELSE left(coalesce(NEW.content,''), 120)
  END;
  UPDATE public.conversations
  SET last_message_at = NEW.created_at,
      last_message_preview = preview,
      last_message_sender = NEW.sender_id,
      unread_a = CASE WHEN NEW.sender_id = c.user_a THEN unread_a ELSE unread_a + 1 END,
      unread_b = CASE WHEN NEW.sender_id = c.user_b THEN unread_b ELSE unread_b + 1 END
  WHERE id = NEW.conversation_id;
  RETURN NEW;
END $$;
DROP TRIGGER IF EXISTS trg_after_message_insert ON public.messages;
CREATE TRIGGER trg_after_message_insert
  AFTER INSERT ON public.messages
  FOR EACH ROW EXECUTE FUNCTION public.after_message_insert();

-- Marcar conversa como lida
CREATE OR REPLACE FUNCTION public.mark_conversation_read(conv_id uuid)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me uuid := auth.uid(); c public.conversations;
BEGIN
  IF me IS NULL THEN RAISE EXCEPTION 'Not authenticated'; END IF;
  SELECT * INTO c FROM public.conversations WHERE id = conv_id;
  IF c.id IS NULL THEN RETURN; END IF;
  IF c.user_a <> me AND c.user_b <> me THEN RETURN; END IF;
  UPDATE public.messages SET read_at = now()
    WHERE conversation_id = conv_id AND sender_id <> me AND read_at IS NULL;
  UPDATE public.conversations SET
    unread_a = CASE WHEN c.user_a = me THEN 0 ELSE unread_a END,
    unread_b = CASE WHEN c.user_b = me THEN 0 ELSE unread_b END
  WHERE id = conv_id;
END $$;

-- Fixar/desafixar conversa
CREATE OR REPLACE FUNCTION public.toggle_pin_conversation(conv_id uuid, pin boolean)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me uuid := auth.uid(); c public.conversations;
BEGIN
  IF me IS NULL THEN RAISE EXCEPTION 'Not authenticated'; END IF;
  SELECT * INTO c FROM public.conversations WHERE id = conv_id;
  IF c.user_a = me THEN
    UPDATE public.conversations SET pinned_by_a = pin WHERE id = conv_id;
  ELSIF c.user_b = me THEN
    UPDATE public.conversations SET pinned_by_b = pin WHERE id = conv_id;
  END IF;
END $$;

-- Atualiza last_seen
CREATE OR REPLACE FUNCTION public.touch_last_seen()
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  IF auth.uid() IS NULL THEN RETURN; END IF;
  UPDATE public.profiles SET last_seen_at = now() WHERE id = auth.uid();
END $$;

-- Realtime
ALTER PUBLICATION supabase_realtime ADD TABLE public.message_reactions;
ALTER PUBLICATION supabase_realtime ADD TABLE public.blocked_users;
