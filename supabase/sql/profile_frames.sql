-- OBSOLETO: a regra provisória por assinatura foi substituída por XP e atividade.
-- Aplicar as migrations 20261003180000, 20261003181000 e 20261003182000, em ordem.
-- Consulte IMPLEMENTACAO_ANDROID_1.4.24_SOCIAL.md. Nenhuma alteração é feita por este arquivo.
DO $$ BEGIN
  RAISE EXCEPTION 'Use as migrations versionadas de 20261003; o setup provisório foi removido';
END $$;
