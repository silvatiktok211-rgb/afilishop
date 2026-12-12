package com.afilishop.app.data

import com.afilishop.app.model.GiftPackage
import kotlinx.serialization.json.*
import java.io.File
import java.io.RandomAccessFile
import kotlin.math.abs

/** Inspect the real MP4 atom structure, not the filename or a byte-string search. */
data class VapMetadata(val width: Int, val height: Int, val videoWidth: Int, val videoHeight: Int, val frames: Int, val fps: Int) {
    fun validateFor(config: GiftPackage, lite: Boolean) {
        require(abs(frames * 1000.0 / fps - config.durationMs) <= maxOf(150.0, 2000.0 / fps)) { "VAP duration mismatch" }
        if (!lite) require(width == config.canvas.width && height == config.canvas.height) { "VAP canvas mismatch" }
        else {
            require(width <= config.canvas.width && height <= config.canvas.height)
            require(abs(width.toDouble() / height - config.canvas.width.toDouble() / config.canvas.height) <= .02)
        }
    }
    companion object {
        fun read(file: File): VapMetadata = RandomAccessFile(file, "r").use { mp4 ->
            var offset = 0L
            var info: JsonObject? = null
            var ftyp = false
            var moov = false
            var mdat = false
            while (offset < mp4.length()) {
                require(mp4.length() - offset >= 8) { "Truncated MP4 box" }
                mp4.seek(offset)
                val size32 = mp4.readInt().toLong() and 0xffffffffL
                val type = ByteArray(4).also { mp4.readFully(it) }.toString(Charsets.US_ASCII)
                val header = if (size32 == 1L) 16 else 8
                val size = when (size32) { 0L -> mp4.length() - offset; 1L -> mp4.readLong(); else -> size32 }
                require(size >= header && size <= mp4.length() - offset) { "Invalid MP4 box" }
                when (type) {
                    "ftyp" -> ftyp = true
                    "moov" -> moov = true
                    "mdat" -> mdat = true
                    "vapc" -> {
                        require(info == null && size - header in 1..65536)
                        val bytes = ByteArray((size - header).toInt()).also { mp4.readFully(it) }
                        info = Json.parseToJsonElement(bytes.toString(Charsets.UTF_8)).jsonObject.getValue("info").jsonObject
                    }
                }
                offset += size
            }
            require(ftyp && moov && mdat) { "Not a complete MP4" }
            val i = requireNotNull(info) { "Missing vapc atom; normal MP4 is not VAP" }
            fun number(key: String) = i.getValue(key).jsonPrimitive.int
            require(number("orien") in 0..2)
            require(number("v") == 2 && number("isVapx") == 0) { "Only self-contained VAP 2 is supported" }
            val w = number("w"); val h = number("h")
            val vw = number("videoW"); val vh = number("videoH")
            val fps = number("fps"); val frames = number("f")
            require(w in 1..2160 && h in 1..2160 && vw in 2..4096 && vh in 2..4096)
            require(vw % 2 == 0 && vh % 2 == 0 && vw.toLong() * vh <= 4096L * 2160)
            require(fps in 12..60 && frames in 1..1800)
            fun rectangle(key: String): List<Int> = i.getValue(key).jsonArray.map { it.jsonPrimitive.int }.also { r ->
                require(r.size == 4 && r[0] >= 0 && r[1] >= 0 && r[2] > 0 && r[3] > 0)
                require(r[0].toLong() + r[2] <= vw && r[1].toLong() + r[3] <= vh)
            }
            val rgb = rectangle("rgbFrame"); val alpha = rectangle("aFrame")
            require(rgb[2] == w && rgb[3] == h)
            require(rgb[0] + rgb[2] <= alpha[0] || alpha[0] + alpha[2] <= rgb[0] ||
                rgb[1] + rgb[3] <= alpha[1] || alpha[1] + alpha[3] <= rgb[1]) { "RGB and alpha overlap" }
            require(abs(alpha[2].toDouble() / alpha[3] - w.toDouble() / h) <= .05) { "Alpha aspect mismatch" }
            VapMetadata(w, h, vw, vh, frames, fps)
        }
    }
}
