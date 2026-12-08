package com.afilishop.app.ui.screens

import com.afilishop.app.model.SocialVideo
import org.junit.Assert.assertEquals
import org.junit.Test

class PublicationCoverCandidatesTest {
    @Test fun prefersRealCoverThenThumbnailAndVideoFrame() {
        val video = SocialVideo(id = "1", videoUrl = "https://example.com/video.mp4",
            coverUrl = "https://example.com/cover.jpg", thumbnailUrl = "https://example.com/thumb.jpg")
        assertEquals(listOf(video.coverUrl, video.thumbnailUrl, video.videoUrl), publicationCoverCandidates(video))
    }
    @Test fun blankAndDuplicateCoversAreSkipped() {
        val video = SocialVideo(id = "2", videoUrl = "https://example.com/video.mp4",
            coverUrl = " ", thumbnailUrl = "https://example.com/video.mp4")
        assertEquals(listOf(video.videoUrl), publicationCoverCandidates(video))
    }
}
