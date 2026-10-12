# Revisão da experiência de live — 12/10/2026

Base: `cc273bfe5af81641e4b095c4dcbf8f5dd16c5f18`, branch `build/afilishop-2026-10-09-unificado`.

## Correção das fotos ao digitar

O chat reservava 28 dp para foto e moldura juntas. A moldura com menor abertura usa 63,3% dessa largura: a foto podia cair para aproximadamente 17,7 dp.

A live agora reserva separadamente o espaço da ornamentação e solicita uma foto real de **32 dp no chat** e **36 dp no cabeçalho**. O componente original de molduras foi preservado. A lista de mensagens cede altura ao teclado; o diâmetro das fotos não depende dessa altura. O campo aceita duas linhas, as ações inferiores se recolhem durante a digitação e o primeiro voltar fecha o teclado.

## Melhorias implementadas

| Área | Resultado |
| --- | --- |
| Acesso no feed | Botão Live ao lado de Para você, com ícone e destaque laranja, área de toque mínima de 48 dp e descrição acessível. Disponível também no carregamento e feed vazio; abre a rota de lives e mantém os controles de login/idade. |
| Público | Botão visível com ícone, número do servidor e acesso ao pico de espectadores. A lista de entradas recentes é identificada separadamente e não é tratada como uma lista completa de pessoas conectadas. |
| Entradas | Faixa animada com foto, nome e mensagem de boas-vindas/seguir; fila limitada a quatro avisos, duração de 3,5 segundos e supressão de duplicatas. As preferências de entrada já salvas continuam válidas. |
| Criador | Painel com câmera, microfone, alternância de câmera e qualidade econômica (360p/15 fps), equilibrada (540p/24 fps) ou alta (720p/30 fps), aplicada ao encoder Agora. |
| Preferências | Controle de entradas, animações, áudio de efeitos e tela acesa. Essas opções afetam este aparelho; não são apresentadas como moderação global da sala. |
| Presentes | Cartões maiores, seleção destacada, imagens assinadas quando necessário e emoji durante carregamento/falha. Quantidades de 1, 5 ou 10; saldo consultado no backend; custo total separado e legível antes de enviar. |
| Confirmação | O sucesso do presente só aparece após confirmação do servidor. Não há repetição automática de cobrança. O saldo é atualizado depois do envio. |
| Espaço reduzido | Ações de transmissão continuam acessíveis; a rosa deixa de ocupar a barra nas telas estreitas e permanece no catálogo. Efeitos não cobrem a digitação. |

## Comparação de recursos

Não existe uma lista universal de funções obrigatórias para toda plataforma. A revisão usa controles de transmissão, interação, moderação e clareza dos dados como critérios.

| Recurso | Estado após esta alteração |
| --- | --- |
| Título, acesso e permissões | Já existentes. |
| Transmitir/assistir, reconectar e encerrar | Já existentes, preservados. |
| Chat em tempo real, repetição segura e histórico | Já existentes, preservados. |
| Público, pico, tempo decorrido, curtidas | Mais visíveis nesta entrega. |
| Presentes, saldo, quantidade e total | Melhorados nesta entrega. |
| Seguir, compartilhar e boas-vindas | Preservados, com nova apresentação das entradas. |
| Controles de câmera, áudio e qualidade | Reunidos no novo painel. |
| Moderadores, remoção/silenciamento de participante e denúncias específicas da live | Sem fluxo completo nos arquivos de live revisados. Exigem autorização e persistência no servidor, além da interface. |
| Mensagem fixada, modo lento e chat só para seguidores | Sem contrato compartilhado de live implementado nos arquivos revisados. Precisam funcionar também no site. |
| Convidados/coapresentadores | Sem fluxo funcional nativo de convite e concessão de publicação. |
| Prévia antes de publicar, agendamento e replay | Ainda não implementados na experiência nativa de live. |
| Presença robusta após fechamento forçado do app | O número exibido continua vindo de `lives.viewers_count`. Não se incrementa a contagem a partir de broadcasts de entrada. A reconciliação por participante e expiração de presença precisa ser validada no backend antes de alterar a agregação. |
| Renovação do token Agora durante a live | Continua dependente de um endpoint de renovação, ausente do contrato atual. |

Essas lacunas não receberam botões sem operação. Não foi criada migration nem alterado o backend compartilhado ou a `.lovable`.

## Validação

- **22 testes JUnit passaram**, incluindo quantidade real de presentes, saldo insuficiente, recusa do servidor sem sucesso falso/repetição, fila de entradas e contagem derivada exclusivamente da sala.
- Compilação isolada dos componentes Compose, controller, modelos, Realtime e métodos de repositório passou contra as versões do app. Desta vez também foram compilados os componentes reais de avatar e seus recursos; os imports JSON do repositório são copiados exatamente, sem wildcard acrescentado pelo fixture.
- Doze arquivos Kotlin alterados/adicionados passaram na análise sintática; `git diff --check` passou.
- Consultas de leitura às colunas utilizadas de `lives`, `live_gifts`, `live_chat_messages`, `profiles_public` e `user_points` retornaram HTTP 200. A consulta pública de pontos não retornou linhas; nenhum saldo privado foi exibido ou modificado.
- Não há aparelho/emulador conectado neste ambiente. O APK completo e a validação visual com teclado, fontes ampliadas, molduras desbloqueadas e dois participantes reais continuam pendentes no Codemagic/aparelho. A compilação isolada não equivale à geração do APK.

Usar o workflow `afilishop-preview-1-4-24`, na mesma branch. Conferir especialmente o chat com teclado aberto, o painel em telas estreitas, a alteração de qualidade durante transmissão, os avisos de entrada e o presente em quantidade com saldo suficiente/insuficiente.

## Referências oficiais consultadas

- [YouTube: moderação do chat ao vivo](https://support.google.com/youtube/answer/9826490?hl=pt-BR): referência de moderadores, restrição de frequência e controle do chat.
- [YouTube: chat ao vivo](https://support.google.com/youtube/answer/15268877?hl=pt-BR): referência de interação durante a transmissão.
- [Android: constraints e ordem dos modifiers](https://developer.android.com/develop/ui/compose/layouts/constraints-modifiers) e [insets/teclado](https://developer.android.com/develop/ui/compose/system/insets-ui): referência para dimensões e adaptação ao teclado.
- [Agora: VideoEncoderConfiguration](https://api-ref.agora.io/en/video-sdk/android/4.x/API/class_videoencoderconfiguration.html): parâmetros também conferidos no JAR 4.5.0 utilizado pelo app. A resolução efetiva depende do aparelho e da conexão.
- [Supabase: consultas Kotlin](https://supabase.com/docs/reference/kotlin/select) e [changelog](https://supabase.com/changelog).

Também foram revisados os componentes `AgoraLive.tsx`, `LiveChat.tsx`, a rota `/lives` e o contrato `/api/mobile/lives` do repositório. A página de suporte de live do TikTok bloqueou leitura automatizada; não foi usada para afirmar capacidades que não puderam ser verificadas.
