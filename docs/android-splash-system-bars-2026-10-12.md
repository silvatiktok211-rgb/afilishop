# Barras do sistema durante o splash

Correção solicitada a partir da captura `1000486340.jpg`: status e navegação apareciam em branco sobre o splash grafite.

A paleta clara do tema escrevia cores e ícones nas barras a cada atualização de composição. Ao mesmo tempo, a rota de fundo e telas individuais também alteravam essas propriedades. Agora há controle explícito: a inicialização mantém `#0B0D0E` e ícones claros até a saída real do splash terminar; depois a rota visível define a aparência. O tema visual deixa de controlar a janela, e perfil/vídeos usam o controle central da rota.

- Fundos do tema de lançamento e pós-lançamento alinhados com o splash, incluindo recursos Android 27/31.
- Ícones claros nas duas barras desde a criação da janela.
- Estado `MutableTransitionState` mantém as barras do splash durante todo o fade, incluindo carregamento, erro e nova tentativa.
- Contraste automático da barra de três botões e divisor neutralizados; o conteúdo do splash já pinta a tela inteira antes do padding seguro.
- A arte, o progresso, a animação do astronauta e as verificações de inicialização não foram alterados.

Referência técnica: [Android — proteção das barras do sistema](https://developer.android.com/develop/ui/compose/system/system-bars). Em versões com barras transparentes, o fundo é fornecido pelo conteúdo da tela; nas anteriores, pela cor da janela.

Validação: temas compilados e vinculados pelo AAPT2 com Android 36/AndroidX SplashScreen 1.0.1; chamadas reais de janela e transição Compose compiladas isoladamente; tema/componentes compartilhados compilados; análise sintática dos arquivos Kotlin alterados sem erros. Não foi executado um novo build completo nem teste em dispositivo: permanece o bloqueio de resolução do plugin Android Gradle registrado na entrega anterior. Conferir o resultado no APK, tanto por gestos quanto com três botões.
