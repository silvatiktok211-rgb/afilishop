# Auditoria do AfiliShop para reconstrução Android nativa

## Escopo analisado

O repositório atual é uma aplicação web React/TypeScript com TanStack Router, Supabase e integrações server-side. A pasta `android/` existente é um projeto Bubblewrap/TWA com `packageId` `app.lovable.afilishop.twa`; por isso, não atende ao requisito de um aplicativo Android nativo. O projeto original foi preservado e a nova implementação foi criada em `android-native/`.

## Mapa de navegação encontrado

| Grupo | Rotas identificadas | Tratamento na implementação nativa |
|---|---|---|
| Autenticação | `/login`, `/cadastro`, `/recuperar-senha`, `/reset-password` | Login e cadastro nativos com Supabase Auth; recuperação pode ser adicionada ao mesmo repositório |
| Descoberta | `/`, `/busca`, `/categoria/$slug` | Início e Explorar nativos, com busca REST e categorias carregadas do Supabase |
| Catálogo | `/produto/$id`, `/loja/$slug`, `/seja-vendedor` | Detalhe de produto nativo; loja e fluxo de vendedor ficam como extensões de rota |
| Social e vídeo | `/videos`, `/perfil/$userId`, `/perfil/$userId/seguidores`, `/perfil/$userId/seguindo`, `/postar`, `/lives` | Feed vertical nativo com Media3, perfil base e preparação para publicação; lives exige cliente Agora |
| Monetização | `/planos`, `/dashboard-vip`, `/pontos`, `/ranking` | Área VIP nativa e navegação preparada; cobrança Google Play deve permanecer mediada pelo backend |
| Conta e comunicação | `/conta`, `/conta/configuracoes`, `/favoritos`, `/notificacoes`, `/mensagens`, `/mensagens/$conversationId` | Conta e atalhos nativos; favoritos, push e chat dependem de endpoints autenticados adicionais |
| Administração | `/admin/*` incluindo usuários, vídeos, banners, categorias, planos, integrações ML e configurações | Deve permanecer protegido por papel e ser exposto apenas em uma futura área administrativa nativa ou painel web seguro |

## Serviços e dados reaproveitados

O frontend utiliza Supabase para autenticação, banco de dados, storage e realtime. Os modelos e consultas observados incluem `products`, `categories`, `banners`, `profiles`, `social_videos`, `user_roles`, `user_subscriptions`, `vip_affiliate_links`, `vip_search_history`, `vip_search_usage`, `product_clicks`, `product_comments` e estruturas de mensagens e notificações. A primeira camada nativa consulta diretamente as tabelas públicas de catálogo e vídeos por REST e usa os endpoints `/auth/v1/token` e `/auth/v1/signup`.

As funções privilegiadas existentes permanecem server-side: integração com Mercado Livre, OAuth, FCM HTTP v1, Google Play service account, Agora token, métricas e operações administrativas. O app não copia `SUPABASE_SERVICE_ROLE_KEY`, `FIREBASE_SERVICE_ACCOUNT`, `GOOGLE_PLAY_SERVICE_ACCOUNT`, `AGORA_APP_CERTIFICATE` nem outras credenciais para o dispositivo.

## Mercado Livre

A lógica web diferencia corretamente anúncios, produto de catálogo e User Product. A implementação nativa contém `MercadoLivreLinkParser`, que preserva essa distinção para os padrões `/p/MLB...`, `/up/MLBU...`, IDs `MLB...` e parâmetros `wid`, `item_id` e `pdp_filters`. O parser não trata qualquer número ou trecho arbitrário da URL como `item_id`; a resolução completa de catálogo e publicação continua no backend existente.

## Identidade visual preservada

O tema nativo usa fundo creme/branco, laranja principal `#FF6A00`, cartões arredondados, sombras leves, navegação inferior, destaque de descontos e tipografia Material 3. O feed vertical usa reprodução automática, repetição do vídeo atual e liberação do ExoPlayer ao sair da tela para limitar consumo de memória.

## Estado de entrega

| Item | Estado |
|---|---|
| Projeto independente Kotlin/Compose | Implementado |
| Navegação nativa sem WebView/TWA | Implementado |
| APK debug | Compilado e validado com `compileSdk 35` |
| AAB release | Compilado com sucesso |
| Supabase catálogo e autenticação | Implementado com fallback demonstrativo offline |
| Feed vertical de vídeos | Implementado com Media3/ExoPlayer |
| Parser de links Mercado Livre | Implementado e isolado em utilitário testável |
| FCM, Storage de uploads, Billing Play, Agora e chat | Preparados arquiteturalmente; integração final exige endpoints/credenciais e testes de conta |
| Painel administrativo nativo | Mantido no projeto web original; não aberto ao cliente Android |

## Arquivos principais

A entrada é `android-native/app/src/main/java/com/afilishop/app/MainActivity.kt`. A navegação está em `ui/AfiliShopApp.kt`, o estado em `ui/AfiliShopViewModel.kt`, a integração REST em `data/AfiliShopRepository.kt`, o parser em `util/MercadoLivreLinkParser.kt` e as telas Compose em `ui/screens/`. As instruções de configuração e build estão em `android-native/README.md`.

## Segunda etapa de integrações

A continuação adicionou um serviço Firebase Messaging opcional, com permissão `POST_NOTIFICATIONS`, canal de notificações e registro de tokens Android em `user_push_tokens`; uploads nativos via `GetContent` para os buckets `videos` e `avatars`; leitura de notificações e preferências; comunidade e mensagens usando `conversations` e `messages`; consulta de salas ativas e presentes em `lives` e `live_gifts`; consulta do plano atual em `user_subscriptions`; e uma tela administrativa que só é disponibilizada quando `user_roles` confirma `role=admin`.

O Billing VIP agora usa `BillingClient` no Android e o endpoint autenticado `/api/mobile/billing/activate`. O endpoint identifica o usuário pelo access token Supabase, recebe apenas `sku` e `purchaseToken`, e delega a confirmação para `verifyGooglePlaySubscription` usando credenciais server-side. A regra de ativação foi centralizada em `src/lib/srv/play-billing-core.ts`, reutilizada pelo fluxo web e pelo Android.

## Validação final

| Verificação | Resultado |
|---|---|
| `:app:assembleDebug` | Sucesso |
| `:app:testDebugUnitTest` | Sucesso |
| `:app:bundleRelease -x lintVitalAnalyzeRelease` | Sucesso; a tarefa lint vital foi excluída apenas por encerramento do daemon no sandbox durante análise de release |
| `pnpm test` | Sucesso |
| `pnpm exec tsc --noEmit` | Sucesso |
| `pnpm run build:dev` | Sucesso |
| Chaves privadas no módulo Android | Não encontradas |

A análise `lintVitalAnalyzeRelease` não indicou erro de código antes de o daemon ser encerrado pelo limite de recursos do ambiente; o bundle foi empacotado com a tarefa de lint vital explicitamente excluída para permitir a validação do artefato.
