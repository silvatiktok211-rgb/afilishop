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
