package com.afilishop.app.model

import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class PhotoAlbumTest {
    private val user = "12345678-1234-1234-1234-123456789abc"
    private val id = UUID.fromString("87654321-1234-1234-1234-abcdef123456")
    private val root = "https://example.supabase.co/storage/v1/object/public/videos"

    @Test fun everySupportedAlbumSizeRoundTripsWithoutExtraMetadataRequests() {
        for (count in 1..PhotoAlbum.MAX_PHOTOS) {
            val directory = PhotoAlbum.storageDirectory(user, count, id)
            val album = requireNotNull(PhotoAlbum.fromVideoUrl("$root/$directory/video.mp4"))
            assertEquals(count, album.count)
            assertEquals(id.toString(), album.publicationId)
            assertEquals((1..count).map { "$root/$directory/$it.jpg" }, album.imageUrls)
            assertEquals((1..count).map { "$directory/$it.jpg" } + "$directory/video.mp4", album.storagePaths)
        }
    }

    @Test fun r2ApprovedAlbumKeepsManualPageOrderAndExistingId() {
        val directory = PhotoAlbum.storageDirectory(user, 12, id)
        for (publicRoot in listOf("https://videos.example.com", "https://videos.example.com/filmes")) {
            val album = requireNotNull(PhotoAlbum.fromVideoUrl("$publicRoot/$directory/video.mp4"))
            assertEquals(12, album.count)
            assertEquals(id.toString(), album.publicationId)
            assertEquals(directory, album.storageDirectory)
            assertEquals("$publicRoot/$directory/1.jpg", album.imageUrls.first())
            assertEquals("$publicRoot/$directory/12.jpg", album.imageUrls.last())
        }
    }

    @Test fun realR2BridgeQueryPlaybackProvidesSwipeablePhotoPages() {
        val directory = PhotoAlbum.storageDirectory(user, 12, id)
        val bridge = "https://yizrvkcocqvpjjtuqqms.supabase.co/functions/v1/r2-video?key=videos"
        val album = requireNotNull(PhotoAlbum.fromVideoUrl("$bridge/$directory/video.mp4"))
        assertEquals(12, album.count)
        assertEquals(id.toString(), album.publicationId)
        assertEquals(directory, album.storageDirectory)
        assertEquals("$bridge/$directory/1.jpg", album.imageUrls.first())
        assertEquals("$bridge/$directory/12.jpg", album.imageUrls.last())
        assertEquals((1..12).map { "$directory/$it.jpg" } + "$directory/video.mp4", album.storagePaths)
        assertNull(PhotoAlbum.fromVideoUrl("$bridge/$directory/video.mp4&unsafe=true"))
        assertNull(PhotoAlbum.fromVideoUrl("$bridge/$directory/video.mp4#fragment"))
        assertNull(PhotoAlbum.fromVideoUrl("https://example.org/other?key=videos/$directory/video.mp4"))
    }

    @Test fun unsupportedCountsAreRejectedBeforeAnyUpload() {
        assertThrows(IllegalArgumentException::class.java) { PhotoAlbum.storageDirectory(user, 0, id) }
        assertThrows(IllegalArgumentException::class.java) { PhotoAlbum.storageDirectory(user, 36, id) }
        assertNull(PhotoAlbum.fromVideoUrl("$root/$user/posts/photos-v1-36-$id/video.mp4"))
        assertNull(PhotoAlbum.fromVideoUrl("$root/$user/posts/photos-v1-05-$id/video.mp4"))
    }

    @Test fun ordinaryAndUnrecognizedVideosRemainVideos() {
        assertNull(PhotoAlbum.fromVideoUrl("$root/$user/posts/$id.mp4"))
        assertNull(PhotoAlbum.fromVideoUrl("$root/$user/posts/photos-v2-5-$id/video.mp4"))
        assertNull(PhotoAlbum.fromVideoUrl("https://example.org/photos-v1-5-$id/video.mp4"))
        assertNull(PhotoAlbum.fromVideoUrl("not a URL"))
    }

    @Test fun twoDigitPageNamesStayInNumericPublicationOrder() {
        val directory = PhotoAlbum.storageDirectory(user, 35, id)
        val paths = PhotoAlbum.imagePaths(directory, 35)
        assertEquals("$directory/9.jpg", paths[8])
        assertEquals("$directory/10.jpg", paths[9])
        assertEquals("$directory/35.jpg", paths.last())
        val album = requireNotNull(PhotoAlbum.fromVideoUrl("$root/$directory/video.mp4"))
        assertEquals(paths.map { "$root/$it" }, album.imageUrls)
    }

    @Test fun decoratedOrUntrustedPathsDoNotBecomePhotoAlbums() {
        val url = "$root/${PhotoAlbum.storageDirectory(user, 2, id)}/video.mp4"
        assertNull(PhotoAlbum.fromVideoUrl("$url?other=1"))
        assertNull(PhotoAlbum.fromVideoUrl("$url#other"))
        assertNull(PhotoAlbum.fromVideoUrl(url.replace("https://", "http://")))
        assertNull(PhotoAlbum.fromVideoUrl(url.replace(user, "..")))
        assertNull(PhotoAlbum.fromVideoUrl(url.replace("/videos/", "/other-bucket/")))
    }
}
