package com.afilishop.app.media

import com.afilishop.app.model.PhotoAlbum
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlin.math.abs
import kotlin.math.min
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class PhotoLayoutTest {
    private fun draft(id: String) = PhotoDraft(id, "source-$id", "frame-$id")

    @Test fun portraitLandscapeAndSquareRetainTheirNaturalRatios() {
        assertEquals(PhotoSize(1080, 1920), fittedPhotoSize(2160, 3840))
        assertEquals(PhotoSize(1080, 810), fittedPhotoSize(4000, 3000))
        assertEquals(PhotoSize(1080, 1440), fittedPhotoSize(3000, 4000))
        assertEquals(PhotoSize(1080, 1080), fittedPhotoSize(4000, 4000))
        assertEquals(4f / 3f, fittedPhotoSize(4000, 3000).aspectRatio, 0.0001f)
    }

    @Test fun smallPhotosAreNotUpscaledAndTallPhotosStayInsideTheMemoryBound() {
        assertEquals(PhotoSize(320, 240), fittedPhotoSize(320, 240))
        assertEquals(PhotoSize(192, 1920), fittedPhotoSize(1000, 10000))
    }

    @Test fun varyingSourceSizesFitWithoutStretchBeyondPixelRounding() {
        val random = Random(35)
        repeat(500) {
            val width = random.nextInt(100, 10000)
            val height = random.nextInt(100, 10000)
            val size = fittedPhotoSize(width, height)
            assertTrue(size.width in 1..min(1080, width))
            assertTrue(size.height in 1..min(1920, height))
            assertTrue(abs(size.width.toDouble() / width - size.height.toDouble() / height) <= 1.0 / min(width, height))
        }
    }

    @Test fun invalidDimensionsCannotReachBitmapAllocation() {
        assertThrows(IllegalArgumentException::class.java) { fittedPhotoSize(0, 100) }
        assertThrows(IllegalArgumentException::class.java) { fittedPhotoSize(100, -1) }
        assertThrows(IllegalArgumentException::class.java) { fittedPhotoSize(100, 100, maxWidth = 0) }
    }

    @Test fun pickerOrderIsNotReplacedByFilenameOrDateOrder() {
        val selected = listOf("photo-20", "photo-2", "photo-11", "photo-1")
        assertEquals(selected, orderedNewPhotoSources(emptyList(), selected, PhotoAlbum.MAX_PHOTOS))
    }

    @Test fun appendDeduplicatesWithoutReorderingOldOrNewPhotos() {
        val existing = listOf(draft("a"), draft("b"))
        assertEquals(listOf("source-d", "source-c"), orderedNewPhotoSources(
            existing, listOf("source-b", "source-d", "source-c", "source-d"), PhotoAlbum.MAX_PHOTOS,
        ))
        assertEquals(listOf("a", "b"), existing.map { it.id })
    }

    @Test fun thirtyFivePhotosAreAcceptedAndThirtySixAreRejectedBeforeUpload() {
        val selected = (1..35).map { "source-$it" }
        assertEquals(selected, orderedNewPhotoSources(emptyList(), selected, PhotoAlbum.MAX_PHOTOS))
        assertThrows(IllegalArgumentException::class.java) {
            orderedNewPhotoSources(emptyList(), selected + "source-36", PhotoAlbum.MAX_PHOTOS)
        }
    }

    @Test fun rapidMovesFollowThePhotoIdentityRatherThanTheOldIndex() {
        val moved = listOf(draft("a"), draft("b"), draft("c"), draft("d"))
            .movePhoto("a", 1).movePhoto("a", 1)
        assertEquals(listOf("b", "c", "a", "d"), moved.map { it.id })
        assertEquals(listOf("b", "a", "c", "d"), moved.movePhoto("a", -1).map { it.id })
    }

    @Test fun impossibleMovesDoNotEditOrInvalidateTheDraft() {
        val photos = listOf(draft("a"), draft("b"))
        assertSame(photos, photos.movePhoto("a", -1))
        assertSame(photos, photos.movePhoto("b", 1))
        assertSame(photos, photos.movePhoto("missing", 1))
        assertSame(photos, photos.movePhoto("a", 20))
    }

    @Test fun removalAndReorderingAreTheExactSequencePublishedToStorage() {
        val photos = listOf(draft("c"), draft("a"), draft("b"))
            .movePhoto("b", -1).filterNot { it.id == "c" }
        val paths = PhotoAlbum.imagePaths("owner/posts/photos-v1-2-test", photos.size)
        assertEquals(listOf("frame-b", "frame-a"), photos.map { it.frameUri })
        assertEquals(listOf("owner/posts/photos-v1-2-test/1.jpg", "owner/posts/photos-v1-2-test/2.jpg"), paths)
    }

    @Test fun savedDraftRestoresOrderDimensionsAndOriginalFormat() {
        val photos = listOf(draft("c"), draft("a"), draft("b")).map {
            it.copy(width = 1080, height = 810, sourceMimeType = "image/heif")
        }
        val restored = Json.decodeFromString<List<PhotoDraft>>(Json.encodeToString(photos))
        assertEquals(photos, restored)
        val oldDraft = Json.decodeFromString<PhotoDraft>("""{"id":"old","sourceUri":"source","frameUri":"frame"}""")
        assertEquals(PhotoCrop(), oldDraft.crop)
        assertEquals(0, oldDraft.width)
    }
}
