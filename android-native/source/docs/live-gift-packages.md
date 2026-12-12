# Pacotes de presentes — AfiliShop 1.4.24 (45)

A live, a carteira e o RPC de envio existentes continuam sendo a autoridade de saldo/preço. Não criar um segundo débito. O catálogo do servidor deve cadastrar id, name, cost_points, image_url e video_url; para pacotes novos, video_url é a URL HTTPS pública, imutável e versionada de config.json. Não usar URL assinada de um único arquivo: os irmãos precisam ser acessíveis. Publicar os arquivos no storage/CDN e ativar a linha somente depois da validação. Não incluir segredos. Não sobrescrever uma versão publicada.

```
gifts/<id>/v1/
  config.json
  icon.png
  gift.vap.mp4  OU gift.svga
  gift_lite.vap.mp4 OU gift_lite.svga (opcional)
```

```json
{"id":"ID-DA-LINHA-DO-CATALOGO","name":"Castelo","priceCoins":1000,"durationMs":6500,"type":"grande","canvas":{"width":720,"height":704},"area":"inferior","hasAudio":true,"version":1,"animation":"gift.vap.mp4","lite":"gift_lite.vap.mp4"}
```

Tipos: pequeno, medio, grande, premium. Áreas: inferior, centro, tela_inteira (somente premium). Pequeno pode omitir animation. ID e preço devem coincidir com o catálogo; a configuração de arte não pode alterar a cobrança. Nome cadastrado deve coincidir com o manifesto. O catálogo usa nome/preço do manifesto validado contra o ID e preço do servidor, e o ícone local quando disponível. A cobrança continua usando o catálogo do servidor. Manifesto/ícone são pré-carregados antes das animações. VAP precisa conter a caixa vapc e regiões RGB/alfa corretas, áudio AAC embutido; MP4 H.264 comum não serve. SVGA 2.x com áudio interno e uma execução. Ícone PNG RGBA quadrado. Arquivo leve preserva timing, alfa e áudio. Limite de animação 40 MiB e manifesto 32 KiB. Cache por URL versionada; mídia legada de presente sem manifesto cai para banner, boas-vindas antigas permanecem.

## Contrato de arte (a outra IA produz)
Grande: área inferior de 55% da sala; projetar canvas proporcional à faixa, manter 45% superiores fora da animação. Dentro da cena alfa 255 no corpo, somente borda superior irregular com alfa suave. Não aplicar alpha global no pico. Primeiro e último quadros alfa zero, entrada animada de baixo e saída dissolvida na arte. Nada de matte preto nem retângulo. O player não inventa névoa ou corrige um arquivo sem alfa. Premium pode usar toda a sala no pico. Não embutir textos de interface.

## Aceitação manual — ainda não executada
1. Publicar pacote de teste e cadastrar catálogo correspondente; abrir duas contas em uma sala.
2. Confirmar ícone/nome/preço, saldo, envio e recebimento por realtime; repetir mesmo presente/sender e conferir contador sem remontar player; enviar caro durante outro e conferir prioridade após terminar.
3. Capturar quadros de entrada, pico e saída (em player de inspeção, ou gravação quadro a quadro); comparar vídeo real do host acima, opacidade do corpo, somente borda superior dissolvida, ausência de preto/retângulo, chat e controles legíveis e tocáveis.
4. Tocar na área do presente/banner; só a visualização local deve terminar. Verificar mudo, áudio sincronizado, atenuação durante pico e restauração, segundo plano e saída da sala.
5. Reabrir sala e inspecionar tráfego; nenhum novo download de pacote em cache; testar aparelho low-RAM, download interrompido, arquivo inválido e nova versão. Verificar ambos os SDKs em ARM32/ARM64.
6. Testar presentes pequenos sem animação, médios, grandes e premium. Não publicar/compilar antes de autorização.

Limitação do VAP 2.0.28: mudo antes de iniciar é suportado; se o usuário silenciar um VAP sonoro durante execução, a visualização é dispensada localmente sem reiniciar. O SVGA ajusta o volume diretamente. O player tem watchdog de 45 segundos incluindo espera por cache/download.

## Validação e exportação — revisão técnica

