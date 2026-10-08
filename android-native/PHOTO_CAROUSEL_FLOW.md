# Postagem de fotos com carrossel manual

Branch: `test/android-1-4-24-no-age-gate`. Implementado no Android existente usando o mesmo storage e banco Lovable. A alteração de fotos usa o contrato atual, sem migration, SDK novo ou mudança de navegação.

## Fluxo completo

1. A galeria usa `PickMultipleVisualMedia(35)` com `setOrderedSelection(true)`. O app mantém a sequência retornada; não ordena por nome, data ou URI. Aceita uma a 35 fotos. Seleções mistas de fotos/vídeos são recusadas. O fluxo de vídeo existente continua aceitando um vídeo.
2. `handleGallerySelection` lê MIME e metadados em `Dispatchers.IO`. `importPhotos` prepara uma foto por vez, com progresso e cancelamento. Uma seleção com erro preserva o rascunho anterior. Duplicatas conservam a primeira ocorrência; adicionar fotos mantém as anteriores em sua posição.
3. `PhotoProcessor` decodifica e orienta a foto, aplica somente um recorte escolhido manualmente, quando houver, e grava uma cópia JPEG. O original da galeria permanece intacto. A cópia preserva sua proporção: não recebe o antigo fundo desfocado nem um canvas fixo de 1080 × 1920.
4. `PhotoDraftPreview` usa `HorizontalPager` e `ContentScale.Fit` dentro de uma área preferencial 9:16 que cabe na tela. A imagem inteira se encaixa proporcionalmente. A área livre usa preto. Navegação por swipe manual, com indicador `1/35`, sem timer, filtro ou zoom forçado.
5. Os controles permitem mover antes/depois, remover ou adicionar fotos. O movimento usa o ID da foto, evitando índices antigos em cliques rápidos. A foto movida continua selecionada; remover mostra a vizinha. O recorte manual já existente continua opcional.
6. Ao confirmar, o app copia a ordem final para um snapshot. Envia sequencialmente `1.jpg`, `2.jpg`, …, `35.jpg`; a primeira vira a miniatura. Cria o registro somente após enviar o conjunto completo.
7. `PhotoAlbum` reconhece o conjunto e fornece a lista em ordem numérica ao carrossel do feed, cujas páginas avançam pelo dedo, independentemente do áudio.

Sem um Photo Picker compatível, o seletor antigo de documentos não garante a ordem de uma seleção múltipla. Nesses aparelhos a adição é individual, pelo mesmo fluxo de galeria e botão de adicionar do preview, preservando a ordem escolhida. Quando resta espaço para uma foto, a seleção também é individual.

## Formato, orientação e proporção

JPEG, PNG e WebP usam os decodificadores do Android. HEIC/HEIF usa `ImageDecoder` quando o aparelho tem suporte; a implementação verifica esse suporte e mostra uma mensagem pedindo JPEG, PNG ou WebP quando indisponível. Não foi incluído um decoder externo.

Android 9+ usa `ImageDecoder`, alocação por software e resolução limitada. Android 8 usa `BitmapFactory` com amostragem e correção das oito orientações EXIF. O decoder informa o MIME real, e as dimensões são lidas após orientar a imagem. `PhotoDraft` guarda MIME, largura e altura da cópia, ID, URI original, URI preparada e recorte. Os novos campos são opcionais para ler rascunhos antigos.

A decodificação limita a maior dimensão a 2048 pixels. `fittedPhotoSize` limita a cópia a 1080 × 1920 preservando a proporção, sem ampliar fotos menores ou cortar para 9:16. As dimensões finais têm apenas arredondamento de pixel. JPEG é salvo com qualidade 93; transparência é composta sobre preto porque JPEG não guarda alpha. Não há filtro, embelezamento ou fundo derivado da foto.

Metadados, permissões persistentes de URI, decodificação, JPEG e upload ficam fora da thread de UI. Bitmaps são reciclados a cada foto, sem manter 35 imagens decodificadas simultaneamente.

| Entrada orientada | JPEG preparado | Enquadramento |
|---|---|---|
| 2160 × 3840 | 1080 × 1920 | Retrato 9:16 |
| 4000 × 3000 | 1080 × 810 | Paisagem 4:3 completa |
| 3000 × 4000 | 1080 × 1440 | Retrato 3:4 completo |
| 4000 × 4000 | 1080 × 1080 | Quadrada completa |
| 320 × 240 | 320 × 240 | Sem ampliação na cópia |

## Código do preview

O componente completo, incluindo a área 9:16 adaptativa, indicador e edição, está em `source/app/src/main/java/com/afilishop/app/ui/components/PhotoDraftPreview.kt`. Seu trecho real de renderização:

```kotlin
HorizontalPager(
    state = pager,
    key = { photos[it].id },
    userScrollEnabled = photos.size > 1,
    modifier = Modifier.fillMaxSize().testTag("photo-draft-pager"),
) { page ->
    AsyncImage(
        model = photos[page].frameUri,
        contentDescription = "Foto ${page + 1} de ${photos.size}",
        contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxSize(),
    )
}
```

O único ajuste programático usa `scrollToPage`, sem animação, depois de remover/reordenar para manter a foto certa em foco. Swipes são a navegação normal; não há avanço automático.

## Estrutura e envio ao backend existente

O banco já usa `social_videos`, `video_url`, `thumbnail_url`, autor, descrição, categoria e produto. O post de fotos usa um conjunto versionado no bucket `videos`:

