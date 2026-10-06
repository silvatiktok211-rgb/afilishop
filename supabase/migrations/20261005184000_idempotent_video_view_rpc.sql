begin;

-- Public views are counted when real playback starts. The impression UUID is the
-- idempotency key, so retries/recomposition cannot inflate the public counter.
-- This RPC intentionally does not require 18+ verification: public playback is
-- available in read-only mode while social actions remain gated.
create or replace function public.record_video_view(
  _video_id uuid,
  _impression_id uuid,
  _source text default 'feed'
)
returns boolean
language plpgsql
security invoker
set search_path = public
as $$
declare
  me uuid := auth.uid();
  inserted_count integer := 0;
begin
  if _video_id is null or _impression_id is null then
    return false;
  end if;

  if not exists (
    select 1
      from public.social_videos
     where id = _video_id
       and is_active = true
  ) then
    return false;
  end if;

  insert into public.video_view_events(
    video_id,
    user_id,
    impression_id,
    source,
    progress_pct,
    completed
  )
  values(
    _video_id,
    me,
    _impression_id,
    left(coalesce(nullif(btrim(_source),''),'feed'),32),
    0,
    false
  )
  on conflict (video_id, impression_id)
    where impression_id is not null
  do nothing;

  get diagnostics inserted_count = row_count;

  -- A repeated delivery of the same impression is a successful no-op. Returning
  -- true lets clients stop retrying without creating a second public view.
  return inserted_count in (0,1);
end;
$$;

revoke all on function public.record_video_view(uuid,uuid,text) from public;
grant execute on function public.record_video_view(uuid,uuid,text)
  to anon, authenticated, service_role;

notify pgrst,'reload schema';
commit;
