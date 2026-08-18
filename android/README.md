# AfiliShop para Android

Este diretório contém o aplicativo Android da AfiliShop como **Trusted Web Activity (TWA)**. Ele abre a PWA publicada em `https://afilishop.lovable.app` em tela cheia e reutiliza o mesmo login, Supabase, usuários, produtos, vídeos, área VIP e links de afiliado.

## Identidade preservada

- Package ID: `app.lovable.afilishop.twa`
- Domínio: `afilishop.lovable.app`
- Versão de publicação: `1.1.0` (`versionCode 2`)
- SHA-256 esperado: `70:2C:2B:51:B9:48:05:23:1F:31:BF:27:A2:09:18:32:2A:A6:92:BD:B7:2C:AD:8D:0D:F4:AB:37:95:36:40:20`
- Arquivo da chave esperado fora do repositório: `../.android-secrets/afilishop-release.keystore`
- Alias registrado no projeto: `android`

Não crie uma chave aleatória nem altere o fingerprint sem antes confirmar se o app já foi publicado. Uma chave diferente quebra a validação TWA e pode impedir atualizações de uma versão existente. Nunca envie keystore, senha ou token para o GitHub ou para o chat.

## Recursos habilitados

- PWA em tela cheia com App Links verificados
- Splash screen e ícones da AfiliShop
- Notificações delegadas para o Android, usando Web Push/FCM e o service worker da PWA
- Compartilhamento de texto/link para a busca
- Atalhos de Busca e Favoritos
- Google Play Billing para os planos VIP
- Orientação vertical
- Compatibilidade a partir do Android 6 (`minSdk 23`), exigida pelo Google Play Billing

## Validação

Na raiz do repositório:

```bash
node android/scripts/validate-config.mjs
```

O validador confere package ID, domínio, URLs de produção, notificações, Play Billing e correspondência com `public/.well-known/assetlinks.json`.

## Build de teste

Requisitos: JDK 17 e Android SDK Platform 36, com Build Tools 35.0.0.

Se o SDK não estiver configurado globalmente, defina `ANDROID_HOME`/`ANDROID_SDK_ROOT` ou crie `android/local.properties` com `sdk.dir`.

```bash
cd android
./gradlew --no-daemon assembleDebug
```

APK gerado: `android/app/build/outputs/apk/debug/app-debug.apk`.

O workflow `Android TWA` também compila e disponibiliza o APK de teste como artefato do GitHub Actions.

## Build de publicação

Antes de gerar um AAB de produção:

1. Recupere a keystore que corresponde ao SHA-256 registrado acima.
2. Confira o fingerprint com `keytool -list -v` sem revelar a senha.
3. Configure os produtos `empreendedor_monthly`, `profissional_monthly` e `dominante_monthly` no Google Play Console.
4. Aumente `appVersionCode`/`versionCode` a cada publicação.
5. Exporte a assinatura somente no ambiente de build, sem guardar credenciais no repositório:

```bash
export TWA_KEYSTORE_PATH=/caminho/afilishop-release.keystore
export TWA_KEYSTORE_PASSWORD='senha-fora-do-git'
export TWA_KEY_ALIAS=android
export TWA_KEY_PASSWORD='senha-fora-do-git'
cd android
./gradlew --no-daemon --max-workers=1 :app:bundleRelease
```

6. O TWA só ficará sem barra de URL quando o AAB for assinado pela chave cujo fingerprint está publicado em `https://afilishop.lovable.app/.well-known/assetlinks.json`.
7. Teste login, notificações com o app fechado, vídeos, importação do Mercado Livre, links afiliados e compra VIP em uma faixa de testes da Play Store.

## Atualizações futuras

As telas e regras continuam sendo atualizadas pela aplicação web. O TWA abre o domínio verificado em tela cheia e não duplica a lógica do site. Uma nova versão Android só é necessária quando mudarem permissões nativas, package ID, Play Billing, ícones nativos, versão mínima, assinatura ou configuração da TWA. As notificações dependem de o usuário conceder a permissão no site e de o FCM Web Push estar configurado; quando concedidas, aparecem no painel de notificações do Android pelo service worker delegado.
