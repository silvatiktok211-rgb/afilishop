# Diagnóstico: loop no Google Auth do app Android

Nenhum arquivo foi alterado. Abaixo o diagnóstico e o menor patch proposto.

## 1. O que está causando o loop

A causa principal não é o site reiniciar o OAuth — é o **retorno ao app falhar**, e o Custom Tab voltar no histórico (a página anterior é o seletor de contas do Google).

Evidências no código atual:

- `public/.well-known/assetlinks.json` declara **apenas** `app.lovable.afilishop.twa` (impressão digital do TWA antigo). O app nativo é `com.afilishop.app`. Como o App Link **não está verificado** para esse pacote, o `intent-filter android:autoVerify="true"` de `https://afilishop.lovable.app/mobile-oauth-callback.html` (AndroidManifest, linhas ~64-71) nunca abre o app: o link continua sendo tratado pelo navegador.
- Por isso `public/mobile-oauth-callback.html` cai no caminho `window.location.replace(intentUrl)` (linhas 76-80). Um `intent://` disparado **sem gesto do usuário dentro de um Custom Tab** é bloqueado pelo Chrome. A navegação falha, a página já apagou a própria URL com `history.replaceState` (linha 34) e o Custom Tab retorna à entrada anterior do histórico = tela de contas do Google. Visualmente: "Concluindo seu login…" aparece por um instante e volta ao seletor. O botão manual existe, mas só é revelado depois — e o retorno acontece antes.
- Caminho secundário, se o broker devolver os tokens sem preservar a query (`oauth_state`/`app_package`): a página cai no bloco de linha 42-45 ou marca `error=google_login_not_completed` (linhas 63-66) e o app recebe erro, reabrindo o login — segundo vetor do mesmo loop.
- `src/components/Layout.tsx` (efeito das linhas 85-137) e `src/routes/login.tsx` (efeito das linhas 113-160) mantêm uma **segunda ponte** legada, que usa `localStorage` + espera de sessão + `location.replace` para o mesmo callback. Com a página `mobile-oauth-start.html` já em uso, há duas rotas concorrentes para o mesmo `oauth_state`; a versão publicada usa `redirect_uri=/` e depende desse efeito, que reenvia o navegador ao callback e pode disparar o intent bloqueado de novo.

## 2. Fluxo oficialmente suportado

O SDK `@lovable.dev/cloud-auth-js` (v1.1.2, já instalado) mostra o contrato do broker:

- Endpoint: `/~oauth/initiate` → 302 para `https://oauth.lovable.app/initiate?...&project_id=...` (confirmado por requisição real).
- Parâmetros aceitos: `provider`, `redirect_uri`, `state`, `response_mode` (opcional) e extras como `prompt`.
- Sem `response_mode=web_message` (caso do app: navegação de página inteira), o broker **redireciona de volta para o `redirect_uri`** entregando `access_token`, `refresh_token`, `state` e, em falha, `error`/`error_description`.
- `redirect_uri` **customizado é suportado**, inclusive esquema próprio: o padrão do próprio SDK para app móvel é `lovable://oauth-callback`. Ou seja, `afilishop://oauth-callback` é um formato válido de retorno.
- Com esses tokens, o app usa o mesmo banco/sessão chamando `setSession` no cliente Supabase (é o que `restoreExternalSession` já faz no `AfiliShopRepository`).

## 3. Menor patch proposto

Site (2 arquivos):

1. `public/mobile-oauth-start.html`: usar `redirect_uri = afilishop://oauth-callback` (mantendo `state`, e `app_package` embutido no state ou no próprio deep link), eliminando a dependência de App Link verificado. O Chrome abre esquema desconhecido diretamente pelo intent-filter já existente (`afilishop://oauth-callback`), fechando o Custom Tab.
2. `public/mobile-oauth-callback.html`: manter apenas como **fallback**, sem `location.replace` automático — mostrar de imediato o botão "Voltar para o aplicativo" (gesto do usuário permite o `intent://`) e não apagar o histórico antes de ter para onde ir.
3. Opcional, mas recomendado: desativar a ponte legada em `src/components/Layout.tsx` e `src/routes/login.tsx` para não existirem dois caminhos para o mesmo `oauth_state`.

Android (2 arquivos):

4. `OAuthDeepLink.managedGoogleUrl`: montar `redirect_uri=afilishop://oauth-callback?oauth_state=...&app_package=...` em vez do HTTPS, mantendo a validação de `state` e pacote.
5. `public/.well-known/assetlinks.json`: acrescentar a entrada de `com.afilishop.app` com a SHA-256 do certificado de assinatura real do APK — necessário se quisermos manter também o retorno HTTPS como plano B.

Resultado: o usuário vê somente a tela do Google e uma ponte neutra momentânea; o app volta ao primeiro plano já logado, usando o mesmo Google gerenciado e a mesma sessão/banco do projeto — sem exibir o site.

Preciso da SHA-256 do certificado de assinatura do APK `com.afilishop.app` caso queira também o item 5.
