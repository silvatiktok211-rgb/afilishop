# Visualizações reais no Android existente

Implementado na branch `test/android-1-4-24-no-age-gate`, usando o mesmo banco do Lovable. Não há backend novo, SDK novo ou serviço de IA. A migração desta entrega **ainda não foi aplicada ao projeto hospedado**: a sessão não tem conexão administrativa do Lovable/Supabase. O código Android não incrementa artificialmente quando a função do servidor está ausente.

## Diagnóstico

Antes, `VideosScreen` chamava `recordVideoView` no primeiro play. O ViewModel somava `+1` antes da resposta; o repositório podia inserir diretamente em `video_view_events`. A deduplicação usava apenas o UUID da impressão: voltar ao vídeo com outro UUID podia contar imediatamente. Não existia validação de três segundos nem cooldown do espectador. O perfil já tinha views por vídeo, mas a formatação não suportava bilhões.

## Fluxo executável

1. Quando o player realmente começa, `beginVideoView(videoId, impressionId)` obtém um desafio do servidor. Isso **não cria uma view**.
2. `QualifiedVideoPlayback.update` soma tempo monotônico somente enquanto `player.isPlaying`, a página está ativa e o app está em primeiro plano. Pausa, buffering, busca, áudio em segundo plano e páginas vizinhas não fornecem esse tempo. Lacunas de agendamento são limitadas a 500 ms para evitar crédito artificial. A posição do player não é usada como prova: aumentar a velocidade ou buscar o final não satisfaz três segundos.
3. Após **3.000 ms acumulados de play elegível na mesma impressão**, uma única confirmação é enviada. Loops automáticos continuam na mesma impressão. Vídeos curtos que terminem antes de três segundos sem replay não contam nesta política; não foi adicionada uma regra percentual.
4. `QualifiedVideoViewRequests.confirm` espera também três segundos desde o recebimento do desafio. Uma rede lenta pode atrasar a confirmação; não cria tempo de play. A prova enviada é o mínimo de 3.000 ms; a qualidade completa de reprodução continua no endpoint de engajamento existente.
5. O servidor usa `auth.uid()` do JWT verificado, ou uma credencial opaca de convidado criada pelo servidor. Confere vínculo do desafio, tempo do servidor, tempo mínimo alegado, validade de dez minutos, limites e cooldown.
6. A transação insere o evento qualificado. O trigger faz `UPDATE social_videos SET views_count = views_count + 1` atomicamente, com bloqueio da linha. A resposta contém o contador oficial. O cliente não soma `+1`.
7. `withVideoCounts` atualiza as cópias no feed, no perfil e nos salvos e preserva os outros contadores quando recebe apenas views. A consulta do perfil lê `social_videos.views_count`; não há uma segunda contagem divergente.

São duas chamadas HTTP POST no PostgREST que o app já utiliza, com `apikey` público e, quando disponível, `Authorization: Bearer <JWT do usuário>`:

```http
POST /rest/v1/rpc/begin_qualified_video_view
Content-Type: application/json

{"_video_id":"<UUID>","_impression_id":"<UUID>","_viewer_token":null,"_source":"android_feed"}
```

Resposta de início:

```json
{"ok":true,"view_token":"<desafio UUID>","viewer_token":"<credencial opaca somente no primeiro início de convidado>","views_count":93}
```

Após o play elegível:

```http
POST /rest/v1/rpc/confirm_qualified_video_view
Content-Type: application/json

{"_view_token":"<desafio UUID>","_watch_time_ms":3000,"_viewer_token":"<credencial de convidado, ou null quando autenticado>"}
```

```json
{"ok":true,"counted":true,"reason":"counted","views_count":94}
```

Uma repetição da confirmação devolve `counted:false`, `reason:"duplicate"` e o valor oficial. Uma nova impressão do mesmo usuário/vídeo dentro de **45 minutos** devolve `reason:"cooldown"`. Depois desse intervalo, uma nova impressão com três segundos pode contar novamente.

## Banco e proteção

SQL completo: `supabase/migrations/20261008190000_qualified_video_views.sql`.

| Estrutura | Finalidade |
|---|---|
| `social_videos.views_count bigint` | Contador oficial de 64 bits; suporta 3,5 bilhões sem overflow |
| `video_view_events` | Eventos existentes, acrescidos de `impression_id`, `viewer_key`, `watch_time_ms`, `qualified_at` e `source` |
| `private.video_view_guests` | Hash SHA-256 da credencial opaca, ID do convidado e expiração de 30 dias |
| `private.video_view_attempts` | Desafio vinculado a espectador/vídeo/impressão, início do servidor e estado de confirmação |
| `private.video_view_cooldowns` | Uma linha por espectador/vídeo com o último instante contado |

Proteções efetivamente implementadas:

