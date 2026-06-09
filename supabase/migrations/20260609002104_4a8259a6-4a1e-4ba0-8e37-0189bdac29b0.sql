
-- 1. Enum: novos tipos
ALTER TYPE public.notification_type ADD VALUE IF NOT EXISTS 'follow';
ALTER TYPE public.notification_type ADD VALUE IF NOT EXISTS 'video_like';
ALTER TYPE public.notification_type ADD VALUE IF NOT EXISTS 'video_comment';
ALTER TYPE public.notification_type ADD VALUE IF NOT EXISTS 'video_reply';
ALTER TYPE public.notification_type ADD VALUE IF NOT EXISTS 'live_started';
