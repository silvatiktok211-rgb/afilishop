-- AfiliShop - controle do dono sobre reutilização de áudio original
-- Preparado para o Supabase ativo. Não executar sem antes implantar video_sounds.sql.
-- O projeto Supabase conectado estava INACTIVE em 2026-09-17, portanto este
-- script ainda não foi aplicado nem validado em produção.

begin;

alter table public.video_sounds
  add column if not exists allow_reuse boolean not null default true;

create or replace function private.assert_sound_reuse_allowed(
  requested_sound_id uuid,
  requesting_user_id uuid
)
returns void
language plpgsql
security definer
set search_path = public, private, pg_temp
as $$
declare
  sound_owner uuid;
  sound_active boolean;
  reuse_allowed boolean;
begin
  select owner_user_id, is_active, allow_reuse
  into sound_owner, sound_active, reuse_allowed
  from public.video_sounds
  where id = requested_sound_id;

  if not found or sound_active is distinct from true then
    raise exception 'Som indisponível';
  end if;

  if sound_owner is distinct from requesting_user_id and reuse_allowed is distinct from true then
    raise exception 'O criador não permite reutilizar este áudio';
  end if;
end;
$$;

revoke all on function private.assert_sound_reuse_allowed(uuid, uuid) from public;
revoke all on function private.assert_sound_reuse_allowed(uuid, uuid) from anon, authenticated;

create or replace function public.set_my_video_sound_reuse(
  target_sound_id uuid,
  allowed boolean
)
returns boolean
language plpgsql
security definer
set search_path = public, private, pg_temp
as $$
begin
  if auth.uid() is null then
    raise exception 'Autenticação necessária';
  end if;

  update public.video_sounds
  set allow_reuse = allowed,
      updated_at = now()
  where id = target_sound_id
    and owner_user_id = auth.uid();

  if not found then
    raise exception 'Som não encontrado ou sem permissão';
  end if;

  return true;
end;
$$;

revoke all on function public.set_my_video_sound_reuse(uuid, boolean) from public, anon;
grant execute on function public.set_my_video_sound_reuse(uuid, boolean) to authenticated;

-- Enforce também no banco: mesmo um cliente antigo não consegue reutilizar
-- um som bloqueado pelo dono. A criação do som original (sound_id nulo) passa.
create or replace function private.enforce_social_video_sound_reuse()
returns trigger
language plpgsql
security definer
set search_path = public, private, pg_temp
as $$
begin
  if new.sound_id is not null and (
    tg_op = 'INSERT' or old.sound_id is distinct from new.sound_id
  ) then
    perform private.assert_sound_reuse_allowed(new.sound_id, new.user_id);
  end if;
  return new;
end;
$$;

revoke all on function private.enforce_social_video_sound_reuse() from public;
revoke all on function private.enforce_social_video_sound_reuse() from anon, authenticated;

drop trigger if exists trg_enforce_social_video_sound_reuse on public.social_videos;
create trigger trg_enforce_social_video_sound_reuse
before insert or update of sound_id
on public.social_videos
for each row
execute function private.enforce_social_video_sound_reuse();

commit;