```text
<autor>/posts/photos-v1-<quantidade>-<uuid-do-post>/1.jpg
<autor>/posts/photos-v1-<quantidade>-<uuid-do-post>/2.jpg
...
<autor>/posts/photos-v1-<quantidade>-<uuid-do-post>/video.mp4
```

Um registro de duas fotos, simplificado aos campos relevantes:

```json
{
  "id": "<uuid-do-post>",
  "user_id": "<autor>",
  "video_url": "<url-publica>/videos/<autor>/posts/photos-v1-2-<uuid-do-post>/video.mp4",
  "thumbnail_url": "<url-publica>/videos/<autor>/posts/photos-v1-2-<uuid-do-post>/1.jpg",
  "description": "Descrição da publicação",
  "is_active": true
}
```

`PhotoAlbum` deriva `imageUrls = [1.jpg, 2.jpg, ..., N.jpg]` pelo número no conjunto. Essa lista é uma estrutura do cliente, não uma coluna nova. Dimensões/proporção vêm dos JPEGs. Conjuntos anteriores de uma a cinco fotos continuam reconhecidos, e agora o limite é 35.

A ordem de upload em `AfiliShopViewModel.uploadPhotoAlbum`:

```kotlin
val orderedFrames = frames.toList()
val directory = PhotoAlbum.storageDirectory(userId, orderedFrames.size)
val imagePaths = PhotoAlbum.imagePaths(directory, orderedFrames.size)
val images = orderedFrames.mapIndexed { index, uri ->
    // Executado sequencialmente na coroutine de upload.
    repository.uploadObject("videos", imagePaths[index], uri, "image/jpeg")
        ?: error("Não foi possível enviar uma das fotos.")
}
```

O método real também verifica a sessão entre envios, registra os arquivos tentados e faz limpeza em falha/cancelamento. `publishPhotoAlbum` usa o UUID do conjunto como chave primária, ignora duplicatas sem sobrescrever registros e confirma autor/ID/URL por leitura. Resposta incerta após tentar gravar o registro preserva os arquivos para repetição idempotente. Falha de rede na limpeza pode deixar arquivos órfãos.

O MP4 do contrato atual permanece como fallback do site e de APKs antigos, com a ordem final, seis segundos por foto e áudio escolhido quando houver. As fotos se encaixam sobre preto. O bitrate de vídeo do fallback passa a 1 Mbps, em 720 × 1280, para reduzir o risco de ultrapassar o limite existente de 40 MB com 35 fotos (210 segundos). O tamanho real é validado antes do upload. JPEGs nativos mantêm qualidade 93. A exportação é assíncrona, mas publicar muitas fotos pode demorar mais.

Fotos antigas com o fundo embutido no JPEG continuam iguais: o conjunto publicado não contém os originais. A preparação limpa se aplica às fotos preparadas por esta versão.

## Arquivos e validação

| Arquivo | Responsabilidade |
|---|---|
| `ui/screens/UploadScreen.kt` | Seletores ordenados, fallback individual, importação em IO, progresso e ações |
| `ui/components/PhotoDraftPreview.kt` | Preview limpo, swipe, indicador e foco após editar |
| `media/PhotoProcessor.kt` | Decoder, EXIF, MIME real e JPEG sem fundo automático |
| `media/PhotoLayout.kt` | Dimensões proporcionais, ordem de adição e movimento por ID |
| `media/PhotoCrop.kt` | Metadados do rascunho compatíveis com estados anteriores |
| `model/PhotoAlbum.kt` | Até 35 fotos, caminhos numéricos e reconhecimento |
| `ui/AfiliShopViewModel.kt` | Snapshot e upload sequencial na ordem final |
| `media/PublishMediaComposer.kt` | MP4 de compatibilidade com bitrate limitado |

Suíte local: **190 testes Android, 189 aprovados e 1 ignorado por snapshot opcional já ausente**. Os 12 testes adicionais de ordem, proporção e estrutura passaram. Views e ranking anteriores também passaram.

`testDebugUnitTest`, `lintDebug` e `compileDebugAndroidTestKotlin` passaram: **zero erros de lint**, 88 avisos e 6 hints. A compilação dos testes de interface também inclui uma atualização mecânica de `MessageLayoutUiTest`: fornecer os parâmetros `onDeleted` e `recording` que a UI de chat já exigia. Não houve mudança no comportamento do chat nesta entrega.

Incluídos testes de dispositivo para swipe sem avanço por tempo, foco depois de editar, dimensões/pixels de JPEG/PNG/WebP sem backdrop e EXIF. Eles precisam de aparelho/emulador para executar. Esta sessão não tem dispositivo conectado nem emulador instalado; gestos reais, HEIC do aparelho, exportação longa e upload no backend hospedado ainda precisam ser verificados no APK. Nenhum build do Codemagic foi disparado nesta entrega.

Documentação primária consultada:

- TikTok: `https://support.tiktok.com/en/using-tiktok/creating-videos/making-a-post` (35 fotos e swipe).
- AndroidX: `https://developer.android.com/reference/kotlin/androidx/activity/result/PickVisualMediaRequest.Builder` (seleção ordenada; API conferida no Activity 1.10.1 instalado).
- Android: `https://developer.android.com/media/platform/supported-formats` (JPEG/PNG/WebP e HEIF conforme suporte do aparelho).