- VAP aberto 2.0.28 (MIT, Maven Central), não o VAP Pro atual que exige licença. SVGA 2.6.1 permanece fixado (projeto arquivado). Não trocar dependências automaticamente.
- Exportar PNG RGBA ou vídeo mestre com alfa real e áudio; empacotar com a ferramenta oficial Tencent VAP (não apenas renomear MP4). Usar VAP 2 autônomo, sem recursos VAPX externos, H.264 AVC com áudio AAC se declarado, sem rotação. Preservar o MP4 final byte a byte no CDN: transcodificação pode remover vapc. O tamanho declarado canvas é a área RGB, não a largura do vídeo empacotado. Versão lite mantém proporção, tempo e áudio; recomendamos 540–720 px e 24/30 fps, 30 s no máximo. Para borda fina e realista, testar alpha scale 1; 0.5 reduz tamanho mas pode perder detalhes.
- O app valida estrutura MP4, vapc, retângulos RGB/alfa sem sobreposição, dimensões, codec e trilhas. SVGA 2.x deve ser protobuf zlib (não ZIP legado), até 64 MiB expandido. Ícone PNG quadrado de até 1024 px com alfa. Estes controles rejeitam arquivos incompatíveis; não comprovam qualidade visual do alfa, que ainda precisa ser conferida em quadros reais.
- Novos manifestos devem incluir sha256 de icon.png, animation e lite (se presente); manifestos antigos sem hashes permanecem compatíveis. Gerar hashes após finalizar a exportação. Campos opcionais peakStartMs e peakEndMs definem o pico de áudio em milissegundos; padrão 25%–75%. A atenuação acompanha os quadros, não um cronômetro separado.
- Não sobrescrever uma pasta vN. A URL deve terminar em /vN/config.json, com N igual a version. O cache agrupa solicitações do mesmo pacote, permite duas transferências simultâneas, verifica bytes e hashes, usa arquivo parcial e rename; se uma variante falhar na validação/download tenta a outra. A memória/disco do Android podem limpar cache, nesse caso baixará novamente. Falha de reprodução ainda vira banner/chat, sem tentar cobrar outra vez.
- FIT_CENTER preserva proporção e a borda transparente; para preencher a faixa inferior, entregar canvas adequado ao tamanho da faixa (por exemplo, em tela 1080×1920, aproximadamente 1080×1056). Em telas de outra proporção pode sobrar espaço transparente; não esticar ou cortar a névoa. A câmera continua em TextureView e a animação usa TextureView não opaca.

Referências: https://github.com/Tencent/vap/tree/Android2.0.28/Android ; https://github.com/Tencent/vap/tree/Android2.0.28/tool ; https://central.sonatype.com/artifact/io.github.tencent/vap ; https://github.com/svga/SVGAPlayer-Android ; https://developer.android.com/reference/android/view/TextureView ; https://api-ref.agora.io/video-sdk/android/4.x/API/class_irtcengine.html .

## Publicação sem novo APK

Depois de validar os players no dispositivo, cada novo presente é publicado apenas no servidor: gerar UUID da linha de live_gifts, exportar animação válida, criar icon.png e config.json com o mesmo UUID/preço, calcular hashes, subir os três arquivos para uma pasta HTTPS pública versionada e inserir/ativar a linha do catálogo existente. Não é necessário incluir a animação no APK. O catálogo recarrega na entrada da live, ao abrir a loja e quando chega um evento de presente desconhecido. Usar endereço público estável para o pacote, não URL assinada temporária nem vídeo MP4 comum; não tornar um bucket privado inteiro público. A imagem deve ser pública ou resolvível pelo fluxo existente. Alteração de preço/arte exige novo manifesto/versionamento e atualização coerente da linha. Limite atual do catálogo: 60 presentes ativos. O envio e a cobrança continuam no endpoint existente.

## Modo cinematográfico MP4 comum (live solo)

Novo modo opt-in: `animation: "gift.mp4"` e opcional `lite: "gift_lite.mp4"`, tipo grande ou premium, area inferior. MP4 H.264/AAC, sem rotação, 1–15 s, até 1920 px por dimensão, hashes SHA-256 obrigatórios. O canvas é a resolução original, por exemplo 960×1280 (3:4 vertical), com lite de mesma proporção. Preferir 3:4 para ocupar melhor a live. Arquivos VAP/SVGA continuam no modo anterior. Os trechos acima sobre alfa de autoria e área 55% referem-se aos formatos anteriores.

O viewport cinematográfico fica limitado aos 65% inferiores da sala; o vídeo é centralizado, encaixado sem deformação ou recorte e ancorado no rodapé. A máscara GPU suaviza o topo nos primeiros 15/65 da altura efetiva e as bordas laterais em 2,5% (sem pintar preto). O ator deve ficar abaixo da faixa superior de transição: a máscara não faz segmentação de personagem. Entrada/saída de 300 ms no tempo de reprodução, sem loop. O chat mantém a mesma lista/posição e continua recebendo e enviando mensagens; reduz a altura máxima somente quando o primeiro quadro aparece, restaurando ao terminar, dispensar, falhar ou sair. A câmera e a cobrança permanecem independentes. Sem alteração no catálogo até teste autorizado.

Aceitação obrigatória em APK futuro: Android com Agora ativo, câmera solo, MP4 3:4 de 10 s, aparelhos de diferentes proporções e versões, verificar composição real da TextureView/máscara (sem preto), chat durante o presente e após fim/erro/mudo/saída, desempenho, áudio e regressão VAP/SVGA. A implementação ainda não foi compilada ou testada em aparelho.
