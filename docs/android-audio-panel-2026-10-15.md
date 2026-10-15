# Painel de áudio — Android 1.4.24-preview

Implementação baseada na imagem aprovada do painel “Áudio”: folha grafite arredondada, capa circular com contorno laranja, autoria, compartilhar, prévia com linha de progresso, salvar, miniaturas e botão fixo “Usar este áudio”. O conteúdo central rola em telas menores e com fontes maiores; o CTA permanece acessível.

## Comportamento

- Tocar no disco abre o painel e pausa o vídeo. Fechar normalmente restaura o estado anterior; navegar para outro vídeo ou para a criação interrompe a prévia antes da navegação.
- A prévia usa um player Media3 separado, com faixa de vídeo desativada, foco de áudio, pausa ao sair do app ou desconectar fones, tratamento de erro e liberação ao fechar. Não inicia automaticamente. Tempo, duração e busca vêm do player. As barras são uma representação visual estilizada da posição, não amplitudes extraídas do arquivo.
- “Salvar áudio” é um marcador local, separado do salvamento do vídeo, por conta e aparelho (até 100 sons). Os áudios aparecem no seletor de sons do editor. Os metadados da fonte original sobrevivem à serialização local; dados corrompidos não são substituídos silenciosamente.
- Compartilhar usa a folha nativa e o endereço existente do vídeo de origem, quando conhecido. Miniaturas abrem a rota de vídeo existente; o CTA usa o fluxo existente de criação.
- Vídeos relacionados usam consulta pública somente de leitura, filtrada por `sound_id` e `is_active`, em páginas de 30, sem duplicação visual. Cache compartilhado com janela de 30 segundos, conteúdo anterior durante atualização e fallback em falhas. Não há mudança na recomendação nem nos contadores de interação.

## Limitação confirmada do servidor

Uma leitura com a configuração pública do próprio aplicativo retornou HTTP 400 / Postgres 42703: `column social_videos.sound_id does not exist`. Nenhuma migração ou alteração no banco foi feita. Publicações sem esse vínculo exibem apenas o vídeo disponível; não são inventadas miniaturas ou reutilizações. A listagem de outros vídeos usando o mesmo som depende de suporte do servidor. Prévia, salvamento local, compartilhamento e uso do áudio não dependem desse campo.

## Validação

- 22 testes existentes de rastreamento de interação, reprodução qualificada, molduras e formatação de visualizações: passaram.
- 6 testes JUnit de identidade do som, fonte original, serialização sem a relação transitória, metadados em branco, fallback e duração: passaram.
- Compilação isolada Kotlin 2.0.21/Compose do painel completo, repositório, armazenamento e modelos com dependências reais e apenas BuildConfig de teste: passou.
- Compilação isolada dos componentes do feed e dos trechos reais de integração do painel no item de vídeo e no seletor do editor: passou. O corpo público completo de VideosScreen também passou com fixtures para ViewModel e componentes externos.
- Recursos existentes do cabeçalho/coluna lateral: compilação e link AAPT2 passaram. Análise sintática dos oito arquivos Kotlin de produção alterados: sem erros.
- A tentativa de `:app:compileDebugKotlin :app:compilePreviewKotlin :app:testDebugUnitTest :app:lintDebug` parou antes da compilação do app: plugin `com.android.application:8.10.1` não resolvido neste ambiente. Configuração de compilação e lint não foram alteradas.
- Não há emulador/aparelho neste ambiente. Comparação visual final com a referência, comportamento de áudio em aparelhos, armazenamento Android e build/lint completos continuam pendentes no Codemagic/APK.

Branch de teste: `build/afilishop-2026-10-09-unificado`. Workflow: `afilishop-preview-1-4-24`.
