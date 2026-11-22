package com.afilishop.app.media

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import java.io.File
import kotlin.math.roundToInt

/**
 * Prepara a mídia final antes do upload.
 *
 * - Vídeo já leve: mantém o arquivo original para evitar perda desnecessária.
 * - Vídeo pesado: converte para H.264 com resolução adaptativa de até ~720p.
 * - Foto: transforma em um clipe vertical estático de 6s.
 * - Som reutilizado: usa a faixa de áudio do vídeo escolhido e remove o áudio original.
 */
@OptIn(UnstableApi::class)
object PublishMediaComposer {
    private const val PHOTO_DURATION_MS = 6_000L
    private const val COMPRESSION_TRIGGER_BYTES = 20L * 1024L * 1024L
    private const val TARGET_VIDEO_BITRATE = 3_000_000
    private const val TARGET_SHORT_SIDE = 720

    fun prepare(
        context: Context,
        sourceUri: Uri,
        sourceMimeType: String,
        reusedAudioVideoUrl: String?,
        onResult: (Result<Uri>) -> Unit,
    ) {
        val isImage = sourceMimeType.startsWith("image/")
        val audioUrl = reusedAudioVideoUrl?.takeIf { it.isNotBlank() }
        val sourceSize = runCatching {
            context.contentResolver.openAssetFileDescriptor(sourceUri, "r")
                ?.use { descriptor -> descriptor.length.takeIf { it >= 0 } }
        }.getOrNull()
        val shouldCompress = !isImage &&
            audioUrl == null &&
            (sourceSize == null || sourceSize > COMPRESSION_TRIGGER_BYTES)

        // Arquivos que já chegam leves não são recomprimidos.
        if (!isImage && audioUrl == null && !shouldCompress) {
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

        val videoEffects = if (!isImage) {
            scaledPresentation(context, sourceUri)?.let(::listOf).orEmpty()
        } else {
            emptyList()
        }

        val visualItem = EditedMediaItem.Builder(visualMediaItem)
            .apply {
                if (isImage) setFrameRate(30)
                if (audioUrl != null) setRemoveAudio(true)
                if (videoEffects.isNotEmpty()) {
                    setEffects(Effects(emptyList(), videoEffects))
                }
            }
            .build()

        val encoderFactory = DefaultEncoderFactory.Builder(context)
            .setRequestedVideoEncoderSettings(
                VideoEncoderSettings.Builder()
                    .setBitrate(TARGET_VIDEO_BITRATE)
                    .build(),
            )
            .build()

        val transformer = Transformer.Builder(context)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setEncoderFactory(encoderFactory)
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

    private fun scaledPresentation(context: Context, uri: Uri): Presentation? {
        val dimensions = runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val width = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                    ?.toIntOrNull()
                val height = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    ?.toIntOrNull()
                if (width == null || height == null || width <= 0 || height <= 0) null
                else width to height
            } finally {
                retriever.release()
            }
        }.getOrNull() ?: return null

        val (width, height) = dimensions
        val shortSide = minOf(width, height)
        if (shortSide <= TARGET_SHORT_SIDE) return null

        val scale = TARGET_SHORT_SIDE.toFloat() / shortSide.toFloat()
        val targetWidth = even((width * scale).roundToInt())
        val targetHeight = even((height * scale).roundToInt())

        return Presentation.createForWidthAndHeight(
            targetWidth,
            targetHeight,
            Presentation.LAYOUT_SCALE_TO_FIT,
        )
    }

    private fun even(value: Int): Int = (value.coerceAtLeast(2) / 2) * 2
}
