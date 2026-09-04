-- Mantém vídeos HD/Full HD no arquivo original. O aplicativo envia por streaming
-- e não reduz resolução, bitrate ou proporção. O limite global do projeto no
-- painel do Supabase também deve ser igual ou superior a este valor.
update storage.buckets
set file_size_limit = 524288000
where id = 'videos';
