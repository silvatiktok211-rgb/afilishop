-- AFILISHOP | Diagnostico SOMENTE LEITURA do contador de visualizacoes.
-- Banco esperado: Lovable Cloud original, NAO a ponte Cloudflare R2.
-- Nao altera visualizacoes manuais, nao executa migrations, nao escreve no banco.
-- Execute as tres consultas no editor SQL do banco ORIGINAL, se tiver acesso direto.
-- IMPORTANTE: views_count pode incluir numeros adicionados manualmente.
-- Por isso event_count != views_count, isoladamente, NAO prova corrupcao
-- e NAO deve ser usado para zerar ou recalcular contadores historicos.

-- 1. Disponibilidade do protocolo de 3 segundos e de colunas necessarias.
SELECT
  to_regprocedure('public.begin_qualified_video_view(uuid,uuid,text,text)') IS NOT NULL
    AS inicio_qualificado_instalado,
  to_regprocedure('public.confirm_qualified_video_view(uuid,bigint,text)') IS NOT NULL
    AS confirmacao_qualificada_instalada,
  to_regprocedure('public.record_video_view(uuid,uuid,text)') IS NOT NULL
    AS rpc_de_visualizacao_antiga_instalada,
  to_regclass('private.video_view_attempts') IS NOT NULL
    AS tentativas_privadas_instaladas,
  EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema='public' AND table_name='video_view_events'
      AND column_name='impression_id'
  ) AS coluna_impressao_instalada,
  EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema='public' AND table_name='video_view_events'
      AND column_name='qualified_at'
  ) AS coluna_qualificada_instalada,
  EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema='public' AND table_name='social_videos'
      AND column_name='views_count'
  ) AS coluna_contador_instalada;

-- 2. Triggers presentes: identifica se algum INSERT de evento atualiza o contador.
-- Um trigger existir nao prova que esta funcionando; examinar a definicao e os logs.
SELECT
  c.relname AS tabela,
  t.tgname AS nome_trigger,
  pg_get_triggerdef(t.oid) AS definicao
FROM pg_trigger AS t
JOIN pg_class AS c ON c.oid=t.tgrelid
JOIN pg_namespace AS n ON n.oid=c.relnamespace
WHERE n.nspname='public'
  AND c.relname IN ('social_videos','video_view_events')
  AND NOT t.tgisinternal
  AND (
    t.tgname ILIKE '%view%'
    OR t.tgname ILIKE '%engagement%'
  )
ORDER BY tabela, nome_trigger;

-- 3. Comparacao de eventos com contadores existentes somente nos videos do R2.
-- NENHUM UPDATE: preserva quaisquer visualizacoes cadastradas manualmente.
SELECT
  v.id AS video_id,
  v.is_active,
  v.views_count AS contador_atual,
  count(e.id)::bigint AS eventos_exportaveis,
  count(e.id) FILTER (WHERE e.progress_pct > 0)::bigint AS eventos_com_progresso,
  max(e.created_at) AS ultimo_evento,
  v.updated_at AS ultima_atualizacao_do_video,
  CASE
    WHEN v.views_count=0 AND count(e.id)>0
      THEN 'EVENTOS_EXISTEM_MAS_CONTADOR_ZERO'
    ELSE 'ANALISE_MANUAL_NECESSARIA'
  END AS alerta
FROM public.social_videos AS v
LEFT JOIN public.video_view_events AS e ON e.video_id=v.id
WHERE v.video_url ILIKE '%r2-video%'
GROUP BY v.id, v.is_active, v.views_count, v.updated_at
ORDER BY ultimo_evento DESC NULLS LAST;
