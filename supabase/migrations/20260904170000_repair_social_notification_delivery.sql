begin;

-- Repara o único caminho de entrega:
-- notifications -> pg_net -> site publicado -> FCM -> Android.
-- A URL antiga apontava para um preview do projeto e a função anterior engolia
-- configuração ausente/erros sem qualquer estado consultável.
insert into public.push_config (id, endpoint_url, cron_secret)
values (
  1,
  'https://afilishop.lovable.app/api/public/send-push',
  ''
)
on conflict (id) do update
set endpoint_url = excluded.endpoint_url;

create table if not exists public.push_dispatch_attempts (
  notification_id uuid primary key
    references public.notifications(id) on delete cascade,
  request_id bigint,
  status text not null
    check (status in ('queued', 'delivered', 'no_tokens', 'failed', 'skipped_endpoint', 'skipped_secret', 'error')),
  detail text,
  attempt_count integer not null default 1 check (attempt_count > 0),
  attempted_at timestamptz not null default now()
);

create index if not exists push_dispatch_attempts_status_idx
  on public.push_dispatch_attempts(status, attempted_at);

alter table public.push_dispatch_attempts enable row level security;
revoke all on table public.push_dispatch_attempts from public, anon, authenticated;
grant select, insert, update, delete on table public.push_dispatch_attempts to service_role;

create or replace function public.dispatch_push_on_notification()
returns trigger
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
  endpoint text;
  secret_val text;
  request_identifier bigint;
