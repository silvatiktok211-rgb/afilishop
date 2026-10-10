# AfiliShop: revisão de carregamento — 10/10/2026

Escopo final solicitado: melhorar a velocidade de carregamento e disponibilizar a branch para compilação no Codemagic.

## Alterações

- Buscas de produtos reutilizam respostas bem-sucedidas por 30 segundos. O cache compartilhado entre instâncias mantém no máximo 24 buscas; consulta, categoria e limite fazem parte da chave.
- Respostas vazias válidas encerram a busca, evitando uma segunda chamada desnecessária ao bootstrap do site. Falhas de rede preservam o conteúdo da mesma consulta. Falhas não prolongam a validade do cache.
- Cancelar uma busca antiga propaga o cancelamento, em vez de continuar requisições de fallback. A lista de contatos também respeita esse cancelamento.
- Explorar e Nova mensagem mostram imediatamente os resultados disponíveis da consulta atual. Itens de uma consulta anterior não permanecem como se fossem resultados da nova.
- Operações de sessão que usam arquivos e Android Keystore executam no dispatcher de IO, liberando a thread da interface. A criptografia e as regras de sessão existentes são preservadas.
- Ilustrações das telas de impulsionamento usam o carregamento assíncrono e o cache de imagens do Coil já instalado no app, em vez de decodificar bitmaps durante a composição.
- O comparador de preços calcula ordenação e menor preço uma vez por alteração da lista, em vez de repetir o cálculo para cada oferta e recomposição.

O login espacial adaptativo do commit anterior permanece nesta branch. As alterações de layout e de preparação do upload consideradas durante a revisão não fazem parte deste pacote de carregamento.

## Verificação realizada

- 36 testes JUnit aprovados: buscas/cache, janelas de atualização, snapshots, saudação/data, controle de requisições e abertura inicial.
- 9 desses testes cobrem os novos casos de cache e pesquisa, inclusive cancelamento, resposta vazia, expiração, limite de memória, categoria/limite e normalização de idioma.
- ProductSearchRepository, SearchResults, SessionStore e AuthWelcomeStore compilados isoladamente com Kotlin 2.0.21, Android 36, Ktor 3.1.2, DataStore 1.1.2 e os modelos reais do app. BuildConfig e o tipo de snapshot foram fornecidos como suporte local à compilação; esse suporte não integra o aplicativo.
- 203 arquivos Kotlin analisados pelo parser sem erros de sintaxe; 23 arquivos XML analisados com sucesso.
- Diff final revisado e configuração do workflow Codemagic conferida.

A compilação completa local foi bloqueada na resolução do plugin Android Gradle 8.10.1, antes de compilar o app. Não foi gerado APK nem executado teste em aparelho nesta etapa. Não há medição de redução percentual do tempo de carregamento; a validação em dispositivo e o build completo continuam necessários.

## Codemagic

- Repositório: `silvatiktok211-rgb/afilishop`
- Branch: `build/afilishop-2026-10-09-unificado`
- Workflow: `afilishop-preview-1-4-24`
- Artefato para instalar: APK da pasta `app/build/outputs/apk/preview/`.

O workflow mantém pré-compilação debug/preview, testes unitários, lint e geração dos APKs. Reaproveita os caches do Gradle existentes.

## Referências técnicas

- Android: desempenho em Compose — https://developer.android.com/develop/ui/compose/performance/bestpractices
- Android: coroutines e operações seguras para a thread principal — https://developer.android.com/kotlin/coroutines/coroutines-best-practices
- Android: layouts adaptáveis — https://developer.android.com/develop/ui/compose/layouts/adaptive/get-started-with-adaptive-apps
