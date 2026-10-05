-- Adds an optional creator-selected category for recommendation signals.
-- Nullable keeps every existing publication valid and allows a safe staged rollout.

alter table if exists public.social_videos
    add column if not exists category_id uuid;

create index if not exists idx_social_videos_category_created_at
    on public.social_videos (category_id, created_at desc)
    where category_id is not null and is_active = true;
