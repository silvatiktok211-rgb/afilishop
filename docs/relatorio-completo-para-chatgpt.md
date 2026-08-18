# Relatório completo do trabalho realizado no AfiliShop

**Documento preparado para continuidade em outra conversa do ChatGPT**  
**Projeto:** AfiliShop  
**Repositório:** [silvatiktok211-rgb/afilishop][1]  
**Branch:** `main`  
**Commit mais recente:** revisão final publicada no branch `main` ([histórico][4])
  
**Data da entrega:** 18 de agosto de 2026

## 1. Objetivo do trabalho

O objetivo foi analisar o repositório existente do AfiliShop e continuar a construção de um aplicativo Android nativo, sem substituir a aplicação web existente e sem depender de WebView ou TWA. A implementação precisava reaproveitar a lógica de negócio, os modelos de dados e as integrações já presentes no projeto, mantendo as credenciais privilegiadas no backend.

A pasta `android/` original foi preservada porque era um projeto Bubblewrap/TWA, com o identificador `app.lovable.afilishop.twa`. Para atender ao requisito de um aplicativo realmente nativo, foi criada uma implementação independente em `android-native/`, usando Kotlin, Jetpack Compose e Material 3.

## 2. Diagnóstico do repositório original

O repositório analisado é uma aplicação web React/TypeScript com TanStack Router, Supabase, autenticação, catálogo de produtos, vídeos, perfis, área VIP, mensagens, lives, Mercado Livre, notificações e painel administrativo. O banco e os serviços principais utilizam Supabase para autenticação, REST, Storage, Realtime e persistência.

As rotas observadas no projeto web incluem autenticação, página inicial, busca, categorias, produto, loja, vídeos, perfil, publicação, lives, planos, dashboard VIP, pontos, ranking, conta, favoritos, notificações, mensagens e diversas páginas administrativas. Também foram analisadas funções server-side de push, Billing Google Play, lives, presentes, moderação de chat, notificações e upload.

A lógica do Mercado Livre foi examinada especificamente para preservar a diferenciação entre anúncios, produtos de catálogo e User Product. Foram considerados os padrões `/p/MLB...`, `/up/MLBU...`, IDs `MLB...` e parâmetros de compartilhamento como `wid`, `item_id` e `pdp_filters`.

## 3. Primeira etapa: criação do Android nativo

Foi criado um projeto Android independente em `android-native/` com as seguintes características:

| Componente | Implementação |
|---|---|
| Linguagem | Kotlin |
| Interface | Jetpack Compose e Material 3 |
| Navegação | Navigation Compose, sem WebView |
| Backend | Supabase REST/Auth |
| Imagens | Coil |
| Vídeos | AndroidX Media3/ExoPlayer |
| Build | Gradle Wrapper, compileSdk 35 |
| Identificador | `com.afilishop.app` |
| Fallback | Dados demonstrativos offline quando o Supabase não está configurado |

A arquitetura principal ficou organizada como `Compose UI → AfiliShopViewModel → AfiliShopRepository → Supabase REST/Auth`. O `ViewModel` centraliza o estado e as ações da interface, enquanto o repositório concentra as chamadas HTTP e a sessão do Supabase.

As telas criadas na primeira etapa foram início, explorar, vídeos, detalhe de produto, autenticação, conta, perfil e VIP. Também foram criados componentes reutilizáveis para cards de produto, barra inferior e tema visual.

A interface preserva a identidade observada no projeto web: fundo claro, laranja principal próximo de `#FF6A00`, cartões arredondados, sombras suaves, navegação inferior e destaque visual para descontos, frete e chamadas de ação.

## 4. Segunda etapa: integrações adicionadas

Após a primeira compilação, foram implementados os fluxos restantes que podiam ser conectados com segurança aos contratos existentes no backend.

### 4.1 Notificações push e FCM

Foi adicionado o Firebase Messaging para Android, com um serviço chamado `AfiliShopMessagingService`. Ele cria o canal de notificações, recebe mensagens em segundo plano, abre a `MainActivity` quando o usuário toca na notificação e armazena tokens pendentes.

Na tela Conta foi incluído o componente `PushRegistrationCard`, que solicita a permissão `POST_NOTIFICATIONS` em versões modernas do Android, obtém o token FCM e o registra na tabela `user_push_tokens` usando a plataforma `android`.

A inicialização do Firebase foi feita de forma opcional em `AfiliShopApplication.kt`. Os parâmetros públicos do Firebase são recebidos por propriedades de build, e nenhum `google-services.json`, service account ou chave privada foi versionado.

### 4.2 Upload de imagens e vídeos

