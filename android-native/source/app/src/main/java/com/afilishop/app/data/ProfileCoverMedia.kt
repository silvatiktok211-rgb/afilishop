package com.afilishop.app.data

import java.io.ByteArrayOutputStream
import java.io.InputStream

internal const val PROFILE_COVER_MAX_BYTES = 8 * 1024 * 1024

internal data class ProfileCoverMedia(val bytes: ByteArray, val contentType: String, val extension: String)

/** Preserve the original animation, bound provider reads, and inspect the actual file header. */
internal fun readProfileCoverMedia(input: InputStream): ProfileCoverMedia {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        if (count == 0) continue
        require(output.size() + count <= PROFILE_COVER_MAX_BYTES) { "Escolha uma imagem, GIF ou vídeo de até 8 MB." }
        output.write(buffer, 0, count)
    }
    val bytes = output.toByteArray()
    fun startsWith(vararg values: Int) = bytes.size >= values.size &&
        values.indices.all { (bytes[it].toInt() and 255) == values[it] }
    val format = when {
        startsWith(0xFF, 0xD8, 0xFF) -> "image/jpeg" to "jpg"
        startsWith(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) -> "image/png" to "png"
        bytes.size >= 10 && (String(bytes, 0, 6, Charsets.US_ASCII) in setOf("GIF87a", "GIF89a")) -> "image/gif" to "gif"
        bytes.size >= 16 && String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF" &&
            String(bytes, 8, 4, Charsets.US_ASCII) == "WEBP" -> "image/webp" to "webp"
        bytes.size >= 12 && String(bytes, 4, 4, Charsets.US_ASCII) == "ftyp" -> "video/mp4" to "mp4"
        else -> throw IllegalArgumentException("Escolha uma imagem JPG, PNG, WebP, GIF ou vídeo MP4.")
    }
    return ProfileCoverMedia(bytes, format.first, format.second)
}
