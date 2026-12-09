package com.afilishop.app.data

import org.junit.Assert.*
import org.junit.Test

class ViralDiscoveryTest {
    private fun ranker() = LocalFeedRanker(object : FeedMemoryStorage {
        override fun read(): String? = null
        override fun write(value: String) {}
    }, clock = { 1_000_000L })

    @Test fun strongCollectiveCandidateHasScheduledDiscoverySlot() {
        val pool = (0..19).map {
            FeedCandidate("normal-$it", "topic-${it % 5}", views = 20, creatorId = "c$it")
        } + FeedCandidate("viral", "topic-5", views = 500, creatorId = "cv",
            viralScore = .95, viralStage = 3, viralUntilMs = 2_000_000L)
        val decisions = ranker().plan(pool, 10)
        assertTrue(decisions.any { it.video.id == "viral" && it.winningTerm == "viral" })
        assertTrue(decisions.count { it.winningTerm == "viral" } <= 2)
        assertEquals(decisions.size, decisions.map { it.video.id }.distinct().size)
    }

    @Test fun expiredHintsNeverGetViralPriority() {
        val pool = (0..19).map {
            FeedCandidate("normal-$it", "topic-${it % 5}", views = 20)
        } + FeedCandidate("expired", "topic-5", views = 500, viralScore = .99, viralStage = 5, viralUntilMs = 999_999L)
        assertFalse(ranker().plan(pool, 10).any { it.winningTerm == "viral" })
    }
}
