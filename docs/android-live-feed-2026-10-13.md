# Lives entre vídeos — Android 1.4.24-preview

Branch: `build/afilishop-2026-10-09-unificado`.

## Comportamento

- O feed geral intercala uma prévia de live depois dos primeiros cinco vídeos e, havendo outras transmissões, a cada seis vídeos seguintes. A seleção é embaralhada por visita ao feed; cada transmissão aparece no máximo uma vez nessa fila.
- A prévia mostra capa/foto disponível, moldura do criador, título, selo AO VIVO, contagem retornada pelo servidor e o botão Entrar na live. É um card de descoberta com imagem; o vídeo ao vivo começa dentro da sala após o toque.
- Deslizar continua pelos vídeos. As lives não entram na fila de recomendação de vídeos, não consomem offsets da API e não geram impressões de campanhas nem eventos de reprodução de vídeo.
- A tela de vídeos de um criador permanece sem intercalação. A descoberta segue a mesma disponibilidade de conta/idade da área de lives; o fluxo existente continua validando a entrada no servidor.
- Não recomenda a própria transmissão. Novos bloqueios efetuados no feed também excluem as lives desse criador da seleção local.
- Atualizações inserem/removem cards futuros sem deslocar os dois lados de um swipe. Uma live já alcançada que desaparece da lista ativa mantém a posição com o aviso ENCERRADA, sem continuar anunciando AO VIVO.
- O botão abre a sala específica por `lives?liveId=...`, reutilizando o controlador, a autenticação e a validação já existentes. Ao sair de uma sala aberta pelo feed, a navegação volta ao feed. A seleção dos cards e a posição do pager são salvas durante a navegação; o vídeo de um link não é reaberto automaticamente ao voltar.

## Carregamento e audiência

- `LiveSessionController.loadRooms()` compartilha resultados entre o feed e a lista de lives, com janela de 30 segundos, uma requisição em andamento por vez e retenção do conteúdo utilizável quando a rede falha.
- O feed atualiza a descoberta somente em primeiro plano. Não busca presentes nem a elegibilidade para transmitir apenas para exibir cards.
- Exibir uma prévia não solicita token Agora, não abre câmera/microfone, não entra na sala e não incrementa audiência. A entrada e a saída continuam pelos métodos existentes e pela associação de presença do servidor.
- Ao trocar de conta, a descoberta é limpa e respostas pendentes da conta anterior são descartadas.

## Validação executada

- **45 testes JUnit aprovados:** suites de recomendação/fila existentes e 11 testes de intercalação. Incluem ordem dos vídeos, variedade, deduplicação, exclusões, chegada tardia, fim de live, proteção do swipe, mapeamento de offsets, catálogo curto e restauração da fila.
- **25 testes JUnit aprovados:** controlador real de live com fonte de dados isolada. Incluem entrada/saída, presentes, chat, curtidas, cache compartilhado, falha de rede, descarte entre contas e ausência de entrada/cobrança de audiência ao descobrir salas.
- Compilação Kotlin/Compose isolada aprovada para o card, a tela de live, o controlador e seus componentes. O corpo integral atualizado de `VideosScreen` também compilou com as APIs reais de Compose/pager, usando fixtures nas dependências de tela/repositório e nas folhas do player/comentários. Isso não equivale à compilação do módulo inteiro.
- Análise sintática dos oito arquivos Kotlin alterados/novos: zero erros.
- Tentativa real de `:app:compileDebugKotlin :app:compilePreviewKotlin :app:testDebugUnitTest`: falhou antes da compilação do app porque o ambiente não conseguiu resolver `com.android.application:8.10.1`. Nenhuma configuração de build foi alterada para contornar isso.
- Sem dispositivo/emulador nesta sessão: navegação, aparência, rolagem e transmissão real ainda precisam de validação no APK. Nenhum teste em produção foi declarado como realizado.

## Conferência no Codemagic/aparelho

Workflow: `afilishop-preview-1-4-24`.

1. Com duas contas autorizadas, iniciar uma live na primeira e abrir o feed geral na segunda.
2. Percorrer pelo menos cinco vídeos; conferir capa, nome, contagem e a entrada na sala correta.
3. Ignorar o card com um swipe e confirmar que o próximo vídeo toca normalmente. Abrir uma sala, sair e conferir o retorno ao feed.
4. Encerrar a live na primeira conta; após a próxima atualização, conferir a retirada dos cards futuros e o estado encerrado de um card já alcançado.
5. Conferir feed sem lives, somente uma live, várias lives, perda de rede, troca de conta, link para vídeo específico e lista de vídeos de um criador.
6. Conferir aparelho pequeno, fonte ampliada, navegação por gestos e navegação de três botões.
