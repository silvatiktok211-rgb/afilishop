begin;

-- One device token must belong to the account currently authenticated on that
-- installation. A SECURITY DEFINER RPC performs the reassignment atomically,
-- which also repairs a token left behind by an offline logout/account switch.
create or replace function public.register_push_token(
  _token text,
  _platform text default 'android',
  _user_agent text default null
)
returns boolean
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  current_user_id uuid := auth.uid();
  clean_token text := btrim(coalesce(_token, ''));
  clean_platform text := lower(btrim(coalesce(_platform, 'android')));
begin
  if current_user_id is null then
    raise insufficient_privilege using message = 'Authentication required';
  end if;

  if length(clean_token) < 20 or length(clean_token) > 4096 then
    raise invalid_parameter_value using message = 'Invalid push token';
  end if;

  if clean_platform not in ('android', 'ios', 'web') then
    raise invalid_parameter_value using message = 'Invalid push platform';
  end if;

  perform pg_advisory_xact_lock(hashtext(clean_token));

  -- Prevent the legacy profile fallback from delivering to a previous account.
  update public.profiles
     set fcm_token = null
   where id <> current_user_id
     and fcm_token = clean_token;

  insert into public.user_push_tokens (
    user_id,
    token,
    platform,
    user_agent,
    created_at,
    updated_at
  ) values (
    current_user_id,
    clean_token,
    clean_platform,
    nullif(left(btrim(coalesce(_user_agent, '')), 500), ''),
    now(),
    now()
  )
  on conflict (token) do update
  set user_id = excluded.user_id,
      platform = excluded.platform,
      user_agent = excluded.user_agent,
      updated_at = now();

  return true;
end;
$$;

revoke all on function public.register_push_token(text, text, text) from public, anon;
grant execute on function public.register_push_token(text, text, text) to authenticated;

create index if not exists idx_user_push_tokens_updated_at
  on public.user_push_tokens(updated_at);

-- Reassert the four event sources after every older migration has run. Likes
-- remain grouped; comments, shares and private messages create rows immediately.
drop trigger if exists trg_notify_on_video_like on public.video_likes;
drop trigger if exists trg_queue_video_like_notification on public.video_likes;
create trigger trg_queue_video_like_notification
after insert on public.video_likes
for each row execute function public.queue_video_like_notification();

drop trigger if exists trg_dequeue_video_like_notification on public.video_likes;
create trigger trg_dequeue_video_like_notification
after delete on public.video_likes
for each row execute function public.dequeue_video_like_notification();

drop trigger if exists trg_notify_on_video_comment on public.video_comments;
create trigger trg_notify_on_video_comment
after insert on public.video_comments
for each row execute function public.notify_on_video_comment();

drop trigger if exists trg_notify_on_video_share on public.video_shares;
create trigger trg_notify_on_video_share
after insert on public.video_shares
for each row execute function public.notify_on_video_share();

drop trigger if exists trg_after_message_insert on public.messages;
create trigger trg_after_message_insert
after insert on public.messages
for each row execute function public.after_message_insert();

drop trigger if exists trg_dispatch_push_on_notification on public.notifications;
create trigger trg_dispatch_push_on_notification
after insert or update of count, title, body, link, created_at
on public.notifications
for each row execute function public.dispatch_push_on_notification();

commit;