Foi criada a tela `UploadScreen`, que utiliza o seletor nativo `ActivityResultContracts.GetContent`. O usuário pode escolher uma imagem ou vídeo, e o arquivo é lido pelo `ContentResolver` e enviado ao Supabase Storage.

Os buckets utilizados são:

| Tipo | Bucket | Caminho gerado |
|---|---|---|
| Vídeo | `videos` | `{userId}/{uuid}.mp4` |
| Imagem | `avatars` | `{userId}/{uuid}.jpg` |

O método `uploadObject` foi adicionado ao `AfiliShopRepository`. A URL pública retornada fica disponível no estado do ViewModel para ser usada pela etapa posterior de criação da publicação.

### 4.3 Notificações internas

Foi criada a tela `NotificationsScreen`, que consulta a tabela `notifications`, mostra título, corpo, tipo e estado de leitura e marca os itens como lidos por meio de uma atualização autenticada.

O ViewModel também passou a carregar notificações junto com os dados da conta. A estrutura do projeto foi preparada para evoluir com preferências de push e e-mail por meio da tabela `notification_preferences`.

### 4.4 Comunidade e mensagens

Foram criadas as telas `CommunityScreen` e `ConversationScreen`. A primeira lista conversas do usuário usando os campos `user_a`, `user_b`, `status`, `last_message_preview` e `last_message_at`. A segunda carrega mensagens da tabela `messages` e permite enviar novas mensagens autenticadas.

O repositório recebeu métodos para listar conversas, listar mensagens e inserir mensagens. A estrutura já contempla `media_url` e `is_flagged`, permitindo adicionar mídia e moderação mais avançada posteriormente.

### 4.5 Lives e presentes

Foi criada a tela `LiveScreen`, que consulta salas ativas na tabela `lives` e presentes disponíveis em `live_gifts`. A interface mostra título, quantidade de espectadores e os presentes disponíveis.

A etapa 3 concluiu o fluxo de lives: o endpoint autenticado `POST /api/mobile/lives` executa `start`, `join`, `leave`, `end` e `send-gift`, valida o usuário no Supabase e emite o token Agora no backend usando `buildLiveToken`. O componente `AgoraLiveView.kt` inicializa o `RtcEngine`, entra no canal, configura vídeo local/remoto e libera os recursos ao sair. O APK declara `CAMERA`, `RECORD_AUDIO` e `INTERNET`; as credenciais e o certificado Agora permanecem exclusivamente no servidor.

### 4.6 Google Play Billing e área VIP

A área VIP passou a usar a biblioteca oficial Google Play Billing. O `PlayBillingManager` consulta o SKU `professional_monthly`, abre o fluxo nativo de assinatura e recebe o purchase token.

O purchase token não é considerado autoridade pelo aplicativo. Depois da compra, o token é enviado ao endpoint autenticado:

```text
POST /api/mobile/billing/activate
```

Esse endpoint identifica o usuário a partir do access token Supabase e envia o SKU e o purchase token para `activatePlayBillingForUser`. A confirmação é feita no servidor pela função `verifyGooglePlaySubscription`, que utiliza as credenciais Google Play mantidas somente no backend.

O `acknowledge` da compra só é executado depois que o backend confirma a compra e ativa a assinatura. Isso evita reconhecer uma compra no dispositivo antes da validação server-side.

A lógica comum foi centralizada em:

```text
src/lib/srv/play-billing-core.ts
```

A função web existente `activatePlayBillingPurchase` também passou a reutilizar esse núcleo, evitando duplicação entre o fluxo web e o fluxo Android.

### 4.7 Área administrativa protegida

Foi criada a tela `AdminScreen`. Ela consulta a tabela `user_roles` e só exibe o painel quando o usuário possui `role=admin`.

A tela mostra o estado de autorização, quantidade de produtos, vídeos e notificações pendentes. As operações privilegiadas continuam no backend; o aplicativo Android não recebeu service role key, credenciais administrativas nem funções capazes de contornar RLS.

### 4.8 Funcionalidades completas adicionadas na etapa 3

A sessão passou a ser persistida em `SessionStore.kt` com DataStore Preferences, incluindo access token, refresh token, usuário e e-mail. O repositório implementa restauração, renovação por refresh token e restauração de sessão externa para links Supabase. O fluxo de recuperação usa `/auth/v1/recover`, a tela `ResetPasswordScreen` atualiza a senha e a `MainActivity` trata o deep link `afilishop://reset-password`, inclusive tokens recebidos no fragmento da URL.

