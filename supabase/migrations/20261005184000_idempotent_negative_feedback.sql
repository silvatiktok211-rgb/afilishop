begin;

-- Repeating/retrying the same "not interested" request must not multiply the
-- negative affinity signal. The preference state remains an idempotent upsert.
create or replace function public.set_video_not_interested(
  _video_id uuid,
  _value boolean default true
)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare
  me uuid := auth.uid();
  previous_value boolean := false;
  next_value boolean := coalesce(_value,true);
begin
  if me is null or _video_id is null then return false; end if;
  if not exists(select 1 from public.social_videos where id=_video_id) then return false; end if;

  select not_interested
    into previous_value
    from public.user_video_feedback
   where user_id=me and video_id=_video_id;

  previous_value := coalesce(previous_value,false);

  insert into public.user_video_feedback(user_id,video_id,not_interested,updated_at)
  values(me,_video_id,next_value,now())
  on conflict(user_id,video_id) do update
    set not_interested=excluded.not_interested,
        updated_at=case
          when public.user_video_feedback.not_interested is distinct from excluded.not_interested
            then now()
          else public.user_video_feedback.updated_at
        end;

  if next_value and not previous_value then
    perform public.apply_video_interest_signal(
      me,_video_id,public.recommendation_value('not_interested_signal',-1.0)
    );
  end if;

  return true;
end;
$$;

revoke all on function public.set_video_not_interested(uuid,boolean) from public, anon;
grant execute on function public.set_video_not_interested(uuid,boolean)
  to authenticated, service_role;

notify pgrst,'reload schema';
commit;
