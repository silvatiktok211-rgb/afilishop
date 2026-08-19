-- Consolida tokens push em public.user_push_tokens.
-- profiles.fcm_token continua existindo temporariamente apenas por compatibilidade,
-- mas o despachante novo deve preferir user_push_tokens como fonte oficial.

INSERT INTO public.user_push_tokens (
  user_id,
  token,
  platform,
  user_agent,
  created_at,
  updated_at
)
SELECT DISTINCT ON (p.fcm_token)
  p.id,
  p.fcm_token,
  'web',
  NULL,
  COALESCE(p.created_at, now()),
  COALESCE(p.updated_at, now())
FROM public.profiles p
WHERE p.fcm_token IS NOT NULL
  AND length(btrim(p.fcm_token)) > 10
ORDER BY p.fcm_token, p.updated_at DESC NULLS LAST
ON CONFLICT (token) DO UPDATE
SET
  user_id = EXCLUDED.user_id,
  updated_at = GREATEST(public.user_push_tokens.updated_at, EXCLUDED.updated_at);

-- Normaliza plataforma antiga/vazia.
UPDATE public.user_push_tokens
SET platform = 'web'
WHERE platform IS NULL OR btrim(platform) = '';

-- Restringe valores de plataforma conhecidos sem quebrar instalações antigas.
DO $$
BEGIN
  IF NOT EXISTS (
    SELECT 1
    FROM pg_constraint
    WHERE conname = 'user_push_tokens_platform_check'
      AND conrelid = 'public.user_push_tokens'::regclass
  ) THEN
    ALTER TABLE public.user_push_tokens
      ADD CONSTRAINT user_push_tokens_platform_check
      CHECK (platform IN ('web', 'android', 'ios')) NOT VALID;
  END IF;
END $$;

ALTER TABLE public.user_push_tokens
  VALIDATE CONSTRAINT user_push_tokens_platform_check;
