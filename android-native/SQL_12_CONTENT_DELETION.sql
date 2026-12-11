-- Manual installation after staging review. No existing content is deleted by installation.
BEGIN;

CREATE TABLE IF NOT EXISTS private.af_deleted_message_evidence (
    message_id uuid PRIMARY KEY,
    conversation_id uuid NOT NULL,
    sender_id uuid NOT NULL,
    content text,
    attachment_url text,
    flags jsonb NOT NULL DEFAULT '[]',
    captured_at timestamptz NOT NULL DEFAULT now(),
    review_after timestamptz NOT NULL DEFAULT (now() + interval '90 days')
);
ALTER TABLE private.af_deleted_message_evidence ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON private.af_deleted_message_evidence FROM PUBLIC, anon, authenticated;

-- Durable inventory of assets removed from publication/chat rows. A trusted
-- storage worker must validate ownership, check all remaining references and
-- any evidence hold, then delete via the Storage/R2 API, never storage.objects.
CREATE TABLE IF NOT EXISTS private.af_deleted_media_cleanup (
    kind text NOT NULL CHECK (kind IN ('message','video')),
    content_id uuid NOT NULL,
    owner_id uuid NOT NULL,
    assets jsonb NOT NULL,
    preserve_evidence boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT now(),
    completed_at timestamptz,
    PRIMARY KEY (kind,content_id)
);
ALTER TABLE private.af_deleted_media_cleanup ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON private.af_deleted_media_cleanup FROM PUBLIC, anon, authenticated;

CREATE OR REPLACE FUNCTION private.af_before_delete_message()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog AS $$
DECLARE
    keep_evidence boolean;
    flags jsonb;
BEGIN
    -- Capture actual flagged messages and specific high-risk findings.
    -- A report on a conversation is not a license to retain all of a user's chats.
    SELECT coalesce(jsonb_agg(to_jsonb(f)), '[]'::jsonb) INTO flags
      FROM public.message_flags f WHERE f.message_id=OLD.id;
    keep_evidence := coalesce(OLD.is_flagged IS TRUE AND OLD.flag_severity IN ('high','critical'),false)
      OR EXISTS (SELECT 1 FROM public.message_flags f WHERE f.message_id=OLD.id AND f.severity IN ('high','critical'))
      OR EXISTS (SELECT 1 FROM public.ai_moderation_events e WHERE e.content_type='message'
                 AND e.content_id=OLD.id AND e.action NOT IN ('approved','released')
                 AND e.risk_level IN ('high','critical'))
      OR EXISTS (SELECT 1 FROM public.conversation_reports r
                 WHERE r.conversation_id=OLD.conversation_id AND r.reporter_id<>OLD.sender_id
                   AND r.created_at>=OLD.created_at AND r.created_at<OLD.created_at+interval '24 hours'
                   AND r.created_at>now()-interval '90 days');
    IF keep_evidence THEN
      INSERT INTO private.af_deleted_message_evidence(message_id,conversation_id,sender_id,content,attachment_url,flags)
      VALUES(OLD.id,OLD.conversation_id,OLD.sender_id,OLD.content,OLD.attachment_url,flags)
      ON CONFLICT(message_id) DO NOTHING;
    ELSE
      -- No retained excerpts or per-message AI copies for ordinary deleted messages.
      DELETE FROM public.ai_moderation_events WHERE content_type='message' AND content_id=OLD.id;
    END IF;
    IF nullif(btrim(OLD.attachment_url),'') IS NOT NULL THEN
      INSERT INTO private.af_deleted_media_cleanup(kind,content_id,owner_id,assets,preserve_evidence)
      VALUES('message',OLD.id,OLD.sender_id,jsonb_build_array(OLD.attachment_url),keep_evidence)
      ON CONFLICT(kind,content_id) DO NOTHING;
    END IF;
    RETURN OLD;
END $$;
REVOKE ALL ON FUNCTION private.af_before_delete_message() FROM PUBLIC,anon,authenticated;
DROP TRIGGER IF EXISTS af_before_delete_message ON public.messages;
CREATE TRIGGER af_before_delete_message BEFORE DELETE ON public.messages
FOR EACH ROW EXECUTE FUNCTION private.af_before_delete_message();

