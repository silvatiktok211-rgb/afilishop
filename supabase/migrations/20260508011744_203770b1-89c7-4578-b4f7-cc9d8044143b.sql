-- Update notifications type to include new types
-- First check if we need to update the enum if it exists
DO $$ 
BEGIN 
    IF EXISTS (SELECT 1 FROM pg_type WHERE typname = 'notification_type') THEN
        ALTER TYPE public.notification_type ADD VALUE IF NOT EXISTS 'price_reduction';
        ALTER TYPE public.notification_type ADD VALUE IF NOT EXISTS 'abandoned_cart';
        ALTER TYPE public.notification_type ADD VALUE IF NOT EXISTS 'favorite_discount';
    END IF;
END $$;

-- Add is_system_protected column to notifications
ALTER TABLE public.notifications 
ADD COLUMN IF NOT EXISTS is_system_protected BOOLEAN DEFAULT false;

-- Ensure read_at is indexed for cleanup performance
CREATE INDEX IF NOT EXISTS idx_notifications_read_at ON public.notifications(read_at);
CREATE INDEX IF NOT EXISTS idx_notifications_user_id ON public.notifications(user_id);

-- Policy for deletion (users can delete their own non-protected notifications)
CREATE POLICY "Users can delete their own non-protected notifications" 
ON public.notifications 
FOR DELETE 
USING (auth.uid() = user_id AND is_system_protected = false);
