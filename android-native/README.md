# AfiliShop Android nativo

Esta pasta contém uma implementação Android independente do AfiliShop em **Kotlin + Jetpack Compose + Material 3**. A pasta `android/` original foi preservada como o projeto TWA existente; ela não é usada pelo novo aplicativo.

## Arquitetura

O app segue o fluxo `Compose UI → AfiliShopViewModel → AfiliShopRepository → Supabase REST/Auth`. A camada de dados usa os mesmos recursos do projeto web: tabelas `products`, `categories`, `banners`, `social_videos`, `notifications`, `user_push_tokens`, `conversations`, `messages`, `lives`, `live_gifts`, `user_subscriptions` e `user_roles`, além dos endpoints de autenticação do Supabase. Quando as propriedades do Supabase não estão configuradas, o aplicativo inicia em modo demonstrativo offline, com dados locais de exemplo, sem inserir chaves no código.

A reprodução vertical usa Media3/ExoPlayer e libera cada player ao sair da composição. As imagens são carregadas com Coil. A navegação é nativa, sem WebView, TWA ou navegador embutido.

## Configuração local

Defina as propriedades fora do repositório, em `~/.gradle/gradle.properties` ou no comando de build:

```properties
SUPABASE_URL=https://SEU_PROJETO.supabase.co
SUPABASE_ANON_KEY=SUA_CHAVE_ANON_PUBLICA
API_BASE_URL=https://afilishop.lovable.app
FIREBASE_API_KEY=chave_publica_do_projeto
FIREBASE_APP_ID=1:000000000000:android:0000000000000000
FIREBASE_PROJECT_ID=seu-projeto-firebase
FIREBASE_SENDER_ID=000000000000
```

A chave `SUPABASE_ANON_KEY` e os parâmetros públicos do Firebase são destinados ao cliente, mas chaves de serviço, credenciais administrativas e segredos do Mercado Livre nunca devem ser colocados no APK. As funções privilegiadas continuam no backend web/Supabase. O Firebase precisa estar configurado com esses campos para FCM; sem eles, o app permanece compilável e o restante da aplicação funciona normalmente.

## Compilação

A partir desta pasta:

```bash
./gradlew assembleDebug
./gradlew bundleRelease
./gradlew testDebugUnitTest
```

O APK de debug será gerado em `app/build/outputs/apk/debug/` e o AAB de release em `app/build/outputs/bundle/release/`. Para publicação, configure assinatura no ambiente de CI ou no Gradle; nenhum keystore é armazenado neste repositório.

## Funcionalidades nativas incluídas nesta entrega

A implementação contém a navegação inferior com Início, Explorar, Vídeos, VIP e Conta; carregamento de produtos, categorias e banners do Supabase; busca por título; detalhe de produto; autenticação por e-mail; cadastro; perfil; área VIP; compartilhamento e abertura de ofertas; reconhecimento dos formatos de URL `MLB`, `/p/MLB...`, `/up/MLBU...`, `wid`, `item_id` e `pdp_filters`; e feed vertical com reprodução automática, repetição, controle do player e liberação de memória.

A segunda etapa adiciona FCM Android com permissão `POST_NOTIFICATIONS` e registro em `user_push_tokens`, seletor nativo de imagens e vídeos com upload para os buckets `avatars` e `videos`, notificações e preferências, comunidade e mensagens, lista de lives e presentes, gate administrativo por `user_roles` e Google Play Billing com SKU, purchase token e validação server-side. O endpoint `/api/mobile/billing/activate` confirma o usuário pelo access token e delega a verificação do purchase token à Android Publisher API no servidor; o APK nunca recebe credenciais Google Play.

## Próximas integrações recomendadas

Para produção, falta configurar o projeto Firebase público no ambiente de build, persistir e renovar a sessão Supabase com DataStore, confirmar os RLS de `user_push_tokens`, publicar o backend web com `GOOGLE_PLAY_SERVICE_ACCOUNT`, adicionar paginação por cursor e cache offline, conectar o token Agora à tela de live e completar as ações administrativas específicas. Essas extensões podem ser adicionadas sem alterar a arquitetura base.
