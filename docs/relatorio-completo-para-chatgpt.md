# Relatório completo do trabalho realizado no AfiliShop

**Documento preparado para continuidade em outra conversa do ChatGPT**  
**Projeto:** AfiliShop  
**Repositório:** [silvatiktok211-rgb/afilishop][1]  
**Branch:** `main`  
**Commit mais recente:** [`e516ce3`][2]  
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

O backend original já possui funções para iniciar, entrar, sair e encerrar lives, além de listar presentes e enviar presentes. A tela Android foi preparada para a próxima integração do cliente Agora, mas o ingresso efetivo em um canal ainda depende da emissão segura de token Agora no servidor.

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
| `android-native/app/src/main/java/com/afilishop/app/ui/screens/AdminScreen.kt` | Gate administrativo |
| `src/lib/srv/play-billing-core.ts` | Regra server-side comum de Billing |
| `src/routes/api/mobile/billing/activate.ts` | Endpoint autenticado usado pelo Android |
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
| `:app:bundleRelease -x lintVitalAnalyzeRelease` | Sucesso |
| `unzip -t app-release.aab` | Integridade confirmada |
| `pnpm test` | Sucesso |
| `pnpm exec tsc --noEmit` | Sucesso |
| `pnpm run build:dev` | Sucesso |
| `git diff --check` | Sem problemas de whitespace |
| Busca por chaves privadas no Android | Nenhuma encontrada |
| Sincronização Git | `main` local e remoto no commit `e516ce3` |

A execução padrão do AAB chegou à análise lint, mas o daemon do Gradle foi encerrado pelo limite de recursos do sandbox. O bundle foi então concluído com `lintVitalAnalyzeRelease` explicitamente excluída. O empacotamento final terminou com sucesso, e o arquivo AAB passou no teste de integridade ZIP.

## 8. Artefatos gerados

| Artefato | Localização |
|---|---|
| APK debug | `android-native/app/build/outputs/apk/debug/app-debug.apk` |
| AAB release | `android-native/app/build/outputs/bundle/release/app-release.aab` |
| Documentação Android | `android-native/README.md` |
| Auditoria | `docs/android-native-audit.md` |

O APK validado possui o pacote `com.afilishop.app.debug`, versão `1.0.0-debug`, `versionCode=1`, compilação com SDK 35 e rótulo `AfiliShop`.

## 9. O que ainda falta para uma versão de produção completa

A base nativa está implementada e compilável, mas algumas integrações dependem de credenciais, endpoints ou serviços externos que não devem ser inventados no cliente.

| Pendência | Motivo | Próximo passo |
|---|---|---|
| Configuração Firebase | O APK precisa dos parâmetros públicos do projeto real | Definir `FIREBASE_API_KEY`, `FIREBASE_APP_ID`, `FIREBASE_PROJECT_ID` e `FIREBASE_SENDER_ID` no build |
| Validação real do Billing | Exige conta de teste e service account Google Play | Configurar `GOOGLE_PLAY_SERVICE_ACCOUNT` no backend e testar em faixa interna |
| Entrada em lives | Exige token e configuração Agora | Criar endpoint autenticado de token Agora e integrar o SDK de vídeo |
| Publicação completa | O upload está implementado, mas a inserção final da publicação ainda precisa de endpoint/tabela confirmados | Adicionar fluxo de criação de `social_videos` e metadados |
| Sessão persistente | A sessão base está em memória | Adicionar DataStore e refresh token seguro |
| Cache e paginação | A primeira entrega usa consultas limitadas | Adicionar paginação por cursor e cache local |
| Chat multimídia | O chat textual está implementado | Conectar upload ao bucket `chat-media` e usar URL assinada |
| Administração completa | O gate está implementado, mas não todas as operações | Expor telas e funções server-side específicas, sempre protegidas |
| Recuperação de senha | O login e cadastro estão prontos | Adicionar fluxo nativo para recuperação e redefinição |

## 10. Commits realizados

A primeira etapa do Android nativo foi publicada no commit [`6cf8bd6`][3]. A segunda etapa, com integrações de push, uploads, comunidade, lives, Billing, endpoint mobile e gate administrativo, foi publicada no commit [`e516ce3`][2].

## 11. Instrução pronta para enviar ao ChatGPT

> Analise o repositório AfiliShop no commit `e516ce3` e continue a implementação a partir da pasta `android-native/`. Não substitua a aplicação web nem a pasta TWA existente. O projeto Android já usa Kotlin, Jetpack Compose, Material 3, Supabase REST/Auth, Coil, Media3, Firebase Messaging opcional e Google Play Billing. Já existem telas de início, explorar, vídeos, produto, login, conta, perfil, VIP, notificações, comunidade, conversa, lives, uploads e administração protegida por `user_roles`.
>
> O Billing já possui o endpoint autenticado `/api/mobile/billing/activate`, que valida o usuário pelo access token Supabase e confirma o purchase token usando credenciais server-side. Não coloque service role keys, credenciais Google Play, certificados Agora ou segredos FCM no APK.
>
> Antes de alterar a arquitetura, leia `android-native/README.md`, `docs/android-native-audit.md`, `AfiliShopRepository.kt`, `AfiliShopViewModel.kt`, `PlayBillingManager.kt` e `src/lib/srv/play-billing-core.ts`. Priorize agora as pendências de produção: configuração Firebase, sessão persistente, publicação final após upload, token Agora para lives, chat multimídia, recuperação de senha, paginação/cache e telas administrativas completas. Compile e teste o APK, o AAB, o TypeScript e o build web ao terminar.

## Referências

[1]: https://github.com/silvatiktok211-rgb/afilishop "Repositório AfiliShop no GitHub"  
[2]: https://github.com/silvatiktok211-rgb/afilishop/commit/e516ce3 "Commit final: complete native integrations"  
[3]: https://github.com/silvatiktok211-rgb/afilishop/commit/6cf8bd6 "Commit inicial: add native AfiliShop Compose app"
