-- Reposts reference original publications. No uploads or duplicate video rows.
begin;
create table if not exists public.video_reposts (
    video_id uuid not null references public.social_videos(id) on delete cascade,
    user_id uuid not null references auth.users(id) on delete cascade,
    created_at timestamptz not null default now(),
    primary key (video_id, user_id)
);
create index if not exists video_reposts_profile_idx on public.video_reposts(user_id, created_at desc, video_id);
alter table public.video_reposts enable row level security;
revoke all on public.video_reposts from public, anon, authenticated;
grant select, insert, delete on public.video_reposts to authenticated;
grant all on public.video_reposts to service_role;
drop policy if exists repost_read_visible on public.video_reposts;
create policy repost_read_visible on public.video_reposts for select to authenticated
using (user_id = (select auth.uid()) or (
    public.social_features_allowed((select auth.uid()))
    and exists (select 1 from public.social_videos v where v.id = video_id and v.is_active)
));
drop policy if exists repost_insert_own on public.video_reposts;
create policy repost_insert_own on public.video_reposts for insert to authenticated
with check (user_id = (select auth.uid())
    and public.social_features_allowed((select auth.uid()))
    and exists (select 1 from public.social_videos v where v.id = video_id and v.is_active and v.user_id <> (select auth.uid())));
drop policy if exists repost_delete_own on public.video_reposts;
create policy repost_delete_own on public.video_reposts for delete to authenticated
using (user_id = (select auth.uid()));
commit;