CREATE OR REPLACE FUNCTION private.af_after_delete_message()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path=pg_catalog AS $$
BEGIN
    -- Recompute the last-message preview from surviving messages, not deleted text.
    UPDATE public.conversations c
      SET last_message_preview=coalesce((SELECT left(m.content,140) FROM public.messages m
                  WHERE m.conversation_id=OLD.conversation_id AND m.deleted_at IS NULL
                  ORDER BY m.created_at DESC,m.id DESC LIMIT 1),''),
          last_message_at=coalesce((SELECT m.created_at FROM public.messages m
                  WHERE m.conversation_id=OLD.conversation_id AND m.deleted_at IS NULL
                  ORDER BY m.created_at DESC,m.id DESC LIMIT 1),c.created_at)
      WHERE c.id=OLD.conversation_id;
    RETURN OLD;
END $$;
REVOKE ALL ON FUNCTION private.af_after_delete_message() FROM PUBLIC,anon,authenticated;
DROP TRIGGER IF EXISTS af_after_delete_message ON public.messages;
CREATE TRIGGER af_after_delete_message AFTER DELETE ON public.messages
FOR EACH ROW EXECUTE FUNCTION private.af_after_delete_message();

-- Existing restrictive age/account policies remain in force.
DROP POLICY IF EXISTS af_delete_own_message ON public.messages;
CREATE POLICY af_delete_own_message ON public.messages FOR DELETE TO authenticated
USING (sender_id=(SELECT auth.uid()) AND EXISTS(
    SELECT 1 FROM public.conversations c WHERE c.id=conversation_id
      AND (c.user_a=(SELECT auth.uid()) OR c.user_b=(SELECT auth.uid()))
));
CREATE OR REPLACE FUNCTION public.delete_own_message(_message_id uuid)
RETURNS boolean LANGUAGE plpgsql SECURITY INVOKER SET search_path=pg_catalog AS $$
DECLARE removed uuid;
BEGIN
    IF auth.uid() IS NULL OR _message_id IS NULL THEN RETURN false; END IF;
    DELETE FROM public.messages WHERE id=_message_id AND sender_id=auth.uid()
      RETURNING id INTO removed;
    RETURN removed IS NOT NULL;
END $$;
REVOKE ALL ON FUNCTION public.delete_own_message(uuid) FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.delete_own_message(uuid) TO authenticated;

CREATE OR REPLACE FUNCTION private.af_before_delete_video()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path=pg_catalog AS $$
BEGIN
    -- Capture authoritative URLs before cascading the publication's children.
    INSERT INTO private.af_deleted_media_cleanup(kind,content_id,owner_id,assets,preserve_evidence)
    VALUES('video',OLD.id,OLD.user_id,jsonb_build_array(OLD.video_url,OLD.thumbnail_url),
      OLD.moderation_disabled IS TRUE OR EXISTS (
        SELECT 1 FROM public.video_safety_labels l WHERE l.video_id=OLD.id
      ) OR EXISTS (SELECT 1 FROM public.secondary_ai_candidates s WHERE s.video_id=OLD.id))
    ON CONFLICT(kind,content_id) DO NOTHING;
    RETURN OLD;
END $$;
REVOKE ALL ON FUNCTION private.af_before_delete_video() FROM PUBLIC,anon,authenticated;
DROP TRIGGER IF EXISTS af_before_delete_video ON public.social_videos;
CREATE TRIGGER af_before_delete_video BEFORE DELETE ON public.social_videos
FOR EACH ROW EXECUTE FUNCTION private.af_before_delete_video();

COMMIT;
-- Staging checklist: own vs other user's message, age/account gates, reported
-- evidence after flags cascade, normal excerpt removal, last preview including
-- empty conversations, DELETE realtime, video cascade, shared-asset hold.
-- Pending: storage cleanup worker, retention scheduler/review, restricted-video
-- asset inventory, web integration and runtime tests. No worker is installed here.
