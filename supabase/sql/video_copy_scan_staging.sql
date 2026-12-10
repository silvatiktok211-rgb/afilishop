-- Manual staging script. Do not apply to production until reviewed and tested.
-- No triggers, feed changes, external requests, or automatic penalties.
begin;

create table public.video_copy_scan_jobs (
  id uuid primary key default gen_random_uuid(),
  video_id uuid not null references public.social_videos(id) on delete cascade,
  object_key text not null check (length(object_key) between 1 and 1024),
  object_version text not null check (length(object_version) between 1 and 512),
  status text not null default 'pending'
    check (status in ('pending','processing','checked','failed')),
  attempts integer not null default 0 check (attempts between 0 and 3),
  next_attempt_at timestamptz not null default now(),
  lease_until timestamptz,
  sha256 text check (sha256 ~ '^[0-9a-f]{64}$'),
  byte_length bigint check (byte_length > 0),
  created_at timestamptz not null default now(),
  checked_at timestamptz,
  unique (video_id, object_key, object_version),
  check ((sha256 is null) = (byte_length is null)),
  check ((status = 'checked') = (sha256 is not null)),
  check ((status = 'checked') = (checked_at is not null)),
  check ((status = 'processing') = (lease_until is not null))
);

alter table public.video_copy_scan_jobs enable row level security;
revoke all on public.video_copy_scan_jobs from public, anon, authenticated;
grant select, insert, update, delete on public.video_copy_scan_jobs to service_role;

create index video_copy_scan_pending_idx
  on public.video_copy_scan_jobs (next_attempt_at, created_at, id)
  where status = 'pending';
create index video_copy_scan_lease_idx
  on public.video_copy_scan_jobs (lease_until)
  where status = 'processing';
create index video_copy_scan_hash_idx
  on public.video_copy_scan_jobs (sha256, byte_length)
  where status = 'checked';

-- Only a trusted backend may enqueue, resolve the immutable R2 object, or write hashes.
-- Do not trust client URLs, ETags as SHA-256, object keys or client-supplied digests.
-- A matching hash is evidence of identical bytes, not a copyright judgment.
-- This stage is for existing persisted video rows; a prepublication gate must be
-- integrated with a trusted pending-video workflow before any automatic blocking.
commit;