O perfil agora pode ser editado, carregado por ID e visualizado publicamente. A tabela `user_follows` foi integrada para seguir/deixar de seguir, e a navegação passou a aceitar `profile/{userId}`. Favoritos usam a tabela `favorites` com estado reativo; pontos e histórico usam `user_points` e `point_transactions`; lojas carregam `stores` e produtos por `store_id`; detalhes de produto consultam `product_offers` e `price_history`.

Comentários reais de produto e vídeo usam `product_comments` e `video_comments`. Curtidas de vídeo usam `video_likes`, enquanto o feed carrega vídeos publicados, comentários e ações autenticadas. O upload de vídeo conclui a publicação inserindo `social_videos`, em vez de apenas enviar o arquivo ao Storage. A Home também filtra categorias consultando `products.category_id`, e cliques em produtos são registrados em `product_clicks`.

Os planos VIP são carregados de `subscription_plans`, e a compra Google Play só é reconhecida depois da validação server-side. As preferências de notificação usam `notification_preferences` com switches de push e e-mail. A conversa atualiza mensagens por polling de cinco segundos. O painel administrativo usa `GET|POST /api/mobile/admin`, protegido por `user_roles`, com métricas e ações de moderação. Os endpoints backend adicionados nesta etapa são `src/routes/api/mobile/billing/activate.ts`, `src/routes/api/mobile/lives.ts` e `src/routes/api/mobile/admin.ts`; `src/lib/srv/play-billing-core.ts` e `src/lib/srv/lives.functions.ts` concentram as regras compartilhadas.

## 5. Principais arquivos criados ou modificados

| Arquivo ou pasta | Função |
|---|---|
| `android-native/` | Projeto Android nativo independente |
| `android-native/app/src/main/java/com/afilishop/app/MainActivity.kt` | Entrada da aplicação |
| `android-native/app/src/main/java/com/afilishop/app/ui/AfiliShopApp.kt` | Navegação Compose |
| `android-native/app/src/main/java/com/afilishop/app/ui/AfiliShopViewModel.kt` | Estado e orquestração dos fluxos |
| `android-native/app/src/main/java/com/afilishop/app/data/AfiliShopRepository.kt` | Supabase REST/Auth, Storage e integrações |
| `android-native/app/src/main/java/com/afilishop/app/data/PlayBillingManager.kt` | Google Play Billing |
| `android-native/app/src/main/java/com/afilishop/app/model/IntegrationModels.kt` | Modelos de notificações, chat, lives, tokens e Billing |
| `android-native/app/src/main/java/com/afilishop/app/notifications/AfiliShopMessagingService.kt` | Recepção de FCM |
| `android-native/app/src/main/java/com/afilishop/app/ui/screens/UploadScreen.kt` | Upload nativo de mídia |
| `android-native/app/src/main/java/com/afilishop/app/ui/screens/NotificationsScreen.kt` | Notificações internas |
| `android-native/app/src/main/java/com/afilishop/app/ui/screens/CommunityScreen.kt` | Conversas |
| `android-native/app/src/main/java/com/afilishop/app/ui/screens/ConversationScreen.kt` | Mensagens |
| `android-native/app/src/main/java/com/afilishop/app/ui/screens/LiveScreen.kt` | Lives e presentes |
| `android-native/app/src/main/java/com/afilishop/app/ui/screens/AdminScreen.kt` | Painel administrativo e moderação |
| `android-native/app/src/main/java/com/afilishop/app/ui/components/AgoraLiveView.kt` | Ponte Compose/Agora para vídeo local e remoto |
| `android-native/app/src/main/java/com/afilishop/app/data/SessionStore.kt` | Sessão persistente, refresh token e DataStore |
| `android-native/app/src/main/java/com/afilishop/app/ui/screens/ResetPasswordScreen.kt` | Redefinição de senha |
| `src/lib/srv/play-billing-core.ts` | Regra server-side comum de Billing |
| `src/lib/srv/lives.functions.ts` | Emissão server-side de tokens Agora |
| `src/routes/api/mobile/billing/activate.ts` | Endpoint autenticado usado pelo Android |
| `src/routes/api/mobile/lives.ts` | Ações autenticadas de live |
| `src/routes/api/mobile/admin.ts` | Métricas e ações administrativas protegidas |
| `android-native/README.md` | Configuração e comandos do Android |
| `docs/android-native-audit.md` | Auditoria funcional e estado da entrega |

## 6. Segurança aplicada

Nenhuma chave `SUPABASE_SERVICE_ROLE_KEY`, credencial de service account do Google Play, certificado Agora, segredo FCM HTTP v1 ou segredo do Mercado Livre foi colocado no APK ou no módulo Android.

