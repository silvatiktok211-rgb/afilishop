-- SQL 12: validate the metadata of a claimed job. Read-only storage access.
begin;
create or replace function public.video_copy_validate_job(
  p_job_id uuid, p_attempt integer
)
returns boolean
language sql stable security invoker
set search_path = ''
as $$
  select exists (
    select 1
    from public.video_copy_scan_jobs j
    join public.social_videos v on v.id = j.video_id
    join storage.objects o on o.bucket_id = 'videos' and o.name = j.object_key
    where j.id = p_job_id
      and j.attempts = p_attempt
      and j.status = 'processing'
      and j.lease_until > now()
      and v.video_url = 'https://mdfmqslxlpwjczleyfjn.supabase.co/storage/v1/object/public/videos/' || j.object_key
      and coalesce(to_jsonb(o)->>'owner_id', to_jsonb(o)->>'owner') = v.user_id::text
      and to_jsonb(o)->>'version' = j.object_version
  );
$$;
revoke all on function public.video_copy_validate_job(uuid, integer) from public, anon, authenticated;
grant execute on function public.video_copy_validate_job(uuid, integer) to service_role;
commit;
select
  has_function_privilege('service_role','public.video_copy_validate_job(uuid,integer)','EXECUTE') as servidor_autorizado,
  has_function_privilege('authenticated','public.video_copy_validate_job(uuid,integer)','EXECUTE') as usuario_autorizado,
  has_schema_privilege('service_role','storage','USAGE') and has_table_privilege('service_role','storage.objects','SELECT') as leitura_storage;
