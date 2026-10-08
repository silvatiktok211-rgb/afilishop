package com.afilishop.app.data

import org.junit.Assert.*
import org.junit.Test

class MediaModerationTest {
    @Test fun manifestPreservesEveryPhotoAndTheCompatibilityVideo() {
        val draft = MediaUploadDraft("id", "owner/posts/photos-v1-3-id", 3, "video", "cover")
        assertEquals(listOf("owner/posts/photos-v1-3-id/1.jpg", "owner/posts/photos-v1-3-id/2.jpg",
            "owner/posts/photos-v1-3-id/3.jpg", "owner/posts/photos-v1-3-id/video.mp4"), draft.paths)
    }
    @Test fun pendingAndRejectedNeverSayPublicationCreated() {
        assertFalse(MediaPublicationReceipt("id", "pending").message.contains("criada"))
        assertTrue(MediaPublicationReceipt("id", "rejected").message.contains("não foi publicada"))
        assertTrue(MediaPublicationReceipt("id", "pending", "quota_exhausted").message.contains("pendente"))
        assertEquals("Publicação criada.", MediaPublicationReceipt("id", "approved").message)
    }
    @Test fun photoAndModeratedBundlesNeverUseTheLegacyPublicR2Uploader() {
        val owner = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"
        val id = "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb"
        assertTrue(usesSupabaseVideoPath("$owner/posts/photos-v1-3-$id/video.mp4"))
        assertTrue(usesSupabaseVideoPath("$owner/posts/media-v1-$id/video.mp4"))
        assertFalse(usesSupabaseVideoPath("$owner/posts/$id.mp4"))
    }
    @Test fun rolloutCompatibilityNeverTreatsAnOutageAsDisabledModeration() {
        val missing = BackendFailure.http(404, "moderação", "{\"code\":\"PGRST202\"}")
        assertTrue(missingMediaRollout(missing, false))
        assertFalse(missingMediaRollout(missing, true))
        assertFalse(missingMediaRollout(BackendFailure.http(503, "moderação", "{}"), false))
        assertFalse(missingMediaRollout(BackendFailure.http(403, "moderação", "{}"), false))
        assertFalse(missingMediaRollout(BackendFailure.http(404, "moderação", "{}"), false))
    }
}
