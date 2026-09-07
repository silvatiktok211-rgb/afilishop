-- Testes de RLS para usuários anônimos
begin;

-- Verificar que anon pode ler likes
select exists(
  select 1 from information_schema.role_table_grants
  where grantee = 'anon' and table_name = 'video_likes' and privilege_type = 'SELECT'
) as anon_can_read_likes;

-- Verificar que anon pode ler comments
select exists(
  select 1 from information_schema.role_table_grants
  where grantee = 'anon' and table_name = 'video_comments' and privilege_type = 'SELECT'
) as anon_can_read_comments;

-- Verificar que anon pode ler saves
select exists(
  select 1 from information_schema.role_table_grants
  where grantee = 'anon' and table_name = 'video_saves' and privilege_type = 'SELECT'
) as anon_can_read_saves;

-- Verificar que anon pode inserir shares
select exists(
  select 1 from information_schema.role_table_grants
  where grantee = 'anon' and table_name = 'video_shares' and privilege_type = 'INSERT'
) as anon_can_insert_shares;

-- Verificar que anon pode inserir view events
select exists(
  select 1 from information_schema.role_table_grants
  where grantee = 'anon' and table_name = 'video_view_events' and privilege_type = 'INSERT'
) as anon_can_insert_views;

commit;
