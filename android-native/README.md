# AfiliShop Android nativo

Esta pasta é a **única implementação Android oficial** da AfiliShop: Kotlin + Jetpack Compose + Material 3. Ela é nativa, sem WebView ou TWA. O site/PWA continua na raiz do repositório; o antigo projeto `android/` foi removido para impedir novos APKs incorretos.

## Distribuição canônica

- **Site/PWA:** código web na raiz do repositório.
- **Android:** somente `android-native/`, compilado como APK universal completo.
- **APK nativo completo verificado:** [baixar pelo Google Drive](https://drive.google.com/uc?id=1YjGE07fXMaY3ZKVXk_qWJf58F1t9Fw8q&export=download).
- **Tamanho:** `284999512` bytes.
- **SHA-256:** `d1107e95b4753ceae913a35e85d473b328bf59688d084401cb1761303b90310b`.
- **Pacote:** `com.afilishop.app.debug` (`1.0.0-debug`).

O APK acima é a referência de recuperação funcional. Builds reduzidos por ABI e o antigo TWA não são distribuições oficiais. A limpeza de projetos Android não executa migrations, não apaga tabelas e não altera produtos, usuários, vídeos ou demais dados do Supabase.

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

## Login Google e motion nativo

O login Google usa o provedor gerenciado do Lovable Cloud, já habilitado para o site, dentro de uma Custom Tab segura. O retorno aceita primeiro o App Link HTTPS verificado `https://afilishop.lovable.app/mobile-oauth-callback.html` e mantém `afilishop://oauth-callback` como fallback. Cada tentativa usa um `state` criptograficamente aleatório, validado em tempo constante e consumido uma única vez antes de restaurar a sessão Supabase.

A interface Compose usa transições curtas com easing de desaceleração, springs amortecidas, resposta tátil por escala e o reveal de 30 dp com glow da marca. O motion é aplicado à navegação global, autenticação, splash, barra inferior e cards de produto, respeitando a escala de animação configurada no Android.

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