- Identidade autenticada vem do JWT; a API não aceita um `userId` escolhido pelo cliente. O convidado reaproveita a credencial em SharedPreferences, inclusive após reiniciar o app.
- O desafio é gerado no servidor. Um tempo de play alegado de três segundos não é aceito imediatamente: o relógio do servidor também precisa confirmar três segundos. Tempo alegado maior que o intervalo do servidor, com tolerância de 500 ms, é rejeitado.
- Desafio e cooldown são serializados por espectador usando `pg_advisory_xact_lock`; a unicidade da impressão e a transação tornam reenvios idempotentes. Views de espectadores diferentes incrementam a linha atomicamente.
- Limites no banco: **60 novos desafios/minuto/espectador** e **20 views qualificadas/minuto/espectador**. O desafio vence em dez minutos.
- `anon` e `authenticated` não podem inserir, atualizar ou excluir diretamente eventos de view. Um trigger bloqueia alterar `views_count` ou publicar um vídeo já com views pelo acesso direto de clientes.
- RPC antiga de view instantânea passa a devolver `false`. A migração revoga acesso dos clientes aos antigos helpers de métricas manuais e metas artificiais que podiam escrever views como definer. Manutenção administrativa diretamente no banco continua possível.
- Funções privilegiadas usam `search_path = ''`, objetos qualificados e grants explícitos. As tabelas privadas têm RLS e não têm grants de cliente.

Isso não é prova criptográfica de atenção humana: um cliente modificado pode esperar três segundos e mentir sobre play. Apagar os dados de convidado também cria outra identidade; o limite por espectador não é um limite global por IP. JWT, desafios, relógio, cooldown e limites reduzem manipulação e impedem incrementos diretos, mas não substituem uma camada de proteção contra bots no gateway. Nenhuma configuração dessa camada foi inventada ou alterada nesta entrega.

## Exibição e perfil

`formatVideoViews(Long)` é usado na tela de vídeo, nos cards da home e na grade do perfil:

| Views oficiais | Texto |
|---:|---|
| 93 | `93` |
| 1.200 | `1.2K` |
| 15.400 | `15.4K` |
| 1.200.000 | `1.2M` |
| 3.500.000.000 | `3.5B` |

A grade mostra o número de cada vídeo, uma das opções solicitadas. Não foi adicionado `users.totalViews`; isso evita duplicar um agregado que a interface não exige. O Realtime existente para o vídeo ativo e a consulta do perfil seguem lendo o mesmo contador oficial. A atualização imediata após confirmação afeta também um perfil já carregado.

## Arquivos e funções

| Arquivo | Mudança |
|---|---|
| `ui/QualifiedVideoPlayback.kt` | Cronômetro elegível e uma qualificação por impressão |
| `data/QualifiedVideoViewRequests.kt` | Início/confirmação, identidade de convidado, espera conservadora e retry limitado de `too_early` |
| `data/AfiliShopRepository.kt` | RPCs existentes de transporte; remove fallback de INSERT direto |
| `ui/AfiliShopViewModel.kt` | `beginVideoView`, confirmação sem soma otimista, propagação dos valores oficiais |
| `ui/screens/VideosScreen.kt` | Integração com listener do player, tick e visibilidade; contador exibido |
| `ui/screens/ProfileScreen.kt`, `HomeScreen.kt` | Formatação compartilhada de views nos cards |
| `model/ApiModels.kt`, `IntegrationModels.kt` | Views passam de `Int` para `Long` |
| `model/VideoViewFormat.kt` | K/M/B com arredondamento e transição correta de sufixo |
| `data/VideoRecommendationEngine.kt` | Conversão limitada para o catálogo `Int` já existente; exibição continua em 64 bits |
| Migração SQL | Funções, grants, tabelas auxiliares, cooldown e contador atômico |

## Validação e ativação

Os testes Android de play, transporte, formatação e propagação são executados junto com a suíte existente por `testDebugUnitTest`. `lintDebug` valida o app compilado. Não há teste de dispositivo físico nem teste do banco hospedado nesta entrega.

Resultado local desta entrega: **178 testes Android, 177 aprovados, 1 ignorado por depender de um snapshot opcional já ausente**. Os **23 testes novos** passaram. A suíte de ranking anterior também passou. `testDebugUnitTest lintDebug` terminou com `BUILD SUCCESSFUL`: **zero erros de lint**, 89 avisos e 6 hints. O teste SQL terminou com **24 checks aprovados**.

O teste SQL aplica **a migração anterior real e a migração nova** numa instância isolada PostgreSQL/PGlite. Ele cobre qualificação, relógio, cooldown, usuários e convidados, privilégios, RPC manual, limites, expiração, 64 bits e reexecução da migração. Os 32 reenvios são transações enfileiradas numa conexão PGlite: comprovam idempotência, não uma medição de contenção em múltiplas conexões.

Para executar o teste SQL em um ambiente de desenvolvimento com Node e PGlite instalado:

```sh
PGLITE_MODULE=/caminho/node_modules/@electric-sql/pglite/dist/index.js node supabase/tests/qualified_video_views.mjs
```

PGlite é apenas uma ferramenta de teste: não foi acrescentado às dependências do app ou do projeto hospedado.

Para ativar, aplicar a migração completa no **mesmo** projeto Lovable/Supabase e publicar o Android com esta alteração. APKs e clientes web antigos que enviam views no primeiro play ou inserem direto deixam de contar após a migração; esses clientes precisam adotar o mesmo protocolo se devem continuar contando. Coordenar a atualização evita uma janela com os dois protocolos incompatíveis. Não foi disparado um build do Codemagic nesta entrega.

Os números históricos são preservados: os eventos antigos não têm prova de tempo e não podem ser certificados retroativamente como views de três segundos. A regra nova vale para as novas contagens após a ativação.
