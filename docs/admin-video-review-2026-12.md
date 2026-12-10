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

## Ajustes do Android / Configurações e privacidade (10/12)
- `SettingsScreen.kt`: tela simplificada com Conta, Privacidade, Notificações, Preferências e Informações legais; links duplicados para comunidade/favoritos/pontos/lives removidos das configurações, sem remover as respectivas telas do aplicativo.
- A exclusão de conta continua disponível em `Conta e segurança`; retirada a duplicidade no rodapé das configurações.
- Push: cartão de status mais compacto quando as notificações estão ativas.
- `AfiliShopViewModel.refreshAdminAccess`: revalida o cargo `admin` exclusivamente por `user_roles`, distinguindo erro de rede de recusa definitiva; não concede papéis no banco.
- `AdminScreen.kt`: mostra estado de verificação com ação de tentar novamente, evitando tela administrativa em branco; fila de revisão humana com player e decisões dependentes da migração SQL.
- `src/routes/api/mobile/admin.ts`: corrigida a consulta de `user_roles` com JWT validado, porque `auth.getUser(token)` isoladamente não autentica as próximas consultas de um cliente Supabase sem sessão. Valida também conta ativa e não banida.
- Endpoint móvel envia dados de fila da IA e aceita decisão somente após validação do administrador e pela RPC autenticada; se a migração não estiver disponível, os controles de decisão ficam bloqueados.
- Conta atual no DB de produção: 1 papel admin em `user_roles` para uma conta ativa (verificação de leitura; a identidade efetivamente logada no APK não é conhecida nesta auditoria).
- **Não houve build nem teste com APK instalado**. Confirmar em ambiente de teste o login real, acesso da função mobile admin, reprodução MP4/R2, fila, cache de sessão e restrição a não-admin. Publicação depende de decisão explícita do proprietário.

## Ajuste de UX solicitado: painel único e tema desativado
- Em `SettingsScreen.kt`, removida completamente a opção **Aparência/Tema** e seu diálogo. O mecanismo de tema existente fora de Configurações não foi alterado nem reativado.
- Removida a linha avulsa `Permissões da conta` para evitar um segundo acesso/controle administrativo visível. A revalidação automática do cargo no backend ao abrir Configurações foi preservada.
- Um único item **Painel administrativo**, dentro da seção **Administração**, só aparece se `isAdmin` e o ID da conta logada coincidir com `accountAccessUserId` já verificado. Usuários comuns não veem a seção.
- Removido o atalho adicional **Admin** do menu de ações flutuantes. A tela administrativa e as APIs continuam verificando o cargo no servidor; a ausência do botão não substitui essa proteção.
- Mantido o layout compacto em cartões escuros com detalhes laranja, sem mexer nas funções existentes de notificações, segurança e lives.
- Verificação estática das chamadas `SettingsScreen`, `AfiliFloatingActions` e dos pares de chaves: sem erros encontrados. **Não foi realizada compilação de APK nem teste no dispositivo**.

## Central dedicada de revisão de vídeos — prioridade máxima
- **Android:** rota nativa `admin-review`, arquivo `AdminVideoReviewScreen.kt`. O painel `AdminScreen` agora tem uma única chamada `Abrir Central de Revisão`; o player e as decisões saíram do painel geral.
- **Web:** página exclusiva `/admin/revisao-videos`, com link próprio no painel. Removida a fila incorporada em `videos-metricas`. Tipos registrados em `src/routeTree.gen.ts` (gerado novamente pelo TanStack Router no build).
- Fluxo: painel → fila (Pendentes, Alertas, IA, Decididos, Todos) → vídeo completo → resultado **real** da IA → avaliação humana de possível IA → justificativa → decisão. Botões finais são bloqueados se a migração do banco ainda não estiver instalada.
- **Alertas graves:** `candidate.suggestTemporaryHide` recebe destaque de prioridade; `candidate.labels` descreve os sinais efetivamente disponíveis (`sensitive_conflict`, `dangerous_activity`, `age_18`, `ai_generated`). Não exibir porcentagem de certeza, diagnóstico textual inventado ou alegar análise de áudio por este pipeline.
- Reprodução Android com `VideoView`/MediaController e controle de ciclo de vida. A aprovação só fica habilitada após evento de vídeo efetivamente renderizado; a reprodução deve ser validada com URLs R2 reais. Restrições requerem confirmação adicional.
- `needs_more_info` agora é uma etapa intermediária, que permite retomar a mesma revisão e concluir com `approved` ou `rejected`. Cada transição grava uma nova entrada no histórico `moderation_audit` e o registro `admin_video_review_decisions` mantém o estado mais recente.
- Endpoint mobile inclui informações anteriores da revisão (justificativa, data e avaliação de origem), separando sempre a suspeita humana de prova verificada de procedência.
- **Pendente:** migrar e testar em homologação, verificar limites/decisões com conta admin e não-admin, testar R2 real no aparelho e verificação de tipos/compilação. A branch permanece NÃO PUBLICADA.

## Evidência de IA por quadro — sem chamadas adicionais
- `cloudflare-secondary-moderation.server.ts`: `proposeDecision` mantém os rótulos originais e acrescenta `frameObservations` limitado aos quadros já examinados; inclui somente número ordinal, categoria realmente lida e o booleano real de suspeita visual sintética (ou `null` se análise indisponível).
- `secondary-review-queue.server.ts` já salva o objeto retornado em `candidate` (JSONB, limite 16 KB); não há nova API ou modelo, logo nenhuma chamada extra.
- Em Android e web, mostra os registros quando disponíveis; resultados antigos sem `frameObservations` continuam com os rótulos anteriores. Sem invenção de explicações ou graus de confiança.
- Incluído teste de regressão para garantir que resultados ambíguos não se transformem em parecer definitivo e que a ordem dos quadros seja preservada.
- Verificação real somente leitura de 10/12/2026: 9 candidatos, 2 com `age_18`, zero com `suggestTemporaryHide` e zero com `ai_generated`. Todos possuem `video_url` HTTPS. Não há tabela `admin_video_review_decisions` em produção até esta revisão.
