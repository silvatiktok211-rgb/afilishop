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
import com.afilishop.app.model.PhotoAlbum
import kotlin.math.roundToInt

/**
 * Prepara a mídia final antes do upload.
 *
 * - Todo vídeo publicado é normalizado para H.264/AAC antes do upload.
 * - Fotos: fallback compatível para até 35 quadros, com 6s por foto.
 *   O Android mostra os JPEGs em carrossel manual, independente deste MP4.
 * - Som reutilizado: usa a faixa de áudio de outro vídeo e remove o áudio original,
 *   produzindo um novo MP4 local antes do upload.
 *
 * H.264/AAC evita que vídeos HEVC/H.265 ou codecs específicos de aparelhos novos
 * falhem em celulares Android mais antigos ou com decodificadores limitados.
 */
@OptIn(UnstableApi::class)
object PublishMediaComposer {
    private const val COMPRESSION_TRIGGER_BYTES = 20L * 1024L * 1024L
    // Native pages retain JPEG quality. This compatibility-only MP4 must fit
    // the existing 40 MB upload ceiling even for a 35-photo / 210s album.
    private const val PHOTO_COMPATIBILITY_BITRATE = 1_000_000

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
        val sourceSize = if (isImage) null else runCatching {
            context.contentResolver.openAssetFileDescriptor(sourceUri, "r")
                ?.use { descriptor -> descriptor.length.takeIf { it >= 0 } }
        }.getOrNull()
        val shouldCompress = !isImage && (sourceSize == null || sourceSize > COMPRESSION_TRIGGER_BYTES)
        val videoBitrate = if (shouldCompress) cameraVideoExportBitrate(videoDurationMs(context, sourceUri)) else null
        val videoPresentation = videoBitrate?.let {
            scaledPresentation(context, sourceUri, cameraVideoExportShortSide(it))
        }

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
                } else if (videoPresentation != null) {
                    setEffects(Effects(emptyList(), listOf(videoPresentation)))
                }
                if (audioUrl != null || isImage) setRemoveAudio(true)
            }
            .build()
        }
        var finished = false

        val transformerBuilder = Transformer.Builder(context)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
        if (shouldCompress || isImage) {
            transformerBuilder.setEncoderFactory(
                DefaultEncoderFactory.Builder(context)
                    .setRequestedVideoEncoderSettings(
                        VideoEncoderSettings.Builder()
                            .setBitrate(if (isImage) PHOTO_COMPATIBILITY_BITRATE else requireNotNull(videoBitrate))
                            .build(),
                    )
                    .build(),
            )
        }

        val transformer = transformerBuilder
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

    private fun videoDurationMs(context: Context, uri: Uri): Long? = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        } finally {
            retriever.release()
        }
    }.getOrNull()

    private fun scaledPresentation(context: Context, uri: Uri, targetShortSide: Int): Presentation? {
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
        if (shortSide <= targetShortSide) return null

        val scale = targetShortSide.toFloat() / shortSide.toFloat()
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

