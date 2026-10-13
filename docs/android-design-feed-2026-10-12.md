# Design AfiliShop e continuidade do feed — versão para teste

Branch: `build/afilishop-2026-10-09-unificado`, workflow `afilishop-preview-1-4-24`.
Base remota: `b23797c61c244ca5ec2eb99c7a19859a3da438cc`.

## Identidade visual

- Postar ganha uma marca vetorial própria: A, recorte de play e traço orbital, em laranja com cantos assimétricos. Mantém o rótulo Postar e a navegação existente.
- A marca acompanha o atalho de publicação, o obturador e o botão de publicar. Durante a gravação, o controle continua mostrando o quadrado de parar.
- Barra inferior respeita insets laterais/inferiores, permite crescimento dos rótulos e tem indicação de seleção e resposta discreta ao toque.
- Tema e componentes compartilhados harmonizam grafite, contraste, campos, botões e cartões; usados em 31 arquivos de telas. Seções de início, configurações e analytics recebem hierarquia consistente.
- Detalhes da publicação passam a rolar; cabeçalho e botão final acomodam fontes maiores. Nenhum requisito de publicação ou callback de câmera foi removido.
- Ícone de instalação, splash, astronauta LIVE, molduras e desenhos aprovados dos quatro controles do feed permanecem independentes.

## Correções de continuidade

O planejamento estrito de recomendações pode retornar poucos itens quando só há um nicho, recuperação de rejeições ou histórico de vídeos vistos. A tela usava esse resultado como a fila completa e descartava candidatos que já estavam carregados. `orderQueue` agora prioriza o resultado desse planejamento e mantém os demais candidatos no fim, sem duplicar IDs ou recuperar itens removidos. Os pesos, sinais, histórico e implementação de `LocalFeedRanker` não foram alterados.

A busca de novas páginas usa coleta sequencial e não é cancelada por cada mudança de página. Observa o término da atualização inicial, não considera um cache curto da Home como fim do catálogo, só avança o cursor após uma resposta válida e oferece nova tentativa em caso de falha. A busca automática é limitada a duas páginas por tentativa quando ambas são duplicadas. Não fabrica vídeos nem repete artificialmente o catálogo para simular conteúdo infinito.

Ao atualizar a ordem dos próximos itens, preserva as páginas atual, de destino e de origem de uma rolagem, inclusive com callbacks atrasados. Um vídeo aberto por link não volta a ser selecionado toda vez que a lista cresce.

O ripple dos controles laterais usa a mesma fonte de interação da área acessível, mas é desenhado apenas dentro do círculo grafite. A coluna só permite sua própria rolagem quando realmente não cabe na altura disponível.

## Validação realizada

- 34 testes JVM passaram: `LocalFeedRankerTest`, `FeedEntryRegressionTest` e nove regressões novas em `FeedQueueTest`.
- Compilação Kotlin/Compose isolada dos seis arquivos completos de identidade, navegação, controles e tema: passou.
- Compilação Kotlin/Compose isolada do cabeçalho, controles laterais e avatares, com recursos AAPT2: passou.
- Análise sintática dos 15 arquivos Kotlin alterados/novos: sem erros.
- O build Gradle de debug/preview e a suíte Gradle foram tentados, mas pararam antes da compilação do projeto: este ambiente não resolveu o plugin `com.android.application:8.10.1`.
- Não há validação visual ou teste de gestos em aparelho/emulador nesta entrega. Verificar no APK a rolagem com conta conectada, falha e retomada de rede, retorno por link, botões circulares, fontes ampliadas e publicação com câmera/galeria.

Backend Lovable, login, permissões, lógica de curtidas/salvamentos/compartilhamentos e player Media3 não foram modificados.
