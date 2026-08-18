# AfiliShop Android nativo

Esta pasta contém uma implementação Android independente do AfiliShop em **Kotlin + Jetpack Compose + Material 3**. A pasta `android/` original foi preservada como o projeto TWA existente; ela não é usada pelo novo aplicativo.

## Arquitetura

O app segue o fluxo `Compose UI → AfiliShopViewModel → AfiliShopRepository → Supabase REST/Auth`. A camada de dados está preparada para usar os mesmos recursos públicos do projeto web: tabelas `products`, `categories`, `banners` e `social_videos`, além dos endpoints de autenticação do Supabase. Quando as propriedades do Supabase não estão configuradas, o aplicativo inicia em modo demonstrativo offline, com dados locais de exemplo, sem inserir chaves no código.

A reprodução vertical usa Media3/ExoPlayer e libera cada player ao sair da composição. As imagens são carregadas com Coil. A navegação é nativa, sem WebView, TWA ou navegador embutido.

## Configuração local

Defina as propriedades fora do repositório, em `~/.gradle/gradle.properties` ou no comando de build:

```properties
SUPABASE_URL=https://SEU_PROJETO.supabase.co
SUPABASE_ANON_KEY=SUA_CHAVE_ANON_PUBLICA
API_BASE_URL=https://afilishop.lovable.app
```

A chave `SUPABASE_ANON_KEY` é uma chave pública destinada ao cliente, mas chaves de serviço, credenciais administrativas e segredos do Mercado Livre nunca devem ser colocados no APK. As funções privilegiadas continuam no backend web/Supabase.

## Compilação

A partir desta pasta:

```bash
./gradlew assembleDebug
./gradlew bundleRelease
```

O APK de debug será gerado em `app/build/outputs/apk/debug/` e o AAB de release em `app/build/outputs/bundle/release/`. Para publicação, configure assinatura no ambiente de CI ou no Gradle; nenhum keystore é armazenado neste repositório.

## Funcionalidades nativas incluídas nesta primeira versão

A implementação já contém a navegação inferior com Início, Explorar, Vídeos, VIP e Conta; carregamento de produtos, categorias e banners do Supabase; busca por título; detalhe do produto; autenticação por e-mail e senha; cadastro; perfil; área VIP; compartilhamento e abertura de links de oferta; reconhecimento local dos formatos de URL `MLB`, `/p/MLB...`, `/up/MLBU...`, `wid`, `item_id` e `pdp_filters`; e feed vertical com reprodução automática, repetição, controle do player e liberação de memória.

As funções que dependem de credenciais ou regras privilegiadas — Mercado Livre OAuth, publicação administrativa, FCM HTTP v1, Google Play Billing e métricas protegidas — permanecem no backend existente e devem ser expostas por endpoints autenticados antes de serem chamadas pelo cliente Android. Isso evita mover segredos para o dispositivo.

## Próximas integrações recomendadas

A próxima etapa deve adicionar persistência de sessão com DataStore, refresh token, cliente de Storage para uploads de imagens e vídeos, FCM para notificações push, Google Play Billing para planos VIP, paginação por cursor, cache offline e telas administrativas protegidas por papel. Essas extensões podem ser adicionadas sem alterar a arquitetura base.
