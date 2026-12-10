# Painel AfiliShop — revisão humana de vídeos

**Status: branch de desenvolvimento, NÃO publicada.** Sem mudanças no banco de produção e sem ativação da fiscalização secundária.

## Diagnóstico de origem
- O banco possui a fila `secondary_ai_review_jobs` com resultados `candidate` para avaliação humana.
- A fila não estava exposta no painel web existente e não havia uma decisão humana auditável associada aos resultados.
- A página de métricas abria em `Meus vídeos` e só carregava 120 registros sem paginação.
- A lista de usuários não oferecia pesquisa, filtro ou paginação, e operações concorrentes podiam ser disparadas sem indicador.

## Entregue NESTA branch
- Painel: link `Revisão de Vídeos` na página administrativa, apontando para `/admin/videos-metricas#revisao`.
- Fila de revisão: leitura de resultados da IA com checagem de admin no servidor, lista de candidatos, filtro, player nativo e motivo explícito.
- Decisão humana: aprovar revisão, solicitar investigação ou restringir vídeo, com registro de administrador, motivo, data e revisão de origem artificial como mera avaliação (não prova).
- Rejeição: desativa o vídeo e ativa `moderation_disabled` em transação SQL; a moderação existente impede usuário comum de remover o bloqueio.
- Aprovação: não remove bloqueios anteriores e não publica conteúdo restrito.
- Lista de vídeos: todos os usuários como seleção inicial, paginação de 30 registros e reprodução por player.
- Lista de usuários: pesquisa, filtro por status, paginação de 20, refresh e proteção na UI contra autobanimento / rebaixar o próprio cargo.

## Pendência de integração
- A migração `supabase/migrations/20261210173000_admin_video_review_decisions.sql` **não foi aplicada**. A interface fica em modo de consulta e bloqueia decisões até a migração estar disponível no backend.
- Os resultados já existentes podem ser lidos pelo administrador, mas precisam ser reconciliados após migração e antes do uso em produção.
- A implementação ainda precisa de testes de tipo/build web, login admin real, reprodução da mídia do R2 e simulações de aprovação/rejeição em ambiente não produtivo.
- Notificações aos criadores e histórico detalhado com possibilidade de recurso não foram implementados. A alteração de estado pode ter impacto no feed Android e deve ser validada.
- O status de origem artificial é uma **suspeita revisada por humano**, não um certificado de procedência e não ativa automaticamente selo `ai_generated`.
- Os demais módulos do painel administrativo **não** foram todos auditados/testados; esta alteração cobre apenas revisão, lista de vídeos e lista de usuários.

## Verificações obrigatórias antes de merge/publicação
1. Em ambiente de teste, aplicar a migração via fluxo versionado e confirmar RLS; consultar como editor e usuário comum (deve falhar).
2. Abrir uma análise em status `candidate`, assistir ao vídeo, testar review e auditoria.
3. Confirmar que o bloqueio não pode ser removido pelo dono do vídeo; testar aprovação de um vídeo já restrito (deve falhar).
4. Confirmar que nenhuma classificação de IA sozinha reprova, penaliza ou informa falso selo de procedência.
5. Executar typecheck/build web e testes de regressão, sem compilar APK Android.
6. Concluir validação do player com URLs reais do R2, inclusive vídeo indisponível.
7. Após revisão explícita do proprietário, publicar/mesclar em etapa separada.

**Produção e serviços externos:** nenhuma mudança de segredo, Cloudflare, AWS, bancos ou APK foi feita nesta branch.