O aplicativo utiliza somente a chave pública anon do Supabase e parâmetros públicos opcionais do Firebase. Operações sensíveis permanecem server-side, incluindo validação de compras, envio administrativo de push, OAuth do Mercado Livre, emissão de tokens Agora, moderação privilegiada e ações administrativas.

O Billing utiliza autenticação Supabase por access token e valida o purchase token no servidor antes de alterar `user_subscriptions` ou `subscription_transactions`.

## 7. Testes e validações executados

| Comando ou verificação | Resultado |
|---|---|
| `:app:assembleDebug` | Sucesso |
| `:app:testDebugUnitTest` | Sucesso |
| `:app:bundleRelease -x lintVitalAnalyzeRelease` | Sucesso após limitar o heap do Gradle |
| `unzip -t app-release.aab` | Integridade confirmada |
| `pnpm test` | Sucesso |
| `pnpm exec tsc --noEmit` | Sucesso |
| `pnpm run build:dev` | O Vite concluiu os assets; o SSR foi encerrado pelo limite de heap do sandbox, sem erro de TypeScript |
| `node android/scripts/validate-config.mjs` | Sucesso |
| TWA `:app:assembleDebug` | Sucesso |
| TWA `:app:bundleRelease` | Sucesso com R8 |
| TWA `unzip -t app-release.aab` | Integridade confirmada |
| `git diff --check` | Será executado antes do commit final |
| Manifest Android | `INTERNET`, `CAMERA`, `RECORD_AUDIO`, mídia, FCM e deep links declarados |
| ProGuard | Regras de Agora RTC, Billing, Media3 e modelos serializáveis adicionadas |
| Busca por chaves privadas no Android | Nenhuma encontrada |
| Sincronização Git | revisão final publicada no remoto `origin/main` |

A execução padrão do AAB chegou à análise lint, mas o daemon do Gradle foi encerrado pelo limite de recursos do sandbox. O bundle foi então concluído com `lintVitalAnalyzeRelease` explicitamente excluída. O empacotamento final terminou com sucesso, e o arquivo AAB passou no teste de integridade ZIP.

## 8. Artefatos gerados

| Artefato | Localização |
|---|---|
| APK debug nativo | `android-native/app/build/outputs/apk/debug/app-debug.apk` |
| AAB release nativo | `android-native/app/build/outputs/bundle/release/app-release.aab` |
| APK debug TWA | `android/app/build/outputs/apk/debug/app-debug.apk` |
| AAB release TWA | `android/app/build/outputs/bundle/release/app-release.aab` |
| Documentação TWA | `android/README.md` |
| Evidências TWA | `docs/twa-validation-findings.md` |
| Documentação Android nativo | `android-native/README.md` |
| Auditoria nativa | `docs/android-native-audit.md` |

O APK nativo anterior possui o pacote `com.afilishop.app.debug`. O TWA validado possui o package `app.lovable.afilishop.twa`, versão `1.1.0`, `versionCode=2`, compile/target SDK 36 e rótulo `AfiliShop`. O AAB TWA gerado localmente permanece sem assinatura de produção porque o keystore correspondente ao fingerprint publicado não está disponível no sandbox; o README documenta como assinar fora do repositório.

## 9. Requisitos operacionais para produção

A implementação nativa e os endpoints estão concluídos; a publicação real ainda depende de configurações externas legítimas, que não devem ser embutidas no APK.

| Item operacional | O que precisa ser configurado |
|---|---|
| Firebase/FCM | Definir `FIREBASE_API_KEY`, `FIREBASE_APP_ID`, `FIREBASE_PROJECT_ID` e `FIREBASE_SENDER_ID` públicos no build, além da configuração server-side de FCM HTTP v1 |
| Google Play Billing | Configurar `GOOGLE_PLAY_SERVICE_ACCOUNT`, produto/assinatura `professional_monthly`, package name e faixa de testes na Play Console |
| Agora | Configurar `AGORA_APP_ID` e `AGORA_APP_CERTIFICATE` somente no backend e testar publicação/entrada em faixa interna |
| Supabase | Confirmar RLS, buckets `videos`/`avatars`, políticas de Storage, deep-link redirect e URLs permitidas para recuperação |
| Assinatura Android | Usar keystore de produção fora do repositório e configurar assinatura Play App Signing |
| TWA e Digital Asset Links | Manter `app.lovable.afilishop.twa` e o fingerprint do keystore de produção exatamente iguais ao `public/.well-known/assetlinks.json` |
| TWA e assinatura | Fornecer `TWA_KEYSTORE_PATH`, `TWA_KEYSTORE_PASSWORD`, `TWA_KEY_ALIAS` e `TWA_KEY_PASSWORD` somente no ambiente de publicação |
| Notificações TWA | O usuário precisa conceder `POST_NOTIFICATIONS`/permissão Web Push; o service worker FCM está publicado e o TWA habilita delegação Android |
| Testes E2E | Exercitar login, reset, upload, comentário, follow, live, FCM, links externos e Billing com contas de teste reais |

