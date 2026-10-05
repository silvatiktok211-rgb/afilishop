package com.afilishop.app.data

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import java.io.File
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

internal data class PreparedProfileCoverVideo(val file: File, val durationMs: Long, val hasAudio: Boolean)
internal data class ProfileCoverVideoInfo(val durationMs: Long, val hasAudio: Boolean, val width: Int, val height: Int)

internal fun inspectProfileCoverVideo(file: File): ProfileCoverVideoInfo {
    val retriever = MediaMetadataRetriever()
    val extractor = MediaExtractor()
    try {
        retriever.setDataSource(file.absolutePath)
        extractor.setDataSource(file.absolutePath)
        val tracks = (0 until extractor.trackCount).map { extractor.getTrackFormat(it) }
        val video = tracks.firstOrNull { it.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true }
        require(video != null) { "Escolha um arquivo de vídeo válido." }
        // AAC encoder padding can make the container longer than its actual video track.
        val videoDurationUs = if (video.containsKey(MediaFormat.KEY_DURATION)) video.getLong(MediaFormat.KEY_DURATION) else 0L
        val duration = if (videoDurationUs > 0L) {
            videoDurationUs / 1000L + if (videoDurationUs % 1000L == 0L) 0L else 1L
        } else {
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        }
        val width = video.getInteger(MediaFormat.KEY_WIDTH)
        val height = video.getInteger(MediaFormat.KEY_HEIGHT)
        require(width in 1..4096 && height in 1..4096) { "Escolha um vídeo com até 4096 pixels." }
        return ProfileCoverVideoInfo(duration, tracks.any { it.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }, width, height)
    } finally {
        extractor.release()
        retriever.release()
    }
}

/** Export before uploading: other users' published files contain no audio track. */
@androidx.annotation.OptIn(UnstableApi::class)
internal suspend fun prepareProfileCoverVideo(context: Context, input: File, keepAudio: Boolean): PreparedProfileCoverVideo {
    val source = withContext(Dispatchers.IO) { inspectProfileCoverVideo(input).also { requireProfileCoverVideoDuration(it.durationMs) } }
    val output = File(context.cacheDir, "cover-export-${UUID.randomUUID()}.mp4")
    try {
        withTimeout(90_000L) {
            withContext(Dispatchers.Main.immediate) {
                suspendCancellableCoroutine<Unit> { continuation ->
                    val item = MediaItem.Builder().setUri(Uri.fromFile(input))
                        .setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setEndPositionMs(PROFILE_COVER_MAX_VIDEO_MS).build())
                        .build()
                    val edited = EditedMediaItem.Builder(item)
                        .setRemoveAudio(!keepAudio)
                        .setFrameRate(24)
                        .setEffects(Effects(emptyList(), listOf(Presentation.createForWidthAndHeight(
                            960, 540, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP,
                        ))))
                        .build()
                    val transformer = Transformer.Builder(context.applicationContext)
                        .setVideoMimeType(MimeTypes.VIDEO_H264)
                        .setAudioMimeType(MimeTypes.AUDIO_AAC)
                        .setEncoderFactory(DefaultEncoderFactory.Builder(context.applicationContext)
                            .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(1_200_000).build())
                            .build())
                        .addListener(object : Transformer.Listener {
                            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                                if (continuation.isActive) continuation.resume(Unit)
                            }
                            override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                                if (continuation.isActive) continuation.resumeWithException(exportException)
                            }
                        }).build()
                    continuation.invokeOnCancellation {
                        Handler(Looper.getMainLooper()).post { transformer.cancel(); output.delete() }
                    }
                    try { transformer.start(edited, output.absolutePath) }
                    catch (error: Exception) { if (continuation.isActive) continuation.resumeWithException(error) }
                }
            }
        }
        val exported = withContext(Dispatchers.IO) { inspectProfileCoverVideo(output) }
        require(exported.durationMs in 1..(PROFILE_COVER_MAX_VIDEO_MS + 100L)) { "Não foi possível limitar a duração da capa." }
        require(keepAudio || !exported.hasAudio) { "Não foi possível remover o áudio da capa." }
        require(exported.width <= 960 && exported.height <= 544) { "Não foi possível reduzir o vídeo da capa." }
        require(output.length() in 1..PROFILE_COVER_MAX_BYTES.toLong()) { "A capa precisa ter até 8 MB." }
        return PreparedProfileCoverVideo(output, minOf(exported.durationMs, PROFILE_COVER_MAX_VIDEO_MS), keepAudio && source.hasAudio && exported.hasAudio)
    } catch (error: Throwable) {
        output.delete()
        throw error
    }
}

