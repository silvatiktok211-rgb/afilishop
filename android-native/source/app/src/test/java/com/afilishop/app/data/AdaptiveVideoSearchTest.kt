package com.afilishop.app.data

import com.afilishop.app.model.SocialVideo
import org.junit.Assert.*
import org.junit.Test

class AdaptiveVideoSearchTest {
    @Test fun repeatedConfirmedQueriesImproveMatchingSuggestions() {
        val history = listOf("dança de rua", "Dancinha", "futebol")
        val choices = listOf(SearchChoice("dancinha", 1), SearchChoice("dancinha", 2))
        assertEquals(listOf("Dancinha", "dança de rua"), adaptiveSearchSuggestions(history, choices, "danc"))
    }

    @Test fun clicksBreakTiesButDoNotOverrideCurrentRelevance() {
        val exact = SocialVideo(id = "a", videoUrl = "https://example.test/a", caption = "robô oceano")
        val selected = exact.copy(id = "b")
        val irrelevant = exact.copy(id = "c", caption = "futebol")
        val choices = listOf(SearchChoice("robo", 1, "b"), SearchChoice("robo", 2, "c"))
        val result = VideoTopicSearchResult(videos = listOf(exact, irrelevant, selected))
        assertEquals(listOf("b","a","c"), adaptiveSearchOrder(result, "robô", choices).videos.map { it.id })
        assertEquals(result, adaptiveSearchOrder(result, "futebol", choices))
    }

    @Test fun memoryExpiresAndIsBounded() {
        val now = 40L * 24 * 60 * 60 * 1000
        val choices = (1..80).map { SearchChoice("robo", now - it) } + SearchChoice("old", 1L)
        val kept = pruneSearchChoices(choices, now)
        assertEquals(60, kept.size)
        assertFalse(kept.any { it.query == "old" })
    }

    @Test fun emergingTopicsRequireMultipleCreators() {
        val first = SocialVideo(id = "a", userId = "u1", videoUrl = "https://example.test/a", aiTopics = listOf("robôs"))
        val repeat = first.copy(id = "b")
        val second = first.copy(id = "c", userId = "u2")
        assertFalse("robôs" in recentVideoDiscoveryTopics(listOf(first, repeat)))
        assertTrue("robôs" in recentVideoDiscoveryTopics(listOf(first, repeat, second)))
    }
}
