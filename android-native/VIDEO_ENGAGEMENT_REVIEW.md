Validação das correções de vídeo — AfiliShop Android

Código analisado a partir de `main` em `1c6c002829e493875c8ed4896ab975314970ec99`. Correções de código em `f4adf017425fdd01d7da5f7d4fce04d437abf383`, integradas à `main` em `902c64eca7f7b0a6557172ebc208fe90af932986`. Versão: 1.4.9, versionCode 20.

1. Arquivos alterados

- `.github/workflows/android-engagement-validation.yml`
- `.github/workflows/android-native-evolved.yml` (identificadores da versão)
- `.github/workflows/video-engagement-regression.yml`
- `android-native/source/app/build.gradle`
- `android-native/source/app/src/main/java/com/afilishop/app/data/AfiliShopRepository.kt`
- `android-native/source/app/src/main/java/com/afilishop/app/data/VideoEventRequest.kt`
- `android-native/source/app/src/main/java/com/afilishop/app/data/VideoFeedRepository.kt`
- `android-native/source/app/src/main/java/com/afilishop/app/ui/AfiliShopViewModel.kt`
- `android-native/source/app/src/main/java/com/afilishop/app/ui/VideoInteractionTracker.kt`
- `android-native/source/app/src/main/java/com/afilishop/app/ui/screens/FavoritesScreen.kt`
- `android-native/source/app/src/main/java/com/afilishop/app/ui/screens/VideosScreen.kt`
- `android-native/source/app/src/test/java/com/afilishop/app/data/VideoEventRequestTest.kt`
- `android-native/source/app/src/test/java/com/afilishop/app/ui/VideoInteractionStateTest.kt`
- `android-native/source/app/src/test/java/com/afilishop/app/ui/VideoInteractionTrackerTest.kt`
- `supabase/migrations/20260909160000_serialize_video_engagement_counts.sql`
- `supabase/tests/video_engagement_concurrency.py`
- `android-native/VIDEO_ENGAGEMENT_REVIEW.md`
- `android-native/review-publishing-version.patch` (registro do diff aplicado)

2. Resumo técnico

O ViewModel reutiliza o repositório existente e passa a ordenar leituras e gravações por sessão e por vídeo. Leituras iniciadas antes ou durante uma gravação não podem desfazer o estado otimista. A reconciliação dos contadores espera todas as gravações do vídeo terminarem. O estado capturado antes de remover um vídeo salvo é preservado para restaurar o item em caso de erro.

As ações recebem os dados do vídeo exibido, inclusive quando ele não faz parte da lista inicial do ViewModel. A busca dos salvos usa paginação e consultas em lotes, e links do perfil/salvos podem buscar diretamente um vídeo que não está entre os mais recentes. Exceções de transporte nos eventos de visualização e compartilhamento são tratadas sem interromper a reprodução; cancelamentos de corrotinas continuam sendo propagados.

