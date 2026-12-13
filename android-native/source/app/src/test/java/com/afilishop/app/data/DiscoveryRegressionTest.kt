package com.afilishop.app.data

import com.afilishop.app.model.Profile
import com.afilishop.app.model.SocialVideo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoveryRegressionTest {
    private val clip = SocialVideo(id = "1", videoUrl = "https://example.invalid/clip.mp4",
        caption = "Café", aiTopics = listOf("máquinas"),
        profile = Profile(id = "creator", username = "castiel", displayName = "Loja Central"))

    @Test fun matchesAcrossFieldsAndAccents() {
        assertEquals(listOf(clip), matchRecentVideoSearch("maquinas de cafe", listOf(clip)))
    }

    @Test fun handleCanDifferFromDisplayName() {
        assertEquals(listOf(clip), matchRecentVideoSearch("@castiel", listOf(clip)))
    }

    @Test fun filtersInactiveAndDuplicateRows() {
        val rows = listOf(clip.copy(id = "2", isActive = false), clip, clip)
        assertEquals(listOf(clip), matchRecentVideoSearch("cafe", rows))
    }

    @Test fun suggestionsAreNeverAcceptedAsServerMatches() {
        val response = decodeVideoTopicResponse("""{"videos":[],"recentCandidates":[{"id":"1","video_url":"x"}]}""")
        assertTrue(response.videos.isEmpty())
        assertTrue(response.recentCandidates.isEmpty())
    }
}
