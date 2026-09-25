package com.afilishop.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class R2VideoStorageClientTest {
    @Test
    fun onlyPublishedVideoUploadsGoToR2() {
        assertTrue(R2VideoStorageClient.handlesUpload("videos", "video/mp4"))
        assertTrue(R2VideoStorageClient.handlesUpload("videos", "video/quicktime"))

        assertFalse(R2VideoStorageClient.handlesUpload("videos", "image/jpeg"))
        assertFalse(R2VideoStorageClient.handlesUpload("avatars", "video/mp4"))
        assertFalse(R2VideoStorageClient.handlesUpload("commercial-documents", "video/mp4"))
    }

    @Test
    fun onlyPublishedVideoPathsAreDeletedFromR2() {
        assertTrue(
            R2VideoStorageClient.handlesDelete(
                "videos",
                "user-123/posts/video.mp4",
            ),
        )

        assertFalse(R2VideoStorageClient.handlesDelete("videos", "user-123/drafts/video.mp4"))
        assertFalse(R2VideoStorageClient.handlesDelete("avatars", "user-123/posts/video.mp4"))
        assertFalse(R2VideoStorageClient.handlesDelete("videos", "user-123/posts/cover.jpg"))
    }
}