A nova migração serializa a atualização de contadores por vídeo antes de fazer a contagem. O bloqueio utilizado é compatível com a verificação da chave estrangeira, conforme a [documentação do PostgreSQL](https://www.postgresql.org/docs/current/explicit-locking.html).

3. Comportamento anterior

Respostas atrasadas podiam apagar a curtida visual ou atualizar o estado depois de sair da conta. Uma falha ao remover um vídeo que só existia na lista de salvos podia perder o item localmente. Vídeos carregados pelo feed podiam iniciar o incremento a partir de zero no ViewModel. Links de vídeos antigos podiam abrir outro item. A lista de salvos era limitada às primeiras entradas, e falhas de transporte dos eventos podiam escapar da corrotina.

4. Comportamento implementado

O coração e o marcador mantêm a intenção do usuário durante a gravação. Leituras atrasadas são descartadas, e gravações concluídas em outra sessão não alteram a sessão atual. O incremento usa o contador exibido; remoções que falham restauram o vídeo salvo. A tela de salvos mostra erro e permite repetir a consulta. A navegação procura o vídeo solicitado e apresenta erro quando não consegue abri-lo.

5. Testes executados

- PostgreSQL 16 isolado: reparação de contadores, inserções e exclusões concorrentes nas cinco tabelas de eventos, rollback de transação, reaplicação da migração e exclusão em cascata. Todos os cenários passaram no [run 34351246536](https://github.com/silvatiktok211-rgb/afilishop/actions/runs/34351246536).
- A mesma regressão PostgreSQL passou novamente após a integração na `main`, no [run 34358320302](https://github.com/silvatiktok211-rgb/afilishop/actions/runs/34358320302).
- Android: `lintDebug testDebugUnitTest assembleDebug` executados com sucesso no primeiro build. Foram acrescentados 13 testes de regressão para ordenação das requisições, sessão, contadores, recuperação de salvos e falhas de transporte.
- Totais confirmados no [run 34352060319](https://github.com/silvatiktok211-rgb/afilishop/actions/runs/34352060319): 29 testes registrados, 28 aprovados, 1 ignorado, 0 falhas e 0 erros. O teste ignorado é o do catálogo empacotado, ausente nessa validação isolada.
- Revisão das rotas de perfil/salvos, dos estados sem login e dos pontos de chamada das ações. A navegação e a persistência em um aparelho real ainda não foram verificadas.

6. Resultado do build

O primeiro build Android terminou com `BUILD SUCCESSFUL in 5m 2s`, incluindo compilação Kotlin/Java, lint, testes unitários e APK debug. O job ficou vermelho pelo envio opcional dos relatórios: a cota de artefatos do GitHub está esgotada. A rotina de validação foi ajustada para imprimir os resultados no log e manter apenas esse envio como opcional; compilação, lint e testes continuam bloqueando em caso de falha.

A execução final terminou com status **success** e `BUILD SUCCESSFUL in 6m 54s`. Os resultados estão no log e no resumo do job, independentemente da cota de artefatos.

Essa validação isolada usa somente o código e um banco de teste. O APK debug desse build não é o pacote de entrega.

A rotina completa da versão 1.4.9 terminou com **success** no [run 34358320345](https://github.com/silvatiktok211-rgb/afilishop/actions/runs/34358320345). Passaram a configuração do backend, o catálogo real empacotado, o redirecionamento OAuth, o lint, os testes unitários, a geração do APK/AAB e a verificação do pacote. Lint/testes: `BUILD SUCCESSFUL in 3m 53s`. APK/AAB: `BUILD SUCCESSFUL in 10m 39s`.

O [APK 1.4.9](https://github.com/silvatiktok211-rgb/afilishop/releases/download/android-native-v1.4.9/AfiliShop-Final-v1.4.9.apk) foi publicado em 09/09/2026 como prerelease privado. O arquivo tem 72.062.050 bytes; SHA-256: `4f21e57c5da21459970e1cdf150632b6d2ef32d1e34813429c8c20bb548b1a48`. A tag `android-native-v1.4.9` aponta para o commit integrado `902c64eca7f7b0a6557172ebc208fe90af932986`.

É o pacote de teste `com.afilishop.app.debug`, assinado com a chave estável de preview já utilizada. O AAB também foi gerado (42.799.286 bytes), mas não houve assinatura protegida nem envio à Play Store.

7. Riscos e limites

Os testes SQL usam uma estrutura mínima para verificar os contadores; não comprovam as permissões RLS, a autenticação e as notificações do banco em uso. A migração faz uma recontagem e bloqueia brevemente gravações nas tabelas de eventos durante sua aplicação. Não houve aplicação em produção nesta etapa. Há também duas rotinas antigas de finalização de VIP falhando no repositório, fora dos testes das correções do feed.

O teste do catálogo empacotado foi ignorado porque só executa suas verificações quando existe o snapshot gerado pela rotina canônica. Esta validação não gera esse snapshot. A contagem de compartilhamentos ainda corresponde à abertura do seletor do Android, sem confirmação de envio no aplicativo de destino.

8. Pendências

- Confirmar o acesso administrativo ao backend `mdfmqslxlpwjczleyfjn` e verificar/aplicar, na ordem, as migrações `20260909123000_stabilize_video_engagement.sql` e `20260909160000_serialize_video_engagement_counts.sql`.
- Validar no Android o ciclo completo: curtir/salvar, navegar, fechar/reabrir o app e conferir o mesmo estado; remoção com falha; troca de conta; visitante; vídeo aberto pelo perfil/salvos.
- A refatoração de Publicar continua sendo a próxima etapa. Ela ainda não foi iniciada, porque a confirmação da persistência no backend e no aparelho está pendente.
