
-- 1. Add 'editor' to app_role enum
ALTER TYPE public.app_role ADD VALUE IF NOT EXISTS 'editor';
