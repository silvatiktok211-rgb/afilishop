
-- 1. Adicionar tipos de notificação de engajamento
ALTER TYPE public.notification_type ADD VALUE IF NOT EXISTS 'opportunity';
ALTER TYPE public.notification_type ADD VALUE IF NOT EXISTS 'streak';
ALTER TYPE public.notification_type ADD VALUE IF NOT EXISTS 'upgrade_suggestion';
ALTER TYPE public.notification_type ADD VALUE IF NOT EXISTS 'ranking';
