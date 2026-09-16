package com.afilishop.app.ui

import com.afilishop.app.model.SocialVideo
import com.afilishop.app.model.SocialVideoInsert
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PublicationControllerTest {
    private val video = PublicationMedia("file:///video.mp4", "video/mp4", "mp4")
    private val cover = PublicationMedia("content://cover", "image/jpeg", "jpg")
    private class Backend : PublicationBackend {
        var uploads = 0
        var writes = 0
        var finds = 0
        var gate: CompletableDeferred<Unit>? = null
        var loseResponse = false
        val rows = mutableMapOf<String, SocialVideo>()
        override suspend fun upload(ownerId: String, path: String, media: PublicationMedia, progress: (Float?) -> Unit): String {
            uploads++; gate?.await(); progress(1f); return "https://example.test/$path"
        }
        override suspend fun publish(request: SocialVideoInsert): SocialVideo {
            writes++
            val id = requireNotNull(request.id)
            val result = rows.getOrPut(id) { SocialVideo(id, request.videoUrl, thumbnailUrl = request.thumbnailUrl, userId = request.userId) }
            if (loseResponse) { loseResponse = false; error("Response lost after commit") }
            return result
        }
        override suspend fun find(id: String, ownerId: String): SocialVideo? { finds++; return rows[id]?.takeIf { it.userId == ownerId } }
        override suspend fun delete(path: String) {}
    }
    @Test fun choosingVideoAndCoverDoesNotUpload() = runTest {
        val backend = Backend(); val controller = PublicationController(this, backend, { "owner" }, {})
        controller.select(video); controller.select(cover, true); controller.edit { it.copy(description = "Minha descrição") }
        advanceUntilIdle()
        assertEquals(PublicationStage.PREVIEW, controller.state.value.stage)
        assertEquals(0, backend.uploads); assertEquals(0, backend.writes)
    }
    @Test fun doubleTapAndAnotherCollectorDoNotDuplicatePublication() = runTest {
        val backend = Backend(); val controller = PublicationController(this, backend, { "owner" }, {})
        controller.select(video); controller.select(cover, true); controller.edit { it.copy(acceptedGuidelines = true) }
        controller.publish(); controller.publish()
        val sameDraft = controller.state.value.id
        advanceUntilIdle()
        assertEquals(sameDraft, controller.state.value.publishedVideo?.id)
        assertEquals(2, backend.uploads); assertEquals(1, backend.writes)
        controller.publish(); advanceUntilIdle(); assertEquals(1, backend.writes)
    }
    @Test fun cancellingUploadKeepsTheDraftAndDoesNotPublish() = runTest {
        val backend = Backend().apply { gate = CompletableDeferred() }
        val controller = PublicationController(this, backend, { "owner" }, {})
        controller.select(video); controller.edit { it.copy(acceptedGuidelines = true, description = "Manter") }
        controller.publish(); runCurrent(); controller.cancelUpload(); runCurrent()
        assertEquals(0, backend.writes); assertEquals("Manter", controller.state.value.description)
        assertEquals(PublicationStage.ERROR, controller.state.value.stage)
        backend.gate = null; controller.publish(); advanceUntilIdle()
        assertEquals(1, backend.writes)
    }
    @Test fun lostCommitResponseFindsTheSameVideoOnRetry() = runTest {
        val backend = Backend().apply { loseResponse = true }
        val controller = PublicationController(this, backend, { "owner" }, {})
        controller.select(video); controller.edit { it.copy(acceptedGuidelines = true) }
        controller.publish(); advanceUntilIdle()
        assertEquals(PublicationStage.ERROR, controller.state.value.stage)
        assertTrue(controller.state.value.commitAttempted)
        controller.publish(); advanceUntilIdle()
        assertEquals(PublicationStage.SUCCESS, controller.state.value.stage)
        assertEquals(1, backend.uploads); assertEquals(1, backend.writes); assertEquals(1, backend.finds)
    }
    @Test fun changingAccountDuringUploadCannotPublishAsAnotherUser() = runTest {
        var owner = "A"
        val backend = Backend().apply { gate = CompletableDeferred() }
        val controller = PublicationController(this, backend, { owner }, {})
        controller.select(video); controller.edit { it.copy(acceptedGuidelines = true) }
        controller.publish(); runCurrent(); owner = "B"; backend.gate!!.complete(Unit); advanceUntilIdle()
        assertEquals(0, backend.writes)
    }
    @Test fun removingCoverDoesNotDiscardTheVideo() = runTest {
        val controller = PublicationController(this, Backend(), { "owner" }, {})
        controller.select(video); controller.select(cover, true); controller.removeCover()
        assertNull(controller.state.value.cover); assertEquals(video, controller.state.value.video)
        controller.discard(); assertNull(controller.state.value.video)
    }
    @Test fun unsafeExternalLinksAreRejectedBeforeUpload() = runTest {
        val backend = Backend(); val controller = PublicationController(this, backend, { "owner" }, {})
        controller.select(video); controller.edit { it.copy(acceptedGuidelines = true, externalUrl = "javascript:alert(1)") }
        controller.publish(); advanceUntilIdle(); assertEquals(0, backend.uploads)
        assertEquals(PublicationStage.ERROR, controller.state.value.stage)
    }
}
