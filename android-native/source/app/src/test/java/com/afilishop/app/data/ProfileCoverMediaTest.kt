package com.afilishop.app.data

import java.io.ByteArrayInputStream
import org.junit.Assert.*
import org.junit.Test

class ProfileCoverMediaTest {
    @Test fun gifBytesArePreservedInsteadOfFlattened() {
        val bytes = "GIF89a\u0001\u0000\u0001\u0000animation-data".toByteArray(Charsets.US_ASCII)
        val media = readProfileCoverMedia(ByteArrayInputStream(bytes))
        assertEquals("image/gif", media.contentType)
        assertEquals("gif", media.extension)
        assertArrayEquals(bytes, media.bytes)
    }

    @Test fun realHeaderDeterminesFormatRatherThanAnUntrustedFileName() {
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        assertEquals("image/png", readProfileCoverMedia(ByteArrayInputStream(png)).contentType)
        val webp = "RIFF\u0000\u0000\u0000\u0000WEBPVP8 ".toByteArray(Charsets.US_ASCII)
        assertEquals("webp", readProfileCoverMedia(ByteArrayInputStream(webp)).extension)
    }

    @Test fun rejectsUnknownEmptyAndTruncatedFiles() {
        for (bytes in listOf(byteArrayOf(), "GIF89a".toByteArray(), "<svg>script</svg>".toByteArray())) {
            assertThrows(IllegalArgumentException::class.java) { readProfileCoverMedia(ByteArrayInputStream(bytes)) }
        }
    }

    @Test fun rejectsOversizedProviderContentEvenWhenItsLengthIsUnknown() {
        assertThrows(IllegalArgumentException::class.java) {
            readProfileCoverMedia(ByteArrayInputStream(ByteArray(PROFILE_COVER_MAX_BYTES + 1)))
        }
    }
}
