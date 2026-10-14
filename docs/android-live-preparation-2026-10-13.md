# Fluxo de criação de live — Android 1.4.24-preview

Branch: `build/afilishop-2026-10-09-unificado`.

## Implementação

A proposta aprovada foi traduzida para duas telas nativas:

1. **Lives:** cabeçalho grafite, banner compacto com o astronauta já aprovado, botão laranja Criar minha live, contagem de transmissões e cards grandes com capa, criador, moldura, título e audiência real. Em telas largas, os cards formam colunas adaptativas. Estado vazio, carregamento e falhas usam os dados existentes.
2. **Preparar live:** prévia local da câmera, alternância frontal/traseira, título opcional, microfone, seleção de qualidade e botão Iniciar transmissão. Conteúdo rolável, área central limitada em tablets e tratamento de teclado/insets evitam que os controles fiquem fora do alcance em telas pequenas ou com fonte ampliada.

O título foi retirado da lista de descoberta. Abrir a preparação, conceder permissões, alternar câmera ou mudar qualidade não cria uma live no servidor. Somente o toque no botão final solicita o início.

## Câmera e configurações

- A preparação usa apenas o caso de uso Preview do CameraX, sem gravar arquivo, captar áudio, criar canal Agora ou alterar audiência.
- A prévia acompanha o ciclo de vida e libera apenas seu próprio caso de uso. Ao iniciar, aguarda o estado CLOSED da câmera antes de solicitar a transmissão; se a liberação falhar ou exceder três segundos, mantém o fluxo para tentativa explícita.
- Permissão de câmera é necessária para iniciar. Se o microfone for recusado, a preparação permite iniciar sem áudio e explica esse estado. Conceder qualquer permissão não dispara o início automaticamente.
- Há ações para tentar novamente e abrir as permissões do aplicativo. Ao voltar do segundo plano, as permissões são conferidas novamente.
- Microfone, câmera efetivamente disponível e qualidade selecionados são transferidos para a sessão. O Agora recebe a direção da câmera, o estado do áudio e a configuração do encoder antes de publicar.
- Automática escolhe 720p em conexão não tarifada, 540p em conexão tarifada e 360p com economia de dados. Mudanças de conexão atualizam a escolha; modos manuais mantêm a seleção do criador. A adaptação normal de bitrate do SDK permanece ativa.
- Alternâncias de câmera preservam a direção correta após recriação da tela. Durante a transmissão, ligar um microfone ainda sem permissão solicita a autorização nativa.
- Sair da preparação não inicia transmissão. Falhas de início não geram retentativas automáticas. Toques repetidos continuam protegidos pelo controlador existente.
- Elegibilidade para transmitir, acesso por conta/idade, token e operações de start/join/leave/end continuam pelos serviços existentes. Nenhum SQL ou configuração de build foi alterado.

## Validação realizada

- **31 testes JUnit aprovados:** 28 do controlador e 3 de configurações. Incluem configurações de microfone desligado/câmera traseira, confirmação de início, erro sem retentativa automática, toques repetidos, escolha automática/manual de qualidade e direção após alternâncias; os testes anteriores de chat, presentes, audiência e descoberta continuam passando.
- Compilação Kotlin/Compose isolada aprovada para os arquivos completos de LiveScreen, LiveLobbyScreen, LivePreparationScreen, LiveCameraPreviewSession, AgoraLiveView, LiveSessionController, modelos e componentes de live, contra as APIs locais reais de CameraX 1.4.2, Agora 4.5.0 e Compose. Fixtures substituem somente o ViewModel externo, o repositório de molduras e IDs de recursos nessa verificação. Isso não é uma compilação completa do módulo Android.
- Análise sintática dos nove arquivos Kotlin alterados/novos: zero erros.
- A tentativa de `:app:compileDebugKotlin :app:compilePreviewKotlin :app:testDebugUnitTest` falhou antes da compilação do app, ao resolver `com.android.application:8.10.1` neste ambiente.
- `adb devices` não listou dispositivo/emulador. A comparação visual no Android e os testes reais de câmera, microfone e transmissão não foram executados aqui; permanecem necessários no APK.

## Conferência no aparelho

Compilar no workflow `afilishop-preview-1-4-24` da branch unificada.

1. Abrir Lives, conferir o banner e os cards com uma ou várias transmissões; testar também a lista vazia.
2. Tocar em Criar minha live e conceder permissões. Conferir a imagem local e confirmar, por outra conta, que ainda não surgiu transmissão.
3. Alternar para a câmera traseira, escrever um título, desligar o microfone e selecionar qualidade. Tocar em Iniciar transmissão; conferir título, câmera e áudio pela outra conta.
4. Encerrar e repetir com microfone ligado e qualidade Automática. Testar rede tarifada/economia de dados e alternância de câmera durante a live.
5. Recusar câmera/microfone, revogar permissões nas configurações, sair da preparação, colocar em segundo plano e interromper a rede durante o início. Conferir avisos e ausência de início automático.
6. Conferir fonte ampliada, teclado aberto, aparelho pequeno, tablet, gestos e navegação de três botões.

Referências técnicas consultadas: [CameraX Preview](https://developer.android.com/media/camera/camerax/preview) e [exemplo Android oficial da Agora](https://github.com/AgoraIO/API-Examples/blob/main/Android/APIExample/app/src/main/java/io/agora/api/example/examples/advanced/LiveStreaming.java). A implementação foi compilada contra as versões já usadas pelo projeto, sem atualizar dependências.
