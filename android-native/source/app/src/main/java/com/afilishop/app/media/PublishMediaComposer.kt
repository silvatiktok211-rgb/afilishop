package com.afilishop.app.media

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import java.io.File
import com.afilishop.app.model.PhotoAlbum

/**
 * Prepara a mídia final antes do upload.
 *
 * - Todo vídeo publicado é normalizado para H.264/AAC antes do upload.
 * - Fotos: sequência vertical de até cinco quadros, com 6s por foto.
 * - Som reutilizado: usa a faixa de áudio de outro vídeo e remove o áudio original,
 *   produzindo um novo MP4 local antes do upload.
 *
 * H.264/AAC evita que vídeos HEVC/H.265 ou codecs específicos de aparelhos novos
 * falhem em celulares Android mais antigos ou com decodificadores limitados.
 */
@OptIn(UnstableApi::class)
object PublishMediaComposer {
    fun prepare(
        context: Context,
        sourceUri: Uri,
        sourceMimeType: String,
        reusedAudioVideoUrl: String?,
        photoUris: List<Uri> = emptyList(),
        onResult: (Result<Uri>) -> Unit,
    ): () -> Unit {
        val isImage = sourceMimeType.startsWith("image/")
        val sources = if (isImage) photoUris.ifEmpty { listOf(sourceUri) } else listOf(sourceUri)
        require(!isImage || sources.size in 1..PhotoAlbum.MAX_PHOTOS)
        val audioUrl = reusedAudioVideoUrl?.takeIf { it.isNotBlank() }

        val output = File(
            context.cacheDir,
            "afilishop_publish_${System.currentTimeMillis()}.mp4",
        ).apply { if (exists()) delete() }

        val visualItems = sources.map { uri ->
            val item = if (isImage) {
                MediaItem.Builder().setUri(uri).setImageDurationMs(PhotoAlbum.PHOTO_DURATION_MS).build()
            } else MediaItem.fromUri(uri)
            EditedMediaItem.Builder(item).apply {
                if (isImage) {
                    setFrameRate(30)
                    setEffects(Effects(emptyList(), listOf(
                        Presentation.createForWidthAndHeight(720, 1280, Presentation.LAYOUT_SCALE_TO_FIT),
                    )))
                }
                if (audioUrl != null || isImage) setRemoveAudio(true)
            }
            .build()
        }
        var finished = false

        val transformer = Transformer.Builder(context)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .addListener(
                object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (finished) return
                        finished = true
                        onResult(Result.success(Uri.fromFile(output)))
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException,
                    ) {
                        if (finished) return
                        finished = true
                        runCatching { output.delete() }
                        onResult(Result.failure(exportException))
                    }
                },
            )
            .build()

        runCatching {
            val visualSequence = EditedMediaItemSequence(visualItems)
            if (audioUrl == null) {
                transformer.start(Composition.Builder(visualSequence).build(), output.absolutePath)
            } else {
                val audioItem = EditedMediaItem.Builder(MediaItem.fromUri(audioUrl))
                    .setRemoveVideo(true)
                    .build()
                val audioSequence = EditedMediaItemSequence(listOf(audioItem), true)
                val composition = Composition.Builder(visualSequence, audioSequence).build()
                transformer.start(composition, output.absolutePath)
            }
        }.onFailure { error ->
            if (finished) return@onFailure
            finished = true
            runCatching { output.delete() }
            onResult(Result.failure(error))
        }
        return {
            if (!finished) {
                finished = true
                transformer.cancel()
                output.delete()
            }
        }
    }
}
