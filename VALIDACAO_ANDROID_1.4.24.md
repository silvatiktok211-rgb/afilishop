# AfiliShop Android 1.4.24 — versão avançada

Data: 2 de outubro de 2026.

## Base preservada

A fonte utilizada é a versão nativa 1.4.23, commit `52a461412e27c88547c498331848f03b044be605`, da branch `fix/last-good-plus-r2-minimal-2026-09-25`. A `main` continha o Android 1.4.11. A base avançada inclui perfil, carteira, central de criador, configurações, splash e cores por rota. O novo APK incrementa a versão para 1.4.24, código 35.

O splash, os temas, a logo e as telas de perfil, carteira e central de criador foram preservados. A única correção visual de código foi remover uma importação inválida na tela de impulsionamento, sem modificar sua composição.

## Backend e causas encontradas

- O site e o novo APK usam o projeto original `mdfmqslxlpwjczleyfjn`, em `https://mdfmqslxlpwjczleyfjn.supabase.co`.
- `API_BASE_URL` continua `https://afilishop.lovable.app`.
- A chave pública do APK foi comparada com a configuração existente do site. `SUPABASE_ANON_KEY` e `SUPABASE_PUBLISHABLE_KEY` recebem a mesma chave pública. O valor não é exibido neste relatório.
- A URL, a chave pública e a URL base foram verificadas no `BuildConfig` gerado e nos arquivos DEX do APK.
- A versão avançada tinha uma importação de `weight` inválida em `VideoBoostReferenceScreen.kt`. A compilação anterior do GitHub também registrava exatamente esse erro.
- Diversas leituras convertiam falhas em listas vazias ou valores nulos. O cache preservava conteúdo, mas descartava a causa da falha, e a interface ignorava o erro de carregamento.
- As leituras autenticadas não renovavam o token ao receber HTTP 401. Favoritos tinham um cliente separado, sem coordenação com a sessão principal.
- O build agora ignora parâmetros públicos vazios e aceita os nomes das variáveis públicas utilizados pelo site. Configuração ausente, backend divergente ou chave administrativa impedem a compilação.

Nenhum APK anterior instalado no celular foi disponibilizado nesta análise. A comparação de versões foi feita entre fontes do repositório; os valores efetivamente empacotados foram verificados no APK novo.

## Correções

As leituras públicas continuam independentes de tokens de usuário vencidos. Leituras privadas renovam a sessão e repetem uma requisição uma vez após HTTP 401, com coordenação para evitar rotação simultânea do refresh token. Favoritos usam o mesmo repositório autenticado do aplicativo.

Falhas de catálogo, vídeos, perfil, favoritos e carteira preservam o conteúdo já disponível e apresentam mensagem de erro. Favoritos oferecem nova tentativa. O fallback do esquema antigo de vídeos acontece somente quando a resposta indica incompatibilidade de esquema. Falhas de rede ou autenticação não são tratadas como mudança de esquema.

As mensagens distinguem autenticação, permissão/RLS, incompatibilidade de consulta, indisponibilidade e conexão, sem exibir respostas com registros ou credenciais. Uma resposta HTTP 200 com lista vazia representa o resultado permitido para aquela consulta; ela não permite provar, sozinha, que a tabela inteira está vazia ou que uma política RLS ocultou registros.

Não foram executadas migrações, alterações de tabelas ou políticas, nem exclusões de dados. A integração de armazenamento R2 existente foi preservada.

## Arquivos modificados

Todos os caminhos abaixo são relativos ao repositório:

- `android-native/source/app/build.gradle`
- `android-native/source/app/src/main/java/com/afilishop/app/data/AfiliShopRepository.kt`
- `android-native/source/app/src/main/java/com/afilishop/app/data/BackendFailure.kt` (novo)
- `android-native/source/app/src/main/java/com/afilishop/app/data/SessionRefreshCoordinator.kt` (novo)
- `android-native/source/app/src/main/java/com/afilishop/app/data/FavoriteProductsRepository.kt`
- `android-native/source/app/src/main/java/com/afilishop/app/data/cache/PublicContentCache.kt`
- `android-native/source/app/src/main/java/com/afilishop/app/ui/AfiliShopViewModel.kt`
- `android-native/source/app/src/main/java/com/afilishop/app/ui/AfiliShopApp.kt`
- `android-native/source/app/src/main/java/com/afilishop/app/ui/screens/FavoritesScreen.kt`
- `android-native/source/app/src/main/java/com/afilishop/app/ui/screens/VideoBoostReferenceScreen.kt`
- `android-native/source/app/src/test/java/com/afilishop/app/data/BackendFailureTest.kt` (novo)
- `android-native/source/app/src/test/java/com/afilishop/app/data/SessionRefreshCoordinatorTest.kt` (novo)
- `codemagic.yaml`
- Este relatório.

## Testes e verificações

- `:app:testPreviewUnitTest`, `:app:assemblePreview` e `:app:lintPreview`: compilação concluída com sucesso.
- 16 suítes, 74 testes contabilizados: 73 passaram, um teste do snapshot foi ignorado pela condição já existente. Nenhuma falha ou erro.
- Testes novos: classificação segura das falhas, preservação do cancelamento, 12 requisições concorrentes com uma única renovação de sessão, repetição após HTTP 401 com token renovado, ausência de renovação em HTTP 403/503 e preservação da sessão quando a renovação falha.
- Lint: zero erros e 85 avisos, principalmente de código já existente.
- Leituras reais e somente de consulta no backend original: produtos HTTP 200/314 registros; categorias HTTP 200/26; banners ativos HTTP 200/1; vídeos ativos HTTP 200/8; perfis públicos HTTP 200/23. Configurações públicas de autenticação responderam HTTP 200.
- APK contém as telas de perfil, carteira e central de criador, além das arquiteturas `arm64-v8a` e `armeabi-v7a`.
- Assinatura verificada com `apksigner`: válida, esquema APK v2.

## APK e limites da validação

- Arquivo: `AfiliShop-1.4.24-avancado.apk`.
- Pacote de teste: `com.afilishop.app.debug`.
- Versão: `1.4.24-preview`; código: `35`.
- Android mínimo: 8.0/API 26; target: API 36.
- Tamanho: 93.272.908 bytes.
- SHA-256: `7d356ad4aef02621a34ac5e3ee663c04530d3eabf390b6d907ac54427ca009ee`.

Este APK foi assinado com a chave de teste local. A compatibilidade de atualização com a assinatura do APK atualmente instalado não foi verificada. Não desinstale o aplicativo anterior sem avaliar essa compatibilidade, pois a desinstalação remove os dados locais da sessão.

Não houve execução em aparelho ou emulador. Login, cadastro, OAuth e dados privados da conta não foram exercitados com credenciais reais. A renovação de sessão foi testada com respostas simuladas; as consultas públicas foram verificadas diretamente no backend. A verificação visual das transições em um aparelho continua pendente.
