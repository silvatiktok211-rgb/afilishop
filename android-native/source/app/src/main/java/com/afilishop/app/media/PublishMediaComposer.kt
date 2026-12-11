package com.afilishop.app.media

import android.content.Context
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
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    private const val COMPRESSION_TRIGGER_BYTES = SmartVideoCompression.MAX_BYTES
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
        val output = File(context.cacheDir, "afilishop_publish_${UUID.randomUUID()}.mp4")
        var finished = false
        var transformer: Transformer? = null
        val scope = CoroutineScope(Dispatchers.Main.immediate)

        fun fail(error: Throwable) {
            if (finished) return
            finished = true
            runCatching { output.delete() }
            onResult(Result.failure(error))
        }

        fun export(info: VideoCompressionProbe.Info, plan: SmartVideoCompression.Plan?, retried: Boolean) {
            if (finished) return
            runCatching {
                if (output.exists() && !output.delete()) error("Não foi possível limpar o arquivo temporário.")
                val presentation = plan?.let { scaledPresentation(info, it.shortSide) }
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
                        } else if (presentation != null) {
                            setEffects(Effects(emptyList(), listOf(presentation)))
                        }
                        if (audioUrl != null || isImage) setRemoveAudio(true)
                    }.build()
                }
                val builder = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                val bitrate = if (isImage) PHOTO_COMPATIBILITY_BITRATE else plan?.bitrate
                if (bitrate != null) builder.setEncoderFactory(
                    DefaultEncoderFactory.Builder(context)
                        .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(bitrate).build())
                        .build(),
                )
                val current = builder.addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (finished) return
                        val size = output.length()
                        if (!isImage && size > SmartVideoCompression.MAX_BYTES && !retried) {
                            val base = runCatching {
                                plan ?: SmartVideoCompression.plan(info.durationMs,
                                    SmartVideoCompression.cappedShortSide(requireNotNull(info.width), requireNotNull(info.height)),
                                    info.fps, info.complexity)
                            }.getOrElse { fail(it); return }
                            // Post rather than starting a new export inside the encoder callback.
                            android.os.Handler(android.os.Looper.getMainLooper()).post {
                                if (!finished) runCatching {
                                    export(info, SmartVideoCompression.retry(base, size), true)
                                }.onFailure { fail(it) }
                            }
                            return
                        }
                        if (size <= 0L || size > SmartVideoCompression.MAX_BYTES) {
                            fail(IllegalArgumentException("Não foi possível preparar um arquivo de até 40 MB. Tente um vídeo mais curto."))
                            return
                        }
                        if (!isImage) {
                            val width = exportResult.width
                            val height = exportResult.height
                            val expectedSide = plan?.shortSide ?: info.shortSide ?: 0
                            if (width <= 0 || height <= 0 ||
                                minOf(width, height) > SmartVideoCompression.MAX_SHORT_SIDE ||
                                maxOf(width, height) > SmartVideoCompression.MAX_LONG_SIDE ||
                                minOf(width, height) < expectedSide - 2) {
                                fail(IllegalArgumentException("Não foi possível preservar a qualidade HD neste aparelho. Tente outro vídeo."))
                                return
                            }
                        }
                        finished = true
                        onResult(Result.success(Uri.fromFile(output)))
                    }

                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        fail(exportException)
                    }
                }).build()
                transformer = current
                val visualSequence = EditedMediaItemSequence(visualItems)
                val composition = if (audioUrl == null) {
                    Composition.Builder(visualSequence).build()
                } else {
                    val audioItem = EditedMediaItem.Builder(MediaItem.fromUri(audioUrl)).setRemoveVideo(true).build()
                    Composition.Builder(visualSequence, EditedMediaItemSequence(listOf(audioItem), true)).build()
                }
                current.start(composition, output.absolutePath)
            }.onFailure { fail(it) }
        }

        val analysis = scope.launch {
            val (info, compress) = withContext(Dispatchers.IO) {
                if (isImage) VideoCompressionProbe.Info() to false
                else {
                    val size = runCatching {
                        context.contentResolver.openAssetFileDescriptor(sourceUri, "r")
                            ?.use { it.length.takeIf { n -> n >= 0 } }
                    }.getOrNull()
                    val needsCompression = size == null || size > COMPRESSION_TRIGGER_BYTES
                    VideoCompressionProbe.read(context, sourceUri, needsCompression) to needsCompression
                }
            }
            if (finished) return@launch
            runCatching {
                val plan = if (isImage) null else {
                    val width = info.width ?: throw IllegalArgumentException("Não foi possível identificar a resolução do vídeo. Tente outro arquivo.")
                    val height = info.height ?: throw IllegalArgumentException("Não foi possível identificar a resolução do vídeo. Tente outro arquivo.")
                    val targetSide = SmartVideoCompression.cappedShortSide(width, height)
                    if (compress || targetSide < minOf(width, height))
                        SmartVideoCompression.plan(info.durationMs, targetSide, info.fps, info.complexity)
                    else null // compatible tracks can be copied without losing quality
                }
                export(info, plan, false)
            }.onFailure { fail(it) }
        }
        return {
            if (!finished) {
                finished = true
                analysis.cancel()
                transformer?.cancel()
                output.delete()
            }
        }
    }

    private fun scaledPresentation(info: VideoCompressionProbe.Info, targetShortSide: Int): Presentation? {
        val width = info.width ?: return null
        val height = info.height ?: return null
        val shortSide = minOf(width, height)
        if (shortSide <= targetShortSide) return null
        val scale = targetShortSide.toDouble() / shortSide
        return Presentation.createForWidthAndHeight(
            even((width * scale).roundToInt()),
            even((height * scale).roundToInt()),
            Presentation.LAYOUT_SCALE_TO_FIT,
        )
    }

    private fun even(value: Int): Int = (value.coerceAtLeast(2) / 2) * 2
}

