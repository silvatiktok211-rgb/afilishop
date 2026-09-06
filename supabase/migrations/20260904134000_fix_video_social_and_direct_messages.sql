begin;

-- Public interaction rows are the source of truth for every client.
grant select on public.video_likes to anon, authenticated;
grant insert, delete on public.video_likes to authenticated;
grant select on public.video_comments to anon, authenticated;
grant insert, delete on public.video_comments to authenticated;

alter table public.video_likes enable row level security;
alter table public.video_comments enable row level security;

drop policy if exists "Likes public read" on public.video_likes;
create policy "Likes public read"
on public.video_likes for select to anon, authenticated
using (true);

drop policy if exists "Users like" on public.video_likes;
create policy "Users like"
on public.video_likes for insert to authenticated
with check (auth.uid() = user_id);

drop policy if exists "Users unlike" on public.video_likes;
create policy "Users unlike"
on public.video_likes for delete to authenticated
using (auth.uid() = user_id);

drop policy if exists "Comments public read" on public.video_comments;
create policy "Comments public read"
on public.video_comments for select to anon, authenticated
using (true);

drop policy if exists "Users create comments" on public.video_comments;
create policy "Users create comments"
on public.video_comments for insert to authenticated
with check (auth.uid() = user_id);

drop policy if exists "Users delete own comments" on public.video_comments;
create policy "Users delete own comments"
on public.video_comments for delete to authenticated
using (
  auth.uid() = user_id
  or public.has_role(auth.uid(), 'admin'::public.app_role)
);

-- Recalculate instead of incrementing so every device sees the same exact totals.
create or replace function public.sync_video_likes_count()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare target_video uuid;
begin
  target_video := case when tg_op = 'DELETE' then old.video_id else new.video_id end;
  update public.social_videos
     set likes_count = (
       select count(*)::integer
       from public.video_likes
       where video_id = target_video
     ),
     updated_at = now()
   where id = target_video;
  if tg_op = 'DELETE' then return old; end if;
  return new;
end;
$$;

create or replace function public.sync_video_comments_count()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare target_video uuid;
begin
  target_video := case when tg_op = 'DELETE' then old.video_id else new.video_id end;
  update public.social_videos
     set comments_count = (
       select count(*)::integer
       from public.video_comments
       where video_id = target_video
     ),
     updated_at = now()
   where id = target_video;
  if tg_op = 'DELETE' then return old; end if;
  return new;
end;
$$;

drop trigger if exists trg_video_likes_count on public.video_likes;
drop trigger if exists trg_sync_video_likes_count on public.video_likes;
create trigger trg_sync_video_likes_count
after insert or delete on public.video_likes
for each row execute function public.sync_video_likes_count();

drop trigger if exists trg_video_comments_count on public.video_comments;
drop trigger if exists trg_sync_video_comments_count on public.video_comments;
create trigger trg_sync_video_comments_count
after insert or delete on public.video_comments
for each row execute function public.sync_video_comments_count();

-- Reinstall owner/reply notifications in case an older deployment lost a trigger.
drop trigger if exists trg_notify_on_video_like on public.video_likes;
create trigger trg_notify_on_video_like
after insert on public.video_likes
for each row execute function public.notify_on_video_like();

drop trigger if exists trg_notify_on_video_comment on public.video_comments;
create trigger trg_notify_on_video_comment
after insert on public.video_comments
for each row execute function public.notify_on_video_comment();

-- Rebuild legacy totals from the public rows.
update public.social_videos video
set likes_count = (
      select count(*)::integer from public.video_likes where video_id = video.id
    ),
    comments_count = (
      select count(*)::integer from public.video_comments where video_id = video.id
    ),
    updated_at = now();

-- TikTok-style message request: the requester may send one opening message.
create or replace function public.can_send_conversation_message(_conversation_id uuid)
returns boolean
language sql
stable
security definer
set search_path = public
as $$
  select exists (
    select 1
    from public.conversations c
    where c.id = _conversation_id
      and (c.user_a = auth.uid() or c.user_b = auth.uid())
      and (
        c.status = 'accepted'
        or (
          c.status = 'pending'
          and c.requested_by = auth.uid()
          and not exists (
            select 1 from public.messages m
            where m.conversation_id = c.id
          )
        )
      )
  );
$$;

revoke all on function public.can_send_conversation_message(uuid) from public;
grant execute on function public.can_send_conversation_message(uuid) to authenticated;
grant execute on function public.start_conversation(uuid) to authenticated;
grant execute on function public.accept_conversation(uuid) to authenticated;

drop policy if exists "Participants send messages on accepted convs" on public.messages;
drop policy if exists "Participants send accepted or opening request message" on public.messages;
create policy "Participants send accepted or opening request message"
on public.messages
for insert to authenticated
with check (
  sender_id = auth.uid()
  and public.can_send_conversation_message(conversation_id)
);

-- The message trigger updates the inbox and inserts the recipient notification.
drop trigger if exists trg_after_message_insert on public.messages;
create trigger trg_after_message_insert
after insert on public.messages
for each row execute function public.after_message_insert();

notify pgrst, 'reload schema';

commit;
