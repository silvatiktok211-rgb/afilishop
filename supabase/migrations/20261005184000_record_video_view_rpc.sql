begin;

-- Idempotent public view recording. A view exists only after the Android player
-- has actually started playback and is keyed by the client-generated impression.
-- Public browsing may be anonymous/unverified, so this RPC intentionally does
-- not use the 18+ social write gate.
create or replace function public.record_video_view(
  _video_id uuid,
  _impression_id uuid,
  _source text default 'feed'
)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare
  actor uuid := auth.uid();
  inserted_count integer := 0;
  safe_source text := left(lower(btrim(coalesce(_source,'feed'))),32);
begin
  if _video_id is null or _impression_id is null then
    return false;
  end if;
  if safe_source = '' then safe_source := 'feed'; end if;

  if not exists (
    select 1
      from public.social_videos
     where id=_video_id and is_active=true
  ) then
    return false;
  end if;

  insert into public.video_view_events(
    video_id,user_id,impression_id,source,progress_pct,completed,created_at
  ) values(
    _video_id,actor,_impression_id,safe_source,0,false,now()
  )
  on conflict(video_id,impression_id) where impression_id is not null
  do nothing;

  get diagnostics inserted_count = row_count;
  return inserted_count > 0;
end;
$$;

revoke all on function public.record_video_view(uuid,uuid,text) from public;
grant execute on function public.record_video_view(uuid,uuid,text) to anon, authenticated, service_role;

comment on function public.record_video_view(uuid,uuid,text) is
  'Records one public view per real playback impression without accepting a spoofed user id.';

notify pgrst,'reload schema';
commit;
