# Experimento: assuntos por áudio no Android (Vosk)

Status: **experimental e não ativado**. Não modifica upload, moderação, banco, interface ou publicação. Nenhum servidor ou endpoint novo é necessário para executar a transcrição local.

## O que existe
- `AudioTopicClassifier.kt`: categorizador local conservador, multiassunto, com vocabulário inicial PT-BR e testes unitários. É uma prova de conceito, **não** reconhece todo assunto conhecido.
- `VoskPcmTranscriber.kt`: transcrição offline de fluxo PCM mono 16-bit a 16 kHz com limite de duração, usando biblioteca oficial Vosk Android.
- Modelo de português **não incluído** no APK nem no Git. Para testar, obter `vosk-model-small-pt-0.3` da lista oficial https://alphacephei.com/vosk/models, verificar integridade e instalar a pasta extraída em armazenamento privado do app. O modelo compactado é ~31 MB e o instalado pode ocupar mais espaço.
- Nenhuma transcrição ou dado pessoal é enviado por esse experimento.

## Próximas etapas antes de habilitar
1. Implementar extração/decodificação de áudio de `content://` e `file://` com MediaExtractor/MediaCodec e conversão segura para PCM 16 kHz mono (não entregar MP4 diretamente ao Vosk).
2. Criar gestor opcional de download do modelo por HTTPS, com checksum SHA-256 fixado, confirmação de usuário, Wi-Fi preferencial, limite de disco e limpeza.
3. Executar em `Dispatchers.IO`, permitir cancelamento, limite de tempo e evitar bloqueio do fluxo de publicação. Medir memória/latência em celulares modestos.
4. Combinar transcrição com metadados visuais, categorias abertas e correção; classificação por dicionário tem cobertura limitada e pode errar por contexto e negação.
5. Submeter categorias ao servidor **apenas como sugestões não confiáveis**; servidor precisa validar e indexar resultados, com RLS e revisão. Não usar transcrição local como prova de segurança ou idade.
6. Testar em APK preview **somente após autorização expressa de compilação**.

## Execução de testes
`cd android-native/source && ./gradlew :app:testDebugUnitTest --tests 'com.afilishop.app.audio.AudioTopicClassifierTest'`

Este documento não implica que a transcrição de MP4 ou a indexação da pesquisa já funcionem.
