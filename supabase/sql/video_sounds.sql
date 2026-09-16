-- AfiliShop - sons reutilizáveis dos vídeos
-- Script de implantação preparado para o Supabase ativo.
-- Não foi executado automaticamente porque o projeto Supabase conectado ao ChatGPT está inativo.

begin;

create table if not exists public.video_sounds (
  id uuid primary key default gen_random_uuid(),
  owner_user_id uuid references public.profiles(id) on delete set null,
  owner_name_snapshot text not null default 'Criador AfiliShop',
  owner_avatar_snapshot text,
  source_video_id uuid unique references public.social_videos(id) on delete set null,
  source_video_url text not null,
  title text not null,
  uses_count integer not null default 1 check (uses_count >= 0),
  is_active boolean not null default true,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

alter table public.social_videos
  add column if not exists sound_id uuid references public.video_sounds(id) on delete set null;

create index if not exists idx_social_videos_sound_id
  on public.social_videos(sound_id)
  where sound_id is not null;

create index if not exists idx_video_sounds_owner
  on public.video_sounds(owner_user_id, created_at desc);

alter table public.video_sounds enable row level security;
revoke all on public.video_sounds from public;
revoke insert, update, delete on public.video_sounds from anon, authenticated;
grant select on public.video_sounds to anon, authenticated;

-- Som é conteúdo público do feed, mas somente sons ativos ficam disponíveis.
drop policy if exists "Active video sounds are readable" on public.video_sounds;
create policy "Active video sounds are readable"
on public.video_sounds
for select
to anon, authenticated
using (is_active = true);

create schema if not exists private;
revoke all on schema private from public;
revoke all on schema private from anon, authenticated;

create or replace function private.sync_social_video_sound()
returns trigger
language plpgsql
security definer
set search_path = public, private, pg_temp
as $$
declare
  created_sound_id uuid;
  owner_name text;
  owner_avatar text;
begin
  if tg_op = 'INSERT' then
    if new.sound_id is null then
      select
        coalesce(nullif(p.display_name, ''), 'Criador AfiliShop'),
        p.avatar_url
      into owner_name, owner_avatar
      from public.profiles p
      where p.id = new.user_id;

      insert into public.video_sounds (
        owner_user_id,
        owner_name_snapshot,
        owner_avatar_snapshot,
        source_video_id,
        source_video_url,
        title,
        uses_count
      ) values (
        new.user_id,
        coalesce(owner_name, 'Criador AfiliShop'),
        owner_avatar,
        new.id,
        new.video_url,
        'Som original - ' || coalesce(owner_name, 'Criador AfiliShop'),
        1
      )
      returning id into created_sound_id;

      update public.social_videos
      set sound_id = created_sound_id
      where id = new.id;
    else
      if not exists (
        select 1 from public.video_sounds s
        where s.id = new.sound_id and s.is_active = true
      ) then
        raise exception 'Som indisponível';
      end if;

      update public.video_sounds
      set uses_count = uses_count + 1,
          updated_at = now()
      where id = new.sound_id;
    end if;
    return new;
  end if;

  if tg_op = 'UPDATE' and old.sound_id is distinct from new.sound_id then
    if old.sound_id is not null then
      update public.video_sounds
      set uses_count = greatest(uses_count - 1, 0),
          updated_at = now()
      where id = old.sound_id;
    end if;

    if new.sound_id is not null then
      -- A atualização feita pelo próprio trigger após criar o som original
      -- não pode contar o mesmo vídeo duas vezes.
      if not exists (
        select 1 from public.video_sounds s
        where s.id = new.sound_id and s.source_video_id = new.id
      ) then
        update public.video_sounds
        set uses_count = uses_count + 1,
            updated_at = now()
        where id = new.sound_id and is_active = true;
      end if;
    end if;
    return new;
  end if;

  if tg_op = 'DELETE' then
    if old.sound_id is not null then
      update public.video_sounds
      set uses_count = greatest(uses_count - 1, 0),
          updated_at = now()
      where id = old.sound_id;
    end if;
    return old;
  end if;

  return coalesce(new, old);
end;
$$;

revoke all on function private.sync_social_video_sound() from public;
revoke all on function private.sync_social_video_sound() from anon, authenticated;

drop trigger if exists trg_sync_social_video_sound on public.social_videos;
create trigger trg_sync_social_video_sound
after insert or update of sound_id or delete
on public.social_videos
for each row
execute function private.sync_social_video_sound();

-- Backfill: cada vídeo existente que ainda não tem som passa a ter seu
-- próprio Som original. Isto não tenta adivinhar reutilizações antigas.
insert into public.video_sounds (
  owner_user_id,
  owner_name_snapshot,
  owner_avatar_snapshot,
  source_video_id,
  source_video_url,
  title,
  uses_count
)
select
  v.user_id,
  coalesce(nullif(p.display_name, ''), 'Criador AfiliShop'),
  p.avatar_url,
  v.id,
  v.video_url,
  'Som original - ' || coalesce(nullif(p.display_name, ''), 'Criador AfiliShop'),
  1
from public.social_videos v
left join public.profiles p on p.id = v.user_id
where v.sound_id is null
on conflict (source_video_id) do nothing;

update public.social_videos v
set sound_id = s.id
from public.video_sounds s
where s.source_video_id = v.id
  and v.sound_id is null;

commit;
