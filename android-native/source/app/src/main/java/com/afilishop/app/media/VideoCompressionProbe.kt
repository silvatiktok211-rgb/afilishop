package com.afilishop.app.media

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import kotlin.math.abs

/** Local, bounded sampling. No frames are stored, uploaded or sent to an AI. */
internal object VideoCompressionProbe {
    data class Info(
        val durationMs: Long? = null, val width: Int? = null, val height: Int? = null,
        val fps: Float? = null, val complexity: Double = 0.5,
    ) {
        val shortSide: Int? get() = if (width != null && height != null) minOf(width, height) else null
    }

    fun read(context: Context, uri: Uri, sample: Boolean): Info {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.takeIf { it > 0 }
            val rawWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull()?.takeIf { it > 0 }
            val rawHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull()?.takeIf { it > 0 }
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull()
            val rotated = rotation == 90 || rotation == 270
            val fps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull()
            val detail = if (sample && duration != null && Build.VERSION.SDK_INT >= 27) {
                runCatching { sampleComplexity(retriever, duration) }.getOrDefault(0.5)
            } else 0.5
            Info(duration, if (rotated) rawHeight else rawWidth,
                if (rotated) rawWidth else rawHeight, fps, detail)
        } catch (_: Exception) {
            Info()
        } finally {
            runCatching { retriever.release() }
        }
    }

    @android.annotation.TargetApi(27)
    private fun sampleComplexity(retriever: MediaMetadataRetriever, durationMs: Long): Double {
        val side = 64
        var previous: IntArray? = null
        var motion = 0.0
        var texture = 0.0
        var frames = 0
        var transitions = 0
        // Sample adjacent frames in two parts of the video, not arbitrary distant scenes.
        val times = listOf(0.2, 0.65).flatMap { fraction ->
            val start = (durationMs * fraction).toLong()
            listOf(start, (start + 300).coerceAtMost(durationMs - 1))
        }
        for ((index, time) in times.withIndex()) {
            if (index % 2 == 0) previous = null
            val bitmap = retriever.getScaledFrameAtTime(time * 1000,
                MediaMetadataRetriever.OPTION_CLOSEST, side, side) ?: continue
            try {
                val w = bitmap.width
                val h = bitmap.height
                if (w < 2 || h < 2) continue
                val pixels = IntArray(w * h)
                bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
                val gray = IntArray(pixels.size) { i ->
                    val p = pixels[i]
                    (((p shr 16) and 255) * 77 + ((p shr 8) and 255) * 150 + (p and 255) * 29) shr 8
                }
                var edges = 0L
                for (y in 0 until h - 1) for (x in 0 until w - 1) {
                    val i = y * w + x
                    edges += abs(gray[i] - gray[i+1]) + abs(gray[i] - gray[i+w])
                }
                texture += edges.toDouble() / ((w-1)*(h-1)*2)
                frames++
                previous?.takeIf { it.size == gray.size }?.let { before ->
                    motion += gray.indices.sumOf { abs(gray[it] - before[it]).toLong() }.toDouble() / gray.size
                    transitions++
                }
                previous = gray
            } finally { bitmap.recycle() }
        }
        if (frames < 2 || transitions == 0) return 0.5
        return (0.6 * (motion / transitions / 28.0).coerceIn(0.0, 1.0) +
                0.4 * (texture / frames / 24.0).coerceIn(0.0, 1.0)).coerceIn(0.0, 1.0)
    }
}
