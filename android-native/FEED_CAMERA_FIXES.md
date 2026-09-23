# Feed de vídeos e câmera — 23/09/2026

Branch de teste: `feat/smart-app-safe-2026-09-19`.
Codemagic: `afilishop-native-preview` (AfiliShop Android - APK de teste seguro).

## Alterações

- O player do feed mantém os controles nativos ocultos, inclusive depois de
  anexar a view ou tocar no vídeo. A camada Compose controla pausa, curtida e
  ações; a barra nativa não é reativada sobre o nome ou o disco.
- Cada página recorta seu próprio conteúdo. O vídeo usa `TextureView` para
  respeitar o recorte e as transformações dentro do pager. O fundo ampliado com
  a prévia foi removido. Vídeos de outras proporções usam fundo preto.
- Pinça amplia a imagem do feed de 1 a 4 vezes. Nome e ações ficam fixos.
  Enquanto ampliado, arrastar move a imagem; `Redefinir` ou voltar a 1x libera
  a rolagem. O avanço automático fica suspenso durante o zoom.
- Flash de vídeo aciona a lanterna da câmera sem depender de `ImageCapture`,
  que existe somente no modo foto. O resultado assíncrono é verificado.
- Captura aceita pinça e controle deslizante dentro dos limites de zoom que a
  câmera informa. Flash e zoom também podem ser alterados durante a gravação.
- A abertura tenta resoluções disponíveis, o padrão CameraX e outras câmeras
  quando uma combinação não aceita a vinculação. Foto e vídeo continuam usando
  apenas os componentes necessários para cada modo.
- Cada sessão libera seus componentes ao trocar modo, sair da captura ou abrir
  a câmera externa. Encerrar a mesma sessão duas vezes não interfere na nova.
- Permissões são conferidas ao retornar das configurações. Erros de abertura,
  câmera ocupada ou bloqueada oferecem recuperação em vez de afirmar que o
  aparelho é incompatível. Há limite de espera e botão para tentar novamente.
- A câmera instalada no aparelho pode ser usada como alternativa. Ela recebe
  uma URI temporária via FileProvider; captura concluída segue para a prévia
  existente, e arquivos cancelados são removidos.

Flash físico e limites de zoom dependem da câmera selecionada. As tentativas
de resolução cobrem erros de vinculação; erros posteriores de abertura também
podem exigir nova tentativa ou a câmera do aparelho.

## Verificação

- `git diff --check`: passou.
- XMLs Android: 22 arquivos analisados sem erro de sintaxe.
- Verificações de preservação de recursos do `codemagic.yaml`: passaram.
  A presença de `afilishop_bootstrap.json` foi excluída somente da execução
  local, pois esse arquivo é gerado por uma etapa anterior do Codemagic.
  O workflow não foi alterado.
- Adicionados testes JUnit para limites, deslocamento, retorno a 1x, gestos
  inválidos e redimensionamento do zoom do feed.
- Compilação e testes JUnit ainda não executados: o wrapper não conseguiu
  baixar Gradle 8.11.1 (`Network is unreachable`). Lint e APK dependem de uma
  nova execução do Codemagic.

## Conferência no APK

1. Abrir vídeos claros, escuros, verticais e horizontais. Tocar para pausar,
   curtir e alternar páginas lentamente e rapidamente: conferir nome/disco
   visíveis e ausência de imagem vazando fora da página, inclusive no Android 14.
2. Ampliar com dois dedos, mover a imagem, reduzir e usar `Redefinir`.
   Conferir pausa, curtida e rolagem normal após voltar a 1x.
3. Na câmera traseira, alternar lanterna antes e durante a gravação; parar e
   conferir a prévia. Em foto, testar flash desligado, automático e ligado.
4. Trocar câmera e modo repetidamente, abrir a galeria, sair e voltar. Conferir
   que a câmera e a lanterna são liberadas. Testar zoom por pinça e controle.
5. Negar permissão, permitir nas configurações e retornar. Testar câmera
   temporariamente ocupada, nova tentativa e captura/cancelamento pela câmera
   do aparelho, incluindo retorno depois de recriação da atividade.
6. Executar em um aparelho de entrada para avaliar fluidez e consumo com
   TextureView; manter a política existente de pré-carregamento limitado.

Sem mudanças em dependências, banco, autenticação, pagamentos ou workflow.
