package com.afilishop.app.data

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FeedQueueTest {
    private class Store : FeedMemoryStorage {
        var saved: String? = null
        override fun read() = saved
        override fun write(value: String) { saved = value }
    }

    @Test fun aSingleNicheDoesNotShrinkFortyLoadedVideosToTwo() {
        val ranker = LocalFeedRanker(Store())
        val catalog = (1..40).map { FeedCandidate("v$it", "moda") }
        val priority = ranker.plan(catalog, allowExhaustedCatalog = true).map { it.video }
        assertTrue(priority.size < catalog.size) // Reproduces the old queue truncation.
        val queue = preserveFeedCandidates(catalog, priority, FeedCandidate::id)
        assertEquals(40, queue.size)
        assertEquals(priority.map { it.id }, queue.take(priority.size).map { it.id })
        assertEquals(catalog.map { it.id }.toSet(), queue.map { it.id }.toSet())
    }

    @Test fun aReturningAccountKeepsAvailableVideosAndItsStoredInterests() {
        val store = Store()
        val catalog = (1..10).map { FeedCandidate("v$it", "casa") }
        LocalFeedRanker(store).apply { catalog.forEach(::expose) }
        val restored = LocalFeedRanker(store)
        val history = restored.memory.recentIds.toList()
        val priority = restored.plan(catalog).map { it.video }
        assertTrue(priority.isEmpty())
        assertEquals(10, preserveFeedCandidates(catalog, priority, FeedCandidate::id).size)
        assertEquals(history, restored.memory.recentIds)
    }

    @Test fun priorityCannotResurrectRemovedItemsOrAddDuplicatePagerKeys() {
        assertEquals(listOf("b", "a"), preserveFeedCandidates(listOf("a", "b", "a"),
            listOf("deleted", "b", "b")) { it })
    }

    @Test fun emptyCandidatesRemainEmpty() {
        assertTrue(preserveFeedCandidates(emptyList<String>(), listOf("deleted")) { it }.isEmpty())
    }

    @Test fun forwardSwipeProtectsBothTheCurrentAndTargetVideo() {
        assertEquals(5, protectedFeedPrefixSize(20, current = 3, target = 4, settled = 3, callbackPage = 3))
    }

    @Test fun backwardSwipeAndLateWatchCallbacksKeepTheirVisiblePages() {
        assertEquals(6, protectedFeedPrefixSize(20, current = 4, target = 3, settled = 4, callbackPage = 5))
        assertEquals(0, protectedFeedPrefixSize(0, 4, 3, 4, 5))
        assertEquals(3, protectedFeedPrefixSize(3, 4, 3, 4, 5))
    }

    @Test fun cachedShortFeedIsEligibleAsSoonAsRefreshFinishes() {
        val cached = FeedLoadTrigger(0, 4, refreshing = true, foreground = true, retry = 0)
        assertFalse(cached.needsPage(exhausted = false, failed = false))
        assertTrue(cached.copy(refreshing = false).needsPage(exhausted = false, failed = false))
    }

    @Test fun aFailedPageWaitsForRetryAndKeepsAnEligibleTrigger() {
        val tail = FeedLoadTrigger(39, 40, refreshing = false, foreground = true, retry = 0)
        assertFalse(tail.needsPage(exhausted = false, failed = true))
        assertTrue(tail.copy(retry = 1).needsPage(exhausted = false, failed = false))
    }

    @Test fun backgroundExhaustionAndDistantPagesDoNotRequestMore() {
        val tail = FeedLoadTrigger(39, 40, refreshing = false, foreground = true, retry = 0)
        assertFalse(tail.copy(foreground = false).needsPage(false, false))
        assertFalse(tail.needsPage(true, false))
        assertFalse(tail.copy(page = 1).needsPage(false, false))
        assertFalse(tail.copy(size = 0).needsPage(false, false))
    }
}
