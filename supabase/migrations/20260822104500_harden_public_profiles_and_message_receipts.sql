-- Keep social profiles visible without exposing private account data.
-- Restrict message recipients to delivery/read receipt updates only.

BEGIN;

DROP POLICY IF EXISTS "Authenticated can view basic profiles" ON public.profiles;

DROP VIEW IF EXISTS public.profiles_chat;
DROP VIEW IF EXISTS public.profiles_public;

CREATE VIEW public.profiles_public
WITH (security_invoker = false, security_barrier = true)
AS
SELECT
  p.id,
  p.display_name,
  p.avatar_url,
  p.bio,
  p.verification_type,
  p.is_admin,
  p.city,
  p.state,
  p.social_links,
  p.is_seller,
  (
    SELECT count(*)
    FROM public.user_follows f
    WHERE f.following_id = p.id
  ) AS followers_count,
  (
    SELECT count(*)
    FROM public.user_follows f
    WHERE f.follower_id = p.id
  ) AS following_count
FROM public.profiles p
WHERE coalesce(p.is_banned, false) = false
  AND p.status = 'active';

REVOKE ALL ON public.profiles_public FROM PUBLIC;
REVOKE ALL ON public.profiles_public FROM anon, authenticated;
GRANT SELECT ON public.profiles_public TO anon, authenticated;

COMMENT ON VIEW public.profiles_public IS
  'Public social profile fields only. Private account, moderation and push-token fields are excluded.';

CREATE VIEW public.profiles_chat
WITH (security_invoker = false, security_barrier = true)
AS
SELECT
  p.id,
  p.display_name,
  p.avatar_url,
  p.bio,
  p.verification_type,
  p.is_admin,
  p.hide_last_seen,
  CASE
    WHEN p.hide_last_seen THEN NULL
    ELSE p.last_seen_at
  END AS last_seen_at
FROM public.profiles p
WHERE coalesce(p.is_banned, false) = false
  AND p.status = 'active'
  AND (
    p.id = auth.uid()
    OR EXISTS (
      SELECT 1
      FROM public.conversations c
      WHERE c.status = 'accepted'
        AND (
          (c.user_a = auth.uid() AND c.user_b = p.id)
          OR
          (c.user_b = auth.uid() AND c.user_a = p.id)
        )
    )
  );

REVOKE ALL ON public.profiles_chat FROM PUBLIC;
REVOKE ALL ON public.profiles_chat FROM anon, authenticated;
GRANT SELECT ON public.profiles_chat TO authenticated;

COMMENT ON VIEW public.profiles_chat IS
  'Chat-safe profile fields for the signed-in user and accepted conversation participants.';

CREATE OR REPLACE FUNCTION public.enforce_message_receipt_only_updates()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
BEGIN
  IF auth.role() = 'service_role' OR auth.uid() IS NULL THEN
    RETURN NEW;
  END IF;

  IF auth.uid() <> OLD.sender_id THEN
    IF NEW.id IS DISTINCT FROM OLD.id
       OR NEW.conversation_id IS DISTINCT FROM OLD.conversation_id
       OR NEW.sender_id IS DISTINCT FROM OLD.sender_id
       OR NEW.content IS DISTINCT FROM OLD.content
       OR NEW.created_at IS DISTINCT FROM OLD.created_at
       OR NEW.reply_to_id IS DISTINCT FROM OLD.reply_to_id
       OR NEW.attachment_url IS DISTINCT FROM OLD.attachment_url
       OR NEW.attachment_type IS DISTINCT FROM OLD.attachment_type
       OR NEW.is_flagged IS DISTINCT FROM OLD.is_flagged
       OR NEW.flag_reason IS DISTINCT FROM OLD.flag_reason
       OR NEW.flag_severity IS DISTINCT FROM OLD.flag_severity
       OR NEW.deleted_at IS DISTINCT FROM OLD.deleted_at
       OR NEW.edited_at IS DISTINCT FROM OLD.edited_at
    THEN
      RAISE EXCEPTION 'Recipients may update only read_at and delivered_at'
        USING ERRCODE = '42501';
    END IF;
  END IF;

  RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION public.enforce_message_receipt_only_updates() FROM PUBLIC;

DROP TRIGGER IF EXISTS trg_enforce_message_receipt_only_updates ON public.messages;
CREATE TRIGGER trg_enforce_message_receipt_only_updates
BEFORE UPDATE ON public.messages
FOR EACH ROW
EXECUTE FUNCTION public.enforce_message_receipt_only_updates();

DROP POLICY IF EXISTS "Recipients mark as read" ON public.messages;
CREATE POLICY "Recipients mark as read"
ON public.messages
FOR UPDATE
TO authenticated
USING (
  sender_id <> auth.uid()
  AND EXISTS (
    SELECT 1
    FROM public.conversations c
    WHERE c.id = messages.conversation_id
      AND (c.user_a = auth.uid() OR c.user_b = auth.uid())
  )
)
WITH CHECK (
  sender_id <> auth.uid()
  AND EXISTS (
    SELECT 1
    FROM public.conversations c
    WHERE c.id = messages.conversation_id
      AND (c.user_a = auth.uid() OR c.user_b = auth.uid())
  )
);

REVOKE UPDATE ON public.messages FROM authenticated;
GRANT UPDATE (read_at, delivered_at) ON public.messages TO authenticated;

COMMIT;
