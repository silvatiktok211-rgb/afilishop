-- Separate migration so PostgreSQL commits the enum value before it is used.
alter type public.notification_type
  add value if not exists 'video_share';
