begin;

-- Additive indexes only: no data rewrite and no ranking behavior change.
-- They support the hot paths used by the Android feed/profile and the
-- personalized candidate query introduced in 1.4.24.

create index if not exists idx_social_videos_active_created
  on public.social_videos(created_at desc)
  where is_active = true;

create index if not exists idx_social_videos_creator_active_created
  on public.social_videos(user_id, created_at desc)
  where is_active = true and user_id is not null;

create index if not exists idx_user_video_feedback_negative
  on public.user_video_feedback(user_id, video_id)
  where not_interested = true;

create index if not exists idx_video_view_events_video_created
  on public.video_view_events(video_id, created_at desc);

create index if not exists idx_video_content_entities_video
  on public.video_content_entities(video_id, entity_type, entity_key);

create index if not exists idx_user_interest_affinity_lookup
  on public.user_interest_affinity(user_id, entity_type, entity_key, last_signal_at desc);

commit;
