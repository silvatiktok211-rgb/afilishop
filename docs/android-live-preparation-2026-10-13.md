# Fluxo de criação de live — Android 1.4.24-preview

Branch: `build/afilishop-2026-10-09-unificado`.

## Implementação

A proposta aprovada foi traduzida para duas telas nativas:

1. **Lives:** cabeçalho grafite, banner compacto com o astronauta já aprovado, botão laranja Criar minha live, contagem de transmissões e cards grandes com capa, criador, moldura, título e audiência real. Em telas largas, os cards formam colunas adaptativas. Estado vazio, carregamento e falhas usam os dados existentes.
2. **Preparar live:** prévia local da câmera, alternância frontal/traseira, título opcional, microfone, indicação de qualidade automática e botão Iniciar transmissão. Conteúdo rolável, área central limitada em tablets e tratamento de teclado/insets evitam que os controles fiquem fora do alcance em telas pequenas ou com fonte ampliada.

O título foi retirado da lista de descoberta. Abrir a preparação, conceder permissões, alternar câmera ou ajustar o microfone não cria uma live no servidor. Somente o toque no botão final solicita o início.

## Câmera e configurações

- A preparação usa apenas o caso de uso Preview do CameraX, sem gravar arquivo, captar áudio, criar canal Agora ou alterar audiência.
- A prévia acompanha o ciclo de vida e libera apenas seu próprio caso de uso. Ao iniciar, aguarda o estado CLOSED da câmera antes de solicitar a transmissão; se a liberação falhar ou exceder três segundos, mantém o fluxo para tentativa explícita.
- Permissão de câmera é necessária para iniciar. Se o microfone for recusado, a preparação permite iniciar sem áudio e explica esse estado. Conceder qualquer permissão não dispara o início automaticamente.
- Há ações para tentar novamente e abrir as permissões do aplicativo. Ao voltar do segundo plano, as permissões são conferidas novamente.
- Microfone e câmera efetivamente disponível são transferidos para a sessão. O Agora recebe a direção da câmera, o estado do áudio e a configuração do encoder antes de publicar.
- Atualização de 14/10: qualidade exclusivamente automática. Não há seletor na preparação nem nos controles da transmissão; o modelo de configurações também não aceita override manual.
- Os limites do encoder são 720p em conexão não tarifada, 540p em conexão tarifada e 360p com economia de dados. Esses limites não são uma medição da velocidade. Abaixo deles, o Agora adapta bitrate, resolução e FPS à banda efetiva com STANDARD_BITRATE e MAINTAIN_BALANCED. Mudanças de rede e retorno ao primeiro plano recalculam os limites sem recriar o canal.
- O criador disponibiliza os dois streams com ENABLE_SIMULCAST_STREAM. Cada espectador usa o fallback automático VIDEO_STREAM_LOW: a conexão de quem assiste pode reduzir/restaurar o stream recebido de forma independente, sem diminuir a qualidade de todos. Não há escolha manual nem fallback intencional para somente áudio.
- Alternâncias de câmera preservam a direção correta após recriação da tela. Durante a transmissão, ligar um microfone ainda sem permissão solicita a autorização nativa.
- Sair da preparação não inicia transmissão. Falhas de início não geram retentativas automáticas. Toques repetidos continuam protegidos pelo controlador existente.
- Elegibilidade para transmitir, acesso por conta/idade, token e operações de start/join/leave/end continuam pelos serviços existentes. Nenhum SQL ou configuração de build foi alterado.

## Validação original (13/10)

- **31 testes JUnit aprovados:** 28 do controlador e 3 de configurações. Incluem configurações de microfone desligado/câmera traseira, confirmação de início, erro sem retentativa automática, toques repetidos, escolha automática/manual de qualidade e direção após alternâncias; os testes anteriores de chat, presentes, audiência e descoberta continuam passando.
- Compilação Kotlin/Compose isolada aprovada para os arquivos completos de LiveScreen, LiveLobbyScreen, LivePreparationScreen, LiveCameraPreviewSession, AgoraLiveView, LiveSessionController, modelos e componentes de live, contra as APIs locais reais de CameraX 1.4.2, Agora 4.5.0 e Compose. Fixtures substituem somente o ViewModel externo, o repositório de molduras e IDs de recursos nessa verificação. Isso não é uma compilação completa do módulo Android.
- Análise sintática dos nove arquivos Kotlin alterados/novos: zero erros.
- A tentativa de `:app:compileDebugKotlin :app:compilePreviewKotlin :app:testDebugUnitTest` falhou antes da compilação do app, ao resolver `com.android.application:8.10.1` neste ambiente.
- `adb devices` não listou dispositivo/emulador. A comparação visual no Android e os testes reais de câmera, microfone e transmissão não foram executados aqui; permanecem necessários no APK.

## Conferência no aparelho

Compilar no workflow `afilishop-preview-1-4-24` da branch unificada.

1. Abrir Lives, conferir o banner e os cards com uma ou várias transmissões; testar também a lista vazia.
2. Tocar em Criar minha live e conceder permissões. Conferir a imagem local e confirmar, por outra conta, que ainda não surgiu transmissão.
3. Alternar para a câmera traseira, escrever um título, desligar o microfone e conferir a indicação de qualidade automática, sem seletor. Tocar em Iniciar transmissão; conferir título, câmera e áudio pela outra conta.
4. Encerrar e repetir com microfone ligado e qualidade Automática. Testar rede tarifada/economia de dados, limitar a banda e depois recuperá-la, tanto no criador quanto em um espectador. Conferir alternância de câmera durante a live.
5. Recusar câmera/microfone, revogar permissões nas configurações, sair da preparação, colocar em segundo plano e interromper a rede durante o início. Conferir avisos e ausência de início automático.
6. Conferir fonte ampliada, teclado aberto, aparelho pequeno, tablet, gestos e navegação de três botões.

Referências técnicas consultadas: [CameraX Preview](https://developer.android.com/media/camera/camerax/preview) e [exemplo Android oficial da Agora](https://github.com/AgoraIO/API-Examples/blob/main/Android/APIExample/app/src/main/java/io/agora/api/example/examples/advanced/LiveStreaming.java). A implementação foi compilada contra as versões já usadas pelo projeto, sem atualizar dependências.

## Atualização automática (14/10)

Foram removidos os estados, callbacks e opções manuais de qualidade. Os testes de configuração passaram a verificar somente os limites automáticos e a direção da câmera; o teste obsoleto de override manual foi retirado. O início explícito, as permissões e as operações do backend permanecem iguais.

Referências: [adaptação do encoder](https://api-ref.agora.io/en/video-sdk/android/4.x/API/enum_degradationpreference.html) e [dual stream/fallback do Agora Android](https://api-ref.agora.io/en/video-sdk/android/4.x/API/class_irtcengine.html). APIs conferidas contra o SDK 4.5.0 já utilizado no app. Validação real sob limitação/recuperação de banda depende do APK em dois aparelhos.

Validação desta atualização: **30 testes JUnit aprovados** (28 de controlador e 2 de configuração), compilação Kotlin/Compose isolada aprovada contra CameraX/Agora reais e análise sintática de 7 arquivos Kotlin sem erros. `git diff --check` passou. O build completo foi tentado novamente e falhou antes de compilar fontes ao resolver AGP 8.10.1. Não houve teste em aparelho ou simulação real de perda/recuperação de banda.
