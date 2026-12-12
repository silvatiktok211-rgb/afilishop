package com.afilishop.app.data

import android.graphics.BitmapFactory
import android.media.MediaExtractor
import android.media.MediaFormat
import com.afilishop.app.model.GiftPackage
import java.io.File
import java.util.zip.InflaterInputStream
import kotlin.math.abs

internal object GiftMediaValidation {
    fun icon(file: File) {
        val header = ByteArray(8)
        file.inputStream().use { require(it.read(header) == header.size) }
        require(header.contentEquals(byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10))) { "Icon must be PNG" }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        require(bounds.outWidth in 1..1024 && bounds.outHeight == bounds.outWidth)
        val image = requireNotNull(BitmapFactory.decodeFile(file.absolutePath))
        try { require(image.hasAlpha()) { "Icon must support alpha" } } finally { image.recycle() }
    }

    fun animation(file: File, name: String, config: GiftPackage) {
        if (name.endsWith(".svga")) {
            // SVGA 2.x is zlib-compressed protobuf. Reject legacy ZIP/unknown input
            // and decompression bombs before handing any bytes to the archived SDK.
            var expanded = 0L
            InflaterInputStream(file.inputStream()).use { input ->
                val bytes = ByteArray(32768)
                while (true) {
                    val n = input.read(bytes)
                    if (n < 0) break
                    expanded += n
                    require(expanded <= 64L * 1024 * 1024) { "SVGA expanded payload too large" }
                }
            }
            require(expanded > 0)
            return
        }
        val cinematic = name == "gift.mp4" || name == "gift_lite.mp4"
        require(cinematic == config.cinematicVideo)
        val metadata = if (cinematic) null else VapMetadata.read(file).also {
            it.validateFor(config, name.startsWith("gift_lite"))
        }
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            var videos = 0
            var audios = 0
            var audioDurationUs = 0L
            var videoDurationUs = 0L
            for (index in 0 until extractor.trackCount) {
                val track = extractor.getTrackFormat(index)
                val mime = track.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/")) {
                    videos++
                    require(mime == "video/avc") { "Use H.264 AVC" }
                    val width = track.getInteger(MediaFormat.KEY_WIDTH)
                    val height = track.getInteger(MediaFormat.KEY_HEIGHT)
                    if (metadata != null) {
                        require(width == metadata.videoWidth && height == metadata.videoHeight)
                    } else {
                        require(width in 2..1920 && height in 2..1920 && width % 2 == 0 && height % 2 == 0)
                        require(width.toLong() * config.canvas.height == height.toLong() * config.canvas.width)
                        if (name == "gift.mp4") require(width == config.canvas.width && height == config.canvas.height)
                        else require(width <= config.canvas.width && height <= config.canvas.height)
                        require(track.containsKey(MediaFormat.KEY_DURATION))
                        videoDurationUs = track.getLong(MediaFormat.KEY_DURATION)
                        if (track.containsKey(MediaFormat.KEY_FRAME_RATE)) require(track.getInteger(MediaFormat.KEY_FRAME_RATE) in 12..60)
                    }
                    if (track.containsKey(MediaFormat.KEY_ROTATION)) require(track.getInteger(MediaFormat.KEY_ROTATION) == 0)
                    if (track.containsKey(MediaFormat.KEY_DURATION)) require(abs(track.getLong(MediaFormat.KEY_DURATION) / 1000.0 - config.durationMs) <= 200)
                } else if (mime.startsWith("audio/")) {
                    audios++
                    if (cinematic) {
                        require(track.containsKey(MediaFormat.KEY_DURATION))
                        audioDurationUs = track.getLong(MediaFormat.KEY_DURATION)
                        val audioMs = audioDurationUs / 1000.0
                        require(abs(audioMs - config.durationMs) <= 200)
                    }
                    require(mime == "audio/mp4a-latm") { "Use AAC audio" }
                }
            }
            if (cinematic && config.hasAudio) require(abs(audioDurationUs - videoDurationUs) <= 100_000L)
            require(videos == 1 && audios == if (config.hasAudio) 1 else 0)
        } finally { extractor.release() }
    }
}