begin
  select nullif(btrim(endpoint_url), '')
    into endpoint
    from public.push_config
   where id = 1;

  if endpoint is null then
    insert into public.push_dispatch_attempts (
      notification_id, status, detail, attempted_at
    ) values (
      new.id, 'skipped_endpoint', 'push_config endpoint ausente', now()
    )
    on conflict (notification_id) do update set
      request_id = null,
      status = excluded.status,
      detail = excluded.detail,
      attempt_count = public.push_dispatch_attempts.attempt_count + 1,
      attempted_at = excluded.attempted_at;
    return new;
  end if;

  select nullif(btrim(value #>> '{}'), '')
    into secret_val
    from public.app_secrets
   where key = 'PUSH_DISPATCH_SECRET'
   limit 1;

  if secret_val is null then
    insert into public.push_dispatch_attempts (
      notification_id, status, detail, attempted_at
    ) values (
      new.id, 'skipped_secret', 'PUSH_DISPATCH_SECRET ausente', now()
    )
    on conflict (notification_id) do update set
      request_id = null,
      status = excluded.status,
      detail = excluded.detail,
      attempt_count = public.push_dispatch_attempts.attempt_count + 1,
      attempted_at = excluded.attempted_at;
    return new;
  end if;

  select net.http_post(
    url := endpoint,
    headers := jsonb_build_object(
      'Content-Type', 'application/json',
      'x-dispatch-secret', secret_val
    ),
    body := jsonb_build_object(
      'user_id', new.user_id,
      'title', new.title,
      'body', new.body,
      'link', new.link,
      'type', new.type::text,
      'notification_id', new.id
    )
  ) into request_identifier;

  insert into public.push_dispatch_attempts (
    notification_id, request_id, status, detail, attempted_at
  ) values (
    new.id, request_identifier, 'queued', null, now()
  )
  on conflict (notification_id) do update set
    request_id = excluded.request_id,
    status = excluded.status,
    detail = null,
    attempt_count = public.push_dispatch_attempts.attempt_count + 1,
    attempted_at = excluded.attempted_at;

  return new;
exception when others then
  begin
    insert into public.push_dispatch_attempts (
      notification_id, request_id, status, detail, attempted_at
    ) values (
      new.id, null, 'error', left(sqlerrm, 500), now()
    )
    on conflict (notification_id) do update set
      request_id = null,
      status = excluded.status,
      detail = excluded.detail,
      attempt_count = public.push_dispatch_attempts.attempt_count + 1,
      attempted_at = excluded.attempted_at;
  exception when others then
    null;
  end;

  -- A notificação interna nunca deve ser perdida porque o push está indisponível.
  return new;
end;
$$;

revoke all on function public.dispatch_push_on_notification() from public;

drop trigger if exists trg_dispatch_push_on_notification on public.notifications;
create trigger trg_dispatch_push_on_notification
after insert or update of count, title, body, link, created_at
on public.notifications
for each row execute function public.dispatch_push_on_notification();

-- Reenvio com idempotência: só repete tentativas sem recibo concluído.
create or replace function public.retry_pending_push_dispatches(
  _limit integer default 100
)
returns integer
language plpgsql
security definer
set search_path = public
as $$
declare
  target record;
  retried integer := 0;
begin
  for target in
    select notification.id
      from public.notifications notification
      join public.push_dispatch_attempts attempt
        on attempt.notification_id = notification.id
     where (
       attempt.status <> 'queued'
       or attempt.attempted_at <= now() - interval '5 minutes'
     )
       and attempt.attempt_count < 20
       and not exists (
         select 1
           from public.push_dispatch_receipts receipt
          where receipt.notification_id = notification.id
            and receipt.status = 'done'
            and receipt.completed_at >= attempt.attempted_at
       )
     order by attempt.attempted_at
     limit greatest(1, least(coalesce(_limit, 100), 500))
     for update of notification skip locked
  loop
    -- Incluir title no SET dispara o mesmo trigger sem alterar o conteúdo.
    update public.notifications
       set title = title
     where id = target.id;
    retried := retried + 1;
  end loop;

  return retried;
end;
$$;

revoke all on function public.retry_pending_push_dispatches(integer) from public;
grant execute on function public.retry_pending_push_dispatches(integer) to service_role;

-- Cinco minutos mantém o lote dentro da janela pedida e torna o teste previsível.
update public.video_like_notification_batches
   set process_after = least(process_after, first_event_at + interval '5 minutes')
 where processed_at is null;

create or replace function public.queue_video_like_notification()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  target_owner uuid;
  actor_id uuid := new.user_id;
begin
  select user_id into target_owner
    from public.social_videos
   where id = new.video_id;

  if target_owner is null or target_owner = actor_id then
    return new;
  end if;

  insert into public.video_like_notification_batches (
    owner_id,
    video_id,
    actor_ids,
    like_count,
    first_event_at,
    last_event_at,
    process_after
  ) values (
    target_owner,
    new.video_id,
    array[actor_id],
    1,
    now(),
    now(),
    now() + interval '5 minutes'
  )
  on conflict (owner_id, video_id) where processed_at is null
  do update set
    actor_ids = case
      when actor_id = any(public.video_like_notification_batches.actor_ids)
        then public.video_like_notification_batches.actor_ids
      else public.video_like_notification_batches.actor_ids || actor_id
    end,
    like_count = cardinality(
      case
        when actor_id = any(public.video_like_notification_batches.actor_ids)
          then public.video_like_notification_batches.actor_ids
        else public.video_like_notification_batches.actor_ids || actor_id
      end
    ),
    last_event_at = now(),
    process_after = case
      when cardinality(
        case
          when actor_id = any(public.video_like_notification_batches.actor_ids)
            then public.video_like_notification_batches.actor_ids
          else public.video_like_notification_batches.actor_ids || actor_id
        end
      ) >= 50 then now()
      else public.video_like_notification_batches.process_after
    end;

  return new;
end;
$$;

-- Se a curtida for removida antes do lote sair, ela não gera notificação falsa.
create or replace function public.dequeue_video_like_notification()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  batch_id uuid;
  remaining_actors uuid[];
begin
  select id, array_remove(actor_ids, old.user_id)
    into batch_id, remaining_actors
    from public.video_like_notification_batches
   where video_id = old.video_id
     and processed_at is null
   for update;

  if batch_id is null then
    return old;
  end if;

  if cardinality(remaining_actors) = 0 then
    delete from public.video_like_notification_batches where id = batch_id;
  else
    update public.video_like_notification_batches
       set actor_ids = remaining_actors,
           like_count = cardinality(remaining_actors),
           last_event_at = now()
     where id = batch_id;
  end if;

  return old;
end;
$$;

revoke all on function public.queue_video_like_notification() from public;
revoke all on function public.dequeue_video_like_notification() from public;

drop trigger if exists trg_notify_on_video_like on public.video_likes;
drop trigger if exists trg_queue_video_like_notification on public.video_likes;
create trigger trg_queue_video_like_notification
after insert on public.video_likes
for each row execute function public.queue_video_like_notification();

drop trigger if exists trg_dequeue_video_like_notification on public.video_likes;
create trigger trg_dequeue_video_like_notification
after delete on public.video_likes
for each row execute function public.dequeue_video_like_notification();

-- Comentários e respostas continuam imediatos; curtidas usam o lote acima.
drop trigger if exists trg_notify_on_video_comment on public.video_comments;
create trigger trg_notify_on_video_comment
after insert on public.video_comments
for each row execute function public.notify_on_video_comment();

-- Postgres Changes só entrega as tabelas que pertencem à publicação Realtime;
-- as políticas RLS existentes continuam filtrando o que cada cliente pode ler.
do $$
declare
  table_name text;
begin
  if exists (
    select 1 from pg_publication where pubname = 'supabase_realtime'
  ) then
    foreach table_name in array array[
      'notifications',
      'social_videos',
      'video_likes',
      'video_comments'
    ]
    loop
      if not exists (
        select 1
          from pg_publication_tables
         where pubname = 'supabase_realtime'
           and schemaname = 'public'
           and tablename = table_name
      ) then
        execute format(
          'alter publication supabase_realtime add table public.%I',
          table_name
        );
      end if;
    end loop;
  end if;
exception
  when duplicate_object or insufficient_privilege then
    raise notice 'Não foi possível completar a publicação Realtime: %', sqlerrm;
end;
$$;

-- Agenda processamento de lotes e nova tentativa de push sem criar duplicatas.
do $$
declare
  existing_job bigint;
begin
  if exists (select 1 from pg_namespace where nspname = 'cron') then
    for existing_job in
      select jobid
        from cron.job
       where jobname = 'retry-pending-notification-pushes'
    loop
      perform cron.unschedule(existing_job);
    end loop;

    perform cron.schedule(
      'retry-pending-notification-pushes',
      '*/5 * * * *',
      'select public.retry_pending_push_dispatches(100);'
    );
  end if;
exception
  when undefined_table or undefined_function or insufficient_privilege then
    raise notice 'pg_cron indisponível; o despachante continua registrando o diagnóstico';
end;
$$;

notify pgrst, 'reload schema';

commit;
