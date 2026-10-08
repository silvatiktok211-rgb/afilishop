package com.afilishop.app.ui

import com.afilishop.app.model.SocialVideo
import com.afilishop.app.model.VideoCountsRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoInteractionStateTest {
    private val video = SocialVideo(
        id = "video-1",
        videoUrl = "https://example.com/video.mp4",
        likesCount = 2,
        commentsCount = 3,
        savesCount = 1,
        sharesCount = 4,
        viewsCount = 5,
    )

    @Test
    fun optimisticCountIsAppliedEverywhereAndNeverBecomesNegative() {
        val initial = AfiliShopUiState(
            videos = listOf(video),
            profileVideos = listOf(video),
            savedVideos = listOf(video),
        )

        val updated = initial.withAdjustedVideoCounts(
            videoId = video.id,
            likesDelta = 1,
            savesDelta = -10,
        )

        assertEquals(3, updated.videos.single().likesCount ?: -1)
        assertEquals(3, updated.profileVideos.single().likesCount ?: -1)
        assertEquals(3, updated.savedVideos.single().likesCount ?: -1)
        assertEquals(0, updated.videos.single().savesCount ?: -1)
        assertEquals(0, updated.videoCountOverrides.getValue(video.id).savesCount ?: -1)
    }

    @Test
    fun authoritativeCountsReplaceEveryVisibleCopy() {
        val updated = AfiliShopUiState(
            videos = listOf(video),
            profileVideos = listOf(video),
            savedVideos = listOf(video),
        ).withVideoCounts(
            VideoCountsRow(
                id = video.id,
                likesCount = 20,
                commentsCount = 21,
                savesCount = 22,
                sharesCount = 23,
                viewsCount = 24,
            ),
        )

        listOf(
            updated.videos.single(),
            updated.profileVideos.single(),
            updated.savedVideos.single(),
        ).forEach {
            assertEquals(20, it.likesCount ?: -1)
            assertEquals(21, it.commentsCount ?: -1)
            assertEquals(22, it.savesCount ?: -1)
            assertEquals(23, it.sharesCount)
            assertEquals(24L, it.viewsCount)
        }
    }

    @Test
    fun qualifiedViewReceiptUpdatesAllCopiesWithoutChangingOtherMetrics() {
        val initial = AfiliShopUiState(
            videos = listOf(video), profileVideos = listOf(video), savedVideos = listOf(video),
        )
        val receipt = VideoCountsRow(
            id = video.id, viewsCount = 3_500_000_000L,
            likesCount = null, commentsCount = null, savesCount = null, sharesCount = null,
        )
        val updated = initial.withVideoCounts(receipt).withVideoCounts(receipt)
        listOf(updated.videos.single(), updated.profileVideos.single(), updated.savedVideos.single()).forEach {
            assertEquals(3_500_000_000L, it.viewsCount)
            assertEquals(video.likesCount, it.likesCount)
            assertEquals(video.savesCount, it.savesCount)
        }
    }

    @Test
    fun partialViewReceiptPreservesOverridesForVideosOnlyInFeedRepository() {
        val initial = AfiliShopUiState().withAdjustedVideoCounts(
            video.id, likesDelta = 1, displayedVideo = video.copy(likesCount = 84),
        )
        val updated = initial.withVideoCounts(VideoCountsRow(
            id = video.id, viewsCount = 50,
            likesCount = null, commentsCount = null, savesCount = null, sharesCount = null,
        ))
        assertEquals(85, updated.videoCountOverrides.getValue(video.id).likesCount)
        assertEquals(50L, updated.videoCountOverrides.getValue(video.id).viewsCount)
    }

    @Test
    fun videoLoadedOnlyByTheFeedKeepsItsExistingCount() {
        val updated = AfiliShopUiState().withAdjustedVideoCounts(
            videoId = video.id,
            likesDelta = 1,
            displayedVideo = video.copy(likesCount = 84),
        )
        assertEquals(85, updated.videoCountOverrides.getValue(video.id).likesCount)
    }

    @Test
    fun failedRemovalRestoresVideoThatExistsOnlyInSavedList() {
        val initial = AfiliShopUiState(savedVideos = listOf(video), savedVideoIds = setOf(video.id))
        val removed = initial.withAdjustedVideoCounts(video.id, savesDelta = -1)
            .withSavedVideoMembership(video.id, false)
        val rolledBack = removed.withAdjustedVideoCounts(video.id, savesDelta = 1)
            .withSavedVideoMembership(video.id, true, video)
        assertEquals(video, rolledBack.savedVideos.single())
    }

    @Test
    fun savingVideoOutsideTheHomeListImmediatelyAddsItWithUpdatedCount() {
        val saved = AfiliShopUiState().withAdjustedVideoCounts(
            video.id, savesDelta = 1, displayedVideo = video,
        ).withSavedVideoMembership(video.id, true, video)
        assertEquals(2, saved.savedVideos.single().savesCount)
    }

    @Test
    fun savedMembershipIsImmediateAndDeduplicated() {
        val initial = AfiliShopUiState(videos = listOf(video))

        val saved = initial
            .withSavedVideoMembership(video.id, true)
            .withSavedVideoMembership(video.id, true)
        assertEquals(1, saved.savedVideos.size)
        assertTrue(saved.savedVideos.any { it.id == video.id })

        val removed = saved.withSavedVideoMembership(video.id, false)
        assertTrue(removed.savedVideos.isEmpty())
        assertFalse(removed.savedVideos.any { it.id == video.id })
    }
}
