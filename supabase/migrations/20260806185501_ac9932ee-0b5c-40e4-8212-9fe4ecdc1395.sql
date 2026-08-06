-- 1) profiles: column-level security (hide phone, cep, fcm_token)
REVOKE SELECT ON public.profiles FROM authenticated;
REVOKE SELECT ON public.profiles FROM anon;

GRANT SELECT (
  id, display_name, avatar_url, created_at, updated_at, locale, status,
  verification_type, is_admin, is_banned, role, ultimo_acesso, streak_atual,
  streak_maximo, beneficio_streak, live_permission, last_seen_at, bio,
  premium_tutorial_done, hide_last_seen, welcome_type, welcome_video_url,
  city, state, social_links, is_seller
) ON public.profiles TO authenticated;

GRANT SELECT (
  id, display_name, avatar_url, created_at, locale, status,
  verification_type, is_banned, live_permission, last_seen_at, bio,
  hide_last_seen, welcome_type, welcome_video_url, city, state,
  social_links, is_seller
) ON public.profiles TO anon;

GRANT ALL ON public.profiles TO service_role;

-- 2) messages: recipients may only update receipt fields
CREATE OR REPLACE FUNCTION public.enforce_message_receipt_only_updates()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path TO 'public'
AS $$
BEGIN
  IF auth.uid() IS NOT NULL AND auth.uid() <> OLD.sender_id THEN
    IF NEW.content IS DISTINCT FROM OLD.content
       OR NEW.sender_id IS DISTINCT FROM OLD.sender_id
       OR NEW.conversation_id IS DISTINCT FROM OLD.conversation_id
       OR NEW.attachment_url IS DISTINCT FROM OLD.attachment_url
       OR NEW.attachment_type IS DISTINCT FROM OLD.attachment_type
       OR NEW.reply_to_id IS DISTINCT FROM OLD.reply_to_id
       OR NEW.created_at IS DISTINCT FROM OLD.created_at
       OR NEW.edited_at IS DISTINCT FROM OLD.edited_at
       OR NEW.deleted_at IS DISTINCT FROM OLD.deleted_at
    THEN
      RAISE EXCEPTION 'Only read/delivery receipts can be updated on received messages';
    END IF;
  END IF;
  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_enforce_message_receipt_only_updates ON public.messages;
CREATE TRIGGER trg_enforce_message_receipt_only_updates
BEFORE UPDATE ON public.messages
FOR EACH ROW EXECUTE FUNCTION public.enforce_message_receipt_only_updates();

-- 3) video_shares: restrict SELECT
DROP POLICY IF EXISTS "Authenticated can read shares" ON public.video_shares;
CREATE POLICY "Users read own or owned video shares"
ON public.video_shares
FOR SELECT
TO authenticated
USING (
  auth.uid() = user_id
  OR public.has_role(auth.uid(), 'admin'::public.app_role)
  OR EXISTS (
    SELECT 1 FROM public.social_videos v
    WHERE v.id = video_shares.video_id AND v.user_id = auth.uid()
  )
);