# Abertura e configurações — 23/09/2026

Primeira etapa da revisão de carregamento do aplicativo nativo, sobre o commit
`bf8b15e20d100b8e4d169c555d8ed5c6e75eed93`, na branch
`feat/smart-app-safe-2026-09-19`. O PR #71 permanece em rascunho.

## Comportamento da abertura

- O splash personalizado existente, com logo e barra, continua sendo a tela de
  carregamento. A janela inicial obrigatória do Android usa fundo preto e ícone
  transparente, sem a segunda apresentação do logo e sem espera artificial.
- A Home é composta por baixo do splash. A liberação exige sessão local resolvida,
  produtos disponíveis, layout apresentado e preparação da primeira mídia do
  banner e de até duas capas de produto. Dois frames permitem apresentar essas
  alterações antes de liberar a tela.
- As capas têm orçamento de 5 segundos. O banner tem alternativa visual após
  6,5 segundos ou em caso de erro. Esses limites não liberam uma Home vazia: há
  placeholders visíveis para mídia indisponível, enquanto os dados continuam
  obrigatórios.
- Sem Home utilizável, a consulta inicial tem limite de 20 segundos e o splash
  oferece **Tentar novamente**. Uma resposta atrasada de uma Home anterior não
  libera o splash da Home atual.
- Links diretos liberam o splash após apresentar a rota de destino e resolver a
  sessão local; não ficam presos esperando uma Home que não está na tela.
- Vídeos do banner são preparados pausados e começam do início após a liberação.
  Permanecem o ciclo de som, os vídeos completos e os aproximadamente 7 segundos
  por imagem. A animação de entrada de 700 ms da Home foi retirada.
- `reportFullyDrawn()` registra a conclusão após a saída do splash, para permitir
  medir a abertura em um APK real. Ainda não há medições de ganho em aparelho.

## Redução de trabalho e consultas

- Leitura e decodificação do conteúdo incluído no APK saem do caminho síncrono da
  criação da Activity. A decodificação dos registros do Room também ocorre fora
  da thread de interface.
- A verificação de validade do cache consulta timestamps sem decodificar tabelas
  inteiras. Repositórios compartilham os bloqueios de atualização do cache público.
- A Home pode concluir sua consulta sem aguardar os vídeos. Quando existe uma
  Home local utilizável, a atualização de rede aguarda a primeira apresentação.
- O carregamento geral da conta e o aquecimento de telas privadas aguardam a
  liberação inicial. Chamadas simultâneas de carregamento da mesma conta são
  agrupadas, e o aquecimento duplicado da restauração inicial foi removido.
- Configurações reutilizam um snapshot por conta por até 2 minutos. Aquecimento
  e abertura da tela compartilham uma consulta em andamento. Edições confirmadas
  prevalecem sobre respostas antigas; falhas HTTP não viram preferências padrão
  marcadas como atualizadas.
- Somente três preferências simples ficam no DataStore por conta: atividade,
  promoções e alertas de preço. Telefone, perfil, tokens e contas bloqueadas não
  foram adicionados a esse armazenamento. Alterações de perfil, notificações ou
  bloqueios feitas em outras telas invalidam o snapshot de configurações.

Não há migração de banco, alteração de RLS, mudança no TWA, nos endpoints de
autenticação/pagamento ou no transporte de mensagens. As molduras de perfil e os
recursos anteriores da Home permanecem na branch.

## Verificação desta etapa

- `git diff --check` sem erros.
- XMLs Android analisados com sucesso.
- Verificações estáticas da etapa **Preservar recursos essenciais antes da
  compilação**, do `codemagic.yaml`, passaram com os arquivos disponíveis.
  A presença de `afilishop_bootstrap.json` será verificada no Codemagic, onde o
  arquivo é gerado; não foi criado um substituto para simular essa verificação.
- Foram acrescentados 12 testes unitários para prontidão do splash, mudança de
  rota, callbacks atrasados, isolamento de contas, expiração, concorrência,
  edição durante consulta e cancelamento.
- Os testes Kotlin, lint e a compilação **não foram executados** neste ambiente:
  o Gradle Wrapper não conseguiu baixar a distribuição por falta de acesso de
  rede. A análise estática não substitui a compilação nem o teste no aparelho.

## Validação no Codemagic e no aparelho

Usar a branch indicada e o workflow **AfiliShop Android - APK de teste seguro**
(`afilishop-native-preview`). Ele mantém os testes, lint e builds debug/preview.

| Caso | Resultado a conferir |
| --- | --- |
| Primeira instalação, internet normal | Um logo com barra; Home utilizável ao terminar; sem segunda entrada animada. |
| Reabrir com cache | Home local apresentada antes das consultas secundárias. |
| Internet lenta ou imagem quebrada | Mídia substituta visível; nenhuma espera infinita por imagem. |
| Sem cache utilizável e sem rede | Mensagem e botão de nova tentativa; recuperação ao reconectar. |
| Banner em vídeo | Sem áudio atrás do splash; começa do início e troca somente ao terminar. |
| Banner em imagem | Troca aproximadamente 7 segundos após ficar disponível. |
| Configurações, sair e voltar em menos de 2 minutos | Preferências permanecem e a consulta completa não se repete. |
| Preferência alterada durante atualização | A resposta antiga não desfaz a escolha; erro de gravação restaura o valor anterior. |
| Alternar contas e excluir conta | Nenhum snapshot da outra conta; cache removido não é repovoado pela consulta anterior. |
| Link direto e rotação | Rota correta, sem splash preso nem repetição da apresentação após rotação. |

Próximos pontos da auditoria, após medir esta etapa: paginação do catálogo,
imagens iniciais incluídas no APK e redução de recargas específicas em outras
telas. Eles não foram incluídos nesta alteração.
