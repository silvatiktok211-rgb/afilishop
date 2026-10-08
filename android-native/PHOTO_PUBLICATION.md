# Histórico: publicações de até cinco fotos e recorte

Este documento registra a implementação anterior. O fluxo atual, com até 35 fotos,
preview limpo e seleção ordenada, está em [PHOTO_CAROUSEL_FLOW.md](PHOTO_CAROUSEL_FLOW.md).

Branch de teste: `feat/smart-app-safe-2026-09-19`.

## Fluxo

- A Galeria aceita de uma a cinco fotos, ou um único vídeo. Seleções mistas e
  excesso de arquivos são recusados antes de preparar ou enviar conteúdo.
  O limite também é conferido no retorno do seletor, pois o fallback do Android
  para documentos pode ignorar o limite solicitado ao sistema.
- A prévia permite deslizar entre fotos, adicionar, remover e mudar a ordem.
  Uma foto tirada pela câmera usa o mesmo editor; voltar à câmera permite
  acrescentar outra foto ao rascunho existente, até o limite de cinco.
- `Cortar foto` abre o editor individual: arrastar o centro move a seleção;
  arrastar os cantos altera o recorte. Formatos Livre, 9:16, 4:5 e 1:1,
  restauração do original, Aplicar e Cancelar.
- O recorte usa coordenadas relativas à imagem já orientada. A cópia publicada
  é preparada em 1080 × 1920, sem esticar a área escolhida. O espaço restante
  recebe um fundo suave produzido somente a partir da área recortada.
  A foto original da galeria não é sobrescrita.
- Decodificação, correção EXIF e geração de JPEG ocorrem fora da thread da UI,
  uma foto por vez, com limite de resolução para controlar memória.
- O feed nativo apresenta páginas horizontais com indicador `1/5` e mantém
  ações, produto, curtidas, comentários e zoom. O MP4 fornece o áudio sem
  decodificar o vídeo por trás das fotos.

## Armazenamento e compatibilidade

O banco já armazena `video_url` e `thumbnail_url`. A implementação mantém esse
contrato e usa um conjunto de arquivos versionado no bucket existente `videos`:

```text
<user-id>/posts/photos-v1-<quantidade>-<uuid>/1.jpg
<user-id>/posts/photos-v1-<quantidade>-<uuid>/2.jpg
<user-id>/posts/photos-v1-<quantidade>-<uuid>/video.mp4
```

As imagens continuam até a quantidade indicada, de 1 a 5. `PhotoAlbum` é o
único ponto que cria/reconhece esse formato e deriva URLs e caminhos. Outros
endereços e versões desconhecidas seguem como vídeos normais. Não há busca
adicional de um manifesto ou mudança de esquema, RLS ou políticas de storage.

O MP4 H.264/AAC contém todas as fotos na ordem final, seis segundos por foto,
em 720 × 1280. Ele mantém a publicação reproduzível no site e em aplicativos
antigos que não reconheçam o álbum. A primeira foto fornece a miniatura.

Somente depois de enviar todos os JPEGs e o MP4 o fluxo existente cria a
publicação. Falhas e cancelamentos tentam remover os arquivos enviados pela
tentativa, com tempo limitado; falhas de rede durante a limpeza podem deixar
arquivos órfãos. Remover o rascunho ou excluir uma publicação própria conhecida
remove também os arquivos do conjunto. Depois que o registro começa a ser
criado, a interface mostra `Publicando…` e não oferece cancelamento enganoso.

Álbuns usam o UUID do conjunto como chave primária da publicação e ignoram
conflitos sem atualizar registros existentes. O envio é confirmado por uma
leitura do mesmo ID, autor e URL. Repetir uma tentativa com o mesmo conjunto
reutiliza os arquivos e o ID. Se houve tentativa de gravar o registro e a
resposta é incerta, descartar/editar o rascunho preserva os arquivos remotos
para não apagar imagens de uma publicação que pode já ter sido criada.

## Verificação e limites

- Regras de preservação do Codemagic, 22 XMLs e `git diff --check`: passaram.
  Apenas a presença do snapshot gerado pelo próprio Codemagic foi excluída
  da execução local das verificações; o workflow permanece igual.
- Incluídos dez testes JUnit para geometria do recorte, formatos, movimentos
  extremos, limite de fotos, URLs antigas e reconhecimento do conjunto.
- APIs de seleção múltipla e Media3 conferidas na documentação oficial e no
  código da versão Media3 1.6.1 usada pelo aplicativo.
- JUnit, lint, compilação Android, upload real e gestos no aparelho ainda
  precisam de validação no Codemagic/APK. Este ambiente não possui o SDK ou
  Gradle instalados, e o download do Gradle estava bloqueado por rede.

Conferir no APK: 1 e 5 fotos; seleção maior que 5 pelo seletor de documentos;
foto de câmera e de galeria com EXIF; recorte livre e formatos fixos; aplicar
e cancelar; reordenar/remover/adicionar; áudio; produto; falha e cancelamento
de upload; feed, perfil e salvos; reabertura e compatibilidade com vídeos
anteriores. Fotos já publicadas antes desta versão continuam como vídeos.

Os arquivos do álbum são públicos como os vídeos já publicados. A remoção de
arquivos depois da exclusão não elimina eventuais cópias em cache ou downloads.
