
-- Total likes on lives
ALTER TABLE public.lives ADD COLUMN IF NOT EXISTS total_likes bigint NOT NULL DEFAULT 0;

CREATE OR REPLACE FUNCTION public.increment_live_likes(_live_id uuid, _delta int)
RETURNS bigint
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE new_total bigint;
BEGIN
  IF _delta IS NULL OR _delta <= 0 OR _delta > 200 THEN
    RETURN (SELECT total_likes FROM public.lives WHERE id = _live_id);
  END IF;
  UPDATE public.lives
    SET total_likes = COALESCE(total_likes, 0) + _delta
    WHERE id = _live_id AND is_live = true
    RETURNING total_likes INTO new_total;
  RETURN COALESCE(new_total, 0);
END;
$$;

GRANT EXECUTE ON FUNCTION public.increment_live_likes(uuid, int) TO authenticated, anon;

-- Welcome customization on profiles
ALTER TABLE public.profiles ADD COLUMN IF NOT EXISTS welcome_type text NOT NULL DEFAULT 'animation';
ALTER TABLE public.profiles ADD COLUMN IF NOT EXISTS welcome_video_url text;

DO $$ BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM pg_constraint WHERE conname = 'profiles_welcome_type_check'
  ) THEN
    ALTER TABLE public.profiles ADD CONSTRAINT profiles_welcome_type_check
      CHECK (welcome_type IN ('off','animation','video'));
  END IF;
END $$;
