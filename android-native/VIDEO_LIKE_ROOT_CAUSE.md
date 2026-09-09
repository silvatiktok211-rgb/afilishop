# Curtida recusada em alguns vídeos — diagnóstico e correção

## Causa encontrada

A função `public.upsert_social_notification`, introduzida pela migração `20260821155000_tiktok_style_social_notifications.sql`, tenta gravar as colunas `notifications.is_read` e `notifications.read`. O esquema do projeto usa `read_at`. Como a notificação é executada dentro da transação da curtida, o erro de coluna inexistente pode desfazer o registro da curtida e o contador. A função ignora a notificação quando o usuário curte o próprio vídeo, explicando o comportamento diferente entre os vídeos.

A consulta de contrato no backend `mdfmqslxlpwjczleyfjn`, usando a configuração pública existente e `limit=0`, confirmou:

| Coluna consultada | Resposta |
| --- | --- |
| `notifications.read_at` | HTTP 200 |
| `notifications.is_read` | HTTP 400, PostgreSQL `42703` |
| `notifications.read` | HTTP 400, PostgreSQL `42703` |
| `social_videos.id,likes_count,saves_count` | HTTP 200 |

Nenhum dado foi gravado no backend por essa consulta. Ela verifica o esquema exposto; não obtém a definição da função instalada nem o log de uma sessão específica do usuário.

## Correção do banco

Arquivo: [`20260909180000_fix_video_engagement_notification_columns.sql`](../supabase/migrations/20260909180000_fix_video_engagement_notification_columns.sql).

Migração e testes integrados à `main` no commit `994c743b6d55c49a281bc7109ef3e264f2ac41c1`. Os ajustes do cliente Android permanecem na branch de trabalho para validação e uma futura versão.

- Usa apenas `read_at` para o estado de leitura.
- Mantém o agrupamento e a atualização das notificações de curtidas e salvamentos.
- Protege a transação da interação contra falhas posteriores na geração da notificação.
- Mantém as políticas RLS e as permissões existentes.
- Pode ser reaplicada sem apagar curtidas, vídeos ou notificações.

A migração é independente das duas correções anteriores de contadores. Também é necessário verificar a aplicação de `20260909123000_stabilize_video_engagement.sql` e `20260909160000_serialize_video_engagement_counts.sql`, cujos testes de concorrência passaram.

## Comportamento anterior e corrigido

Antes: uma notificação com campos inválidos podia reverter o like, e o Android transformava qualquer erro HTTP em “Não foi possível atualizar a curtida”.

Após aplicar a migração: a curtida e o salvamento em vídeo de outro criador geram ou atualizam a notificação com os campos corretos. Uma falha de notificação deixa de apagar a interação que a originou.

Na branch `codex/video-persistence-and-publishing`, o Android também foi ajustado para enviar o estado desejado de maneira idempotente, confirmar o registro no banco e preservar um código de diagnóstico sem expor a resposta interna do servidor. A abordagem usa o [contrato de upsert do PostgREST](https://docs.postgrest.org/en/stable/references/api/tables_views.html#upsert) e seus [códigos de erro](https://docs.postgrest.org/en/stable/references/errors.html).

## Testes

[Execução PostgreSQL 34363116518](https://github.com/silvatiktok211-rgb/afilishop/actions/runs/34363116518): **success**.

Após a integração na `main`, ambos os jobs PostgreSQL também passaram na [execução 34363562334](https://github.com/silvatiktok211-rgb/afilishop/actions/runs/34363562334).

- Falha anterior reproduzida com o SQL real da rotina: self-like aprovado, like em outro criador rejeitado com `42703`.
- Após a correção, likes e salvamentos em dois vídeos de outro criador persistem; notificações são inseridas e agrupadas corretamente.
- Repetição idempotente, descurtir e curtir novamente mantêm registros e contadores corretos.
- Falha de chave estrangeira na notificação não desfaz a curtida.
- Visitantes não podem gravar; uma conta não pode registrar nem remover a interação de outra.
- Reaplicação da migração preserva dados.
- Regressão anterior dos cinco contadores concorrentes também passou.

O banco de teste usa as definições reais de likes, salvos e notificações com uma estrutura mínima de perfis/vídeos e simulação local da identidade autenticada. Isso não equivale a validar login ou uma sessão real do aplicativo.

Validação Android: [execução 34363116576](https://github.com/silvatiktok211-rgb/afilishop/actions/runs/34363116576), **success**. Foram executados `lintDebug testDebugUnitTest assembleDebug`. Os seis novos testes HTTP cobrem repetição idempotente, confirmação de remoção, preservação do código `42703`, ausência de confirmação por política de acesso, sessão expirada e cancelamento.

Resultado: `BUILD SUCCESSFUL in 6m 36s`; 35 testes registrados, 34 aprovados, 1 ignorado, 0 falhas e 0 erros. O teste ignorado depende do catálogo empacotado, ausente nesta validação isolada. O APK debug gerado por esse teste não foi publicado como nova versão instalável.

## Arquivos alterados nesta correção

Integrados à `main`:

- `supabase/migrations/20260909180000_fix_video_engagement_notification_columns.sql`
- `supabase/tests/video_engagement_notifications.py`
- `supabase/tests/video_engagement_schema_probe.py`
- `.github/workflows/video-engagement-regression.yml`
- `android-native/VIDEO_LIKE_ROOT_CAUSE.md`

Na [branch de ajustes Android](https://github.com/silvatiktok211-rgb/afilishop/tree/codex/video-persistence-and-publishing), commit `7627c98d5839649fcd4997756814473ee2d42574`:

- `android-native/source/app/src/main/java/com/afilishop/app/data/AfiliShopRepository.kt`
- `android-native/source/app/src/main/java/com/afilishop/app/data/VideoMembershipRequests.kt`
- `android-native/source/app/src/test/java/com/afilishop/app/data/VideoMembershipRequestsTest.kt`
- `android-native/source/app/build.gradle`
- `.github/workflows/android-engagement-validation.yml`

## O que falta

A correção está preparada no GitHub. **A migração ainda não foi aplicada por esta sessão ao banco em uso.** O acesso atual ao GitHub permite editar o código, mas não executar SQL administrativo no backend. A integração da Lovable foi oferecida para localizar e administrar o projeto existente; a conexão ainda não foi confirmada.

Após aplicar a migração no projeto correto, validar no aparelho: curtir e salvar o próprio vídeo e vídeos de outros criadores; navegar e reabrir o aplicativo; descurtir/remover dos salvos; verificar contador e notificação; testar visitante e troca de conta.

A reformulação de Publicar continua pendente, conforme a condição de estabilizar primeiro o feed. Não foi gerado outro APK como substituto dessa correção de banco. A versão 1.4.9 instalada continuará usando o mesmo backend e poderá receber o efeito da correção quando a migração for aplicada.
