# Live do site no aplicativo Android

Implementação sobre `build/afilishop-2026-10-09-unificado`, base `2ce4f59fd7c410e6a5408162608106edff83c8ea`.

A tela anterior permitia entrar na transmissão, mas não reunia a experiência social da live do site. A nova interface Compose usa os mesmos serviços e dados, com vídeo em tela cheia e controles adaptados ao celular.

## Correspondência com o site

| Recurso existente | Implementação Android |
| --- | --- |
| Descoberta de lives | Cards com título, capa/avatar, criador e espectadores; atualização preserva o conteúdo já carregado. |
| Iniciar e assistir | Credenciais Agora emitidas por `/api/mobile/lives`; título opcional, permissões de câmera/microfone para transmitir e regra de 500 seguidores/liberação/admin. |
| Transmissão | TextureView com interface sobreposta, alternância de câmera, câmera/microfone ligados ou desligados, estado de conexão e encerramento confirmado pelo criador. |
| Chat | Histórico inicial de 30 mensagens, até 60 eventos na tela, Supabase Realtime, envio otimista, repetição com o mesmo UUID e reparação pelo histórico após reconexão. |
| Presentes | Catálogo e custo reais, seleção antes do envio, atalho de rosa, bloqueio de toque repetido, efeitos de vídeo/imagem/emoji e URLs assinadas para efeitos do bucket `gifts`. |
| Curtidas | Coração animado, toque duplo, envio em lotes ao RPC existente e contador compartilhado. |
| Seguir e entradas | Operação real de seguir, canais `join`/`follow`, avatares recentes e boas-vindas conforme preferências salvas do perfil. |
| Compartilhar | Compartilhamento nativo do endereço `/lives`, igual ao destino usado pelo site. |
| Encerramento remoto | Atualização da sala pelo Realtime, liberação do vídeo e retorno à lista. |

As referências são `src/routes/_app/lives.tsx`, `src/components/live/AgoraLive.tsx`, `LiveChat.tsx` e `GiftOverlay.tsx`. O botão de convidado no site é um placeholder sem operação implementada; esta alteração não cria uma transmissão com múltiplos apresentadores.

## Integração e ciclo de vida

- `LiveSessionController` concentra a sessão e a janela de atualização de 15 segundos. A navegação não apaga a lista enquanto ela é atualizada.
- Entradas simultâneas e saídas concorrentes não geram requisições duplicadas. Respostas tardias de chat, presentes e seguir não alteram uma nova sessão da mesma sala.
- Mensagens não aguardam o carregamento de mídia dos presentes. Histórico, efeitos e caches de participantes têm limites.
- Câmera, microfone e reprodução remota são suspensos em segundo plano. Ao sair, os componentes de vídeo e os canais Realtime são liberados; falhas de saída mantêm a opção de tentar novamente.
- A sessão Supabase é renovada pelos mecanismos existentes. Preferências administrativas e URLs de boas-vindas vêm do perfil salvo, não de permissões declaradas pelo broadcast.
- As ações `start`, `join`, `leave`, `end` e `send-gift`, as tabelas existentes e os RPCs existentes são reutilizados. Não há migração, nova credencial, alteração da `.lovable`, do backend ou das configurações de build.
- A contagem de espectadores continua sob responsabilidade do endpoint existente; esta alteração não modifica sua implementação de presença. O backend atual também não oferece renovação do token Agora durante a transmissão: se ele expirar, a interface orienta sair e entrar novamente.

## Verificação realizada

- **17 testes JUnit passaram**: acesso, entrada duplicada, encerramento do apresentador, falha/repetição de saída, presente duplicado, eco/timeout de chat, UUID de repetição, recuperação pelo histórico, sala encerrada, limpeza da sessão, lotes de curtidas, saídas concorrentes, respostas tardias, presente lento e limite do histórico.
- A interface, o controlador, o Realtime e os modelos compilaram isoladamente contra as bibliotecas do projeto, incluindo Compose, Agora 4.5.0, Supabase 3.1.4, Media3 1.6.1 e coroutines 1.10.1. O fixture substitui apenas integrações externas ao recorte, como o ViewModel e o componente de avatar.
- Os métodos reais do repositório relativos à live e seus auxiliares HTTP também compilaram em um fixture isolado. Isso não equivale à compilação completa do aplicativo.
- Os 11 arquivos Kotlin alterados/adicionados passaram na análise sintática; o novo XML foi validado; `git diff --check` passou.
- Consultas somente de leitura às colunas usadas de `lives`, `live_gifts`, `live_chat_messages` e `profiles_public` retornaram HTTP 200 no backend atual. Nenhum presente foi cobrado e nenhuma live foi aberta durante essa verificação.
- A tentativa de `:app:compileDebugKotlin` parou antes da compilação do aplicativo, ao resolver `com.android.application:8.10.1` nos repositórios do Gradle deste ambiente. Não foi gerado APK.

## Validação que depende do APK

Gerar pelo workflow existente `afilishop-preview-1-4-24` no Codemagic, usando esta branch. Em dois dispositivos/contas, conferir Android transmitindo para o site e site transmitindo para Android; chat, presentes, curtidas e seguir entre clientes; permissões negadas, teclado aberto, rotação, segundo plano, perda/retorno de rede e encerramento por ambos os caminhos.

Esses testes de transmissão, renderização e áudio em aparelho real ainda não foram executados.