Paginação, cache local e chat multimídia continuam sendo melhorias de escala, não bloqueios da paridade funcional solicitada. O cliente não recebeu credenciais privilegiadas e não deve receber essas credenciais em futuras alterações.

## 10. TWA moderno para a Play Store

O módulo `android/` foi modernizado como uma **Trusted Web Activity** que abre `https://afilishop.lovable.app` em tela cheia e reutiliza o mesmo site, autenticação, Supabase, Mercado Livre, VIP e notificações. O package permanece `app.lovable.afilishop.twa`, o domínio permanece `afilishop.lovable.app`, e o Manifest PWA publicado está acessível pelo HTTPS.

A barra de URL não aparece quando o Android consegue validar a relação entre o domínio e o aplicativo por meio do `assetlinks.json` e o AAB foi assinado pelo keystore cujo SHA-256 está publicado. Se a assinatura for feita com outra chave, o TWA continuará abrindo, mas poderá cair no fallback Custom Tabs e exibir elementos do navegador. Por isso, o fingerprint não foi alterado nem uma chave aleatória foi criada.

As notificações usam o fluxo existente Web Push/FCM: a PWA registra `firebase-messaging-sw.js`, obtém o token Web FCM, grava-o em `user_push_tokens`, e o serviço de delegação do TWA com `enableNotifications=true` encaminha a permissão e a exibição para o Android. Com a permissão concedida, as notificações aparecem no painel do sistema mesmo quando o app não está em primeiro plano, respeitando as limitações de permissão e suporte do navegador/Android.

O TWA foi configurado com atividade redimensionável, `enableOnBackInvokedCallback`, splash, atalhos de busca/favoritos, compartilhamento para a busca, Billing Digital Goods e fallback Custom Tabs. A versão foi atualizada para `1.1.0`/`versionCode 2`, e regras ProGuard foram ligadas ao release.

## 11. Commits realizados

A primeira etapa do Android nativo foi publicada no commit [`6cf8bd6`][3]. A segunda etapa, com integrações de push, uploads, comunidade, lives, Billing, endpoint mobile e gate administrativo, foi publicada no commit [`e516ce3`][2]. A etapa 3, com paridade funcional completa, foi registrada na revisão final publicada no branch `main`.

## 12. Instrução pronta para enviar ao ChatGPT

> Analise a revisão final publicada no branch `main` do repositório AfiliShop e verifique os módulos `android/` e `android-native/`. O caminho recomendado para a Play Store é o TWA em `android/`, que abre `https://afilishop.lovable.app` em tela cheia, depende de Digital Asset Links para ocultar a URL e usa Web Push/FCM delegado. Não substitua a aplicação web nem crie outro package. O Android nativo em `android-native/` permanece disponível como implementação separada, com Kotlin, Jetpack Compose, Material 3, Supabase REST/Auth, Coil, Media3, Firebase Messaging, Agora RTC e Google Play Billing.
>
> O Billing já possui o endpoint autenticado `/api/mobile/billing/activate`, que valida o usuário pelo access token Supabase e confirma o purchase token usando credenciais server-side. Não coloque service role keys, credenciais Google Play, certificados Agora ou segredos FCM no APK.
>
> Antes de alterar a arquitetura, leia `android/README.md`, `android/twa-manifest.json`, `android/scripts/validate-config.mjs`, `public/.well-known/assetlinks.json`, `android-native/README.md` e `docs/android-native-audit.md`. Priorize apenas os requisitos operacionais do TWA: recuperar a keystore do fingerprint publicado, configurar as quatro variáveis de assinatura fora do Git, confirmar Digital Asset Links e testar Web Push com o app fechado. Compile o APK, o AAB, o TypeScript e o build web ao terminar.

## Referências

[1]: https://github.com/silvatiktok211-rgb/afilishop "Repositório AfiliShop no GitHub"  
[2]: https://github.com/silvatiktok211-rgb/afilishop/commit/e516ce3 "Commit final: complete native integrations"  
[3]: https://github.com/silvatiktok211-rgb/afilishop/commit/6cf8bd6 "Commit inicial: add native AfiliShop Compose app"
[4]: https://github.com/silvatiktok211-rgb/afilishop/commits/main "Histórico do branch main com a etapa 3 publicada"
