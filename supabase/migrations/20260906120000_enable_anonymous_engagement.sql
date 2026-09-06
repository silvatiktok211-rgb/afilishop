-- Permitir usuários anônimos (sem login) curtir, comentar, salvar e compartilhar vídeos.
-- Seguir, enviar mensagens e publicar vídeos continuam exigindo conta normal.

begin;

-- Likes: anônimos podem ler, apenas autenticados podem escrever suas próprias curtidas
grant select on public.video_likes to anon;
drop policy if exists "Likes public read" on public.video_likes;
create policy "Likes public read"
on public.video_likes for select to anon, authenticated
using (true);

-- Comments: anônimos podem ler, apenas autenticados podem escrever comentários
grant select on public.video_comments to anon;
drop policy if exists "Comments public read" on public.video_comments;
create policy "Comments public read"
on public.video_comments for select to anon, authenticated
using (true);

-- Saves: anônimos podem ler, apenas autenticados podem salvar vídeos
grant select on public.video_saves to anon;
drop policy if exists "Video saves public read" on public.video_saves;
create policy "Video saves public read"
on public.video_saves for select to anon, authenticated
using (true);

-- Shares: anônimos podem compartilhar (anonymous user_id is null)
grant insert on public.video_shares to anon;
drop policy if exists "Anonymous can insert shares" on public.video_shares;
create policy "Anonymous can insert shares"
on public.video_shares for insert to anon
with check (user_id is null);

-- Views: anônimos podem registrar visualizações (anonymous user_id is null)
grant insert on public.video_view_events to anon;
drop policy if exists "Anonymous can insert view events" on public.video_view_events;
create policy "Anonymous can insert view events"
on public.video_view_events for insert to anon
with check (user_id is null);

-- Notificações: apenas o serviço pode inserir, usuários podem ler as suas
grant select on public.notifications to anon, authenticated;

-- Segue a restrição: apenas autenticados não-anônimos podem seguir
drop policy if exists "Permanent accounts create follows" on public.user_follows;
create policy "Permanent accounts create follows"
on public.user_follows
as restrictive
for insert
to authenticated
with check (
  coalesce((auth.jwt() ->> 'is_anonymous')::boolean, false) = false
);

-- Mensagens: apenas autenticados podem enviar
drop policy if exists "Authenticated can send messages" on public.messages;
create policy "Authenticated can send messages"
on public.messages for insert to authenticated
with check (auth.uid() = sender_id);

commit;
