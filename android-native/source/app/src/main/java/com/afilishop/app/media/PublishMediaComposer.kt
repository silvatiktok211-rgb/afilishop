package com.afilishop.app.media

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import java.io.File

/**
 * Prepara a mídia final antes do upload.
 *
 * - Vídeo sem som reutilizado: mantém o arquivo original, sem transcodificar.
 * - Foto: transforma em um clipe vertical estático de 6s.
 * - Som reutilizado: usa a faixa de áudio de outro vídeo e remove o áudio original,
 *   produzindo um novo MP4 local antes do upload.
 */
@OptIn(UnstableApi::class)
object PublishMediaComposer {
    private const val PHOTO_DURATION_MS = 6_000L

    fun prepare(
        context: Context,
        sourceUri: Uri,
        sourceMimeType: String,
        reusedAudioVideoUrl: String?,
        onResult: (Result<Uri>) -> Unit,
    ) {
        val isImage = sourceMimeType.startsWith("image/")
        val audioUrl = reusedAudioVideoUrl?.takeIf { it.isNotBlank() }

        if (!isImage && audioUrl == null) {
            onResult(Result.success(sourceUri))
            return
        }

        val output = File(
            context.cacheDir,
            "afilishop_publish_${System.currentTimeMillis()}.mp4",
        ).apply { if (exists()) delete() }

        val visualMediaItem = if (isImage) {
            MediaItem.Builder()
                .setUri(sourceUri)
                .setImageDurationMs(PHOTO_DURATION_MS)
                .build()
        } else {
            MediaItem.fromUri(sourceUri)
        }

        val visualItem = EditedMediaItem.Builder(visualMediaItem)
            .apply {
                if (isImage) setFrameRate(30)
                if (audioUrl != null) setRemoveAudio(true)
            }
            .build()

        val transformer = Transformer.Builder(context)
            .addListener(
                object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        onResult(Result.success(Uri.fromFile(output)))
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException,
                    ) {
                        runCatching { output.delete() }
                        onResult(Result.failure(exportException))
                    }
                },
            )
            .build()

        runCatching {
            if (audioUrl == null) {
                transformer.start(visualItem, output.absolutePath)
            } else {
                val visualSequence = EditedMediaItemSequence(visualItem)
                val audioItem = EditedMediaItem.Builder(MediaItem.fromUri(audioUrl))
                    .setRemoveVideo(true)
                    .build()
                val audioSequence = EditedMediaItemSequence(listOf(audioItem), true)
                val composition = Composition.Builder(visualSequence, audioSequence).build()
                transformer.start(composition, output.absolutePath)
            }
        }.onFailure { error ->
            runCatching { output.delete() }
            onResult(Result.failure(error))
        }
    }
}
