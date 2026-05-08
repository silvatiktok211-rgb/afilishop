-- Add verification_type to profiles
ALTER TABLE public.profiles ADD COLUMN IF NOT EXISTS verification_type TEXT DEFAULT 'none';

-- Add check constraint for valid types
DO $$ 
BEGIN 
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'valid_verification_type'
    ) THEN
        ALTER TABLE public.profiles ADD CONSTRAINT valid_verification_type CHECK (verification_type IN ('none', 'verified', 'partner', 'vip'));
    END IF;
END $$;

-- Update RLS for profiles to ensure users cannot change their own verification_type
-- Note: The existing 'Users update own profile' policy might allow updating all columns.
-- We should refine it or use a trigger to prevent unauthorized changes to sensitive fields.

CREATE OR REPLACE FUNCTION public.check_profile_updates()
RETURNS TRIGGER AS $$
BEGIN
  -- If the user is an admin, they can change anything
  IF (SELECT EXISTS (
    SELECT 1 FROM public.user_roles 
    WHERE user_id = auth.uid() AND role = 'admin'
  )) THEN
    RETURN NEW;
  END IF;

  -- If the user is updating their own profile
  IF (auth.uid() = NEW.id) THEN
    -- Ensure they are not changing verification_type
    IF (OLD.verification_type IS DISTINCT FROM NEW.verification_type) THEN
      RAISE EXCEPTION 'Somente administradores podem alterar o tipo de verificação.';
    END IF;
    RETURN NEW;
  END IF;

  RETURN NEW;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

-- Check if trigger exists before creating
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_trigger WHERE tgname = 'before_profile_update') THEN
        CREATE TRIGGER before_profile_update
        BEFORE UPDATE ON public.profiles
        FOR EACH ROW
        EXECUTE FUNCTION public.check_profile_updates();
    END IF;
END $$;
