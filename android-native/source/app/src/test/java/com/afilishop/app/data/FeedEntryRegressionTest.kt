package com.afilishop.app.data

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class FeedEntryRegressionTest {
    private class Store : FeedMemoryStorage {
        var value: String? = null
        override fun read() = value
        override fun write(value: String) { this.value = value }
    }

    private fun video(id: String, category: String = "casa") = FeedCandidate(id, category)
    private fun entry(rank: LocalFeedRanker, catalog: List<FeedCandidate>, limit: Int = 40) =
        rank.plan(catalog, limit = limit, allowExhaustedCatalog = true)

    @Test fun reopeningAfterWatchingAllTenPublishedVideosStillHasAFeed() {
        val store = Store()
        val catalog = (1..10).map { video("v$it", if (it % 2 == 0) "casa" else "tech") }
        val first = LocalFeedRanker(store)
        catalog.forEach(first::expose)
        val restored = LocalFeedRanker(store)
        val history = restored.memory.recentIds.toList()

        val shown = entry(restored, catalog)

        assertTrue(shown.isNotEmpty())
        assertEquals(shown.size, shown.map { it.video.id }.distinct().size)
        assertEquals(history, restored.memory.recentIds)
    }

    @Test fun categoryDiversityCannotBlankANewFeedEntry() {
        val rank = LocalFeedRanker(Store())
        rank.expose(video("seen1"))
        rank.expose(video("seen2"))
        assertTrue(entry(rank, listOf(video("new1"), video("new2"))).isNotEmpty())
    }

    @Test fun rejectionRecoveryCannotBlankAOneCategoryCatalog() {
        val rank = LocalFeedRanker(Store())
        repeat(3) { rank.record(video("skip$it"), FeedAction.QUICK_SKIP) }
        assertTrue(entry(rank, listOf(video("new1"), video("new2"))).isNotEmpty())
    }

    @Test fun unseenCandidatesStillWinOverRecentlyWatchedVideos() {
        val rank = LocalFeedRanker(Store())
        val seen = listOf(video("seen1", "tech"), video("seen2", "tech"))
        seen.forEach(rank::expose)
        val fresh = listOf(video("fresh1", "casa"), video("fresh2", "beleza"))
        val shown = entry(rank, seen + fresh)
        assertEquals(fresh.map { it.id }.toSet(), shown.map { it.video.id }.toSet())
    }

    @Test fun paginationKeepsTheStrictCooldownEvenWhenEntryFallbackIsRequested() {
        val rank = LocalFeedRanker(Store())
        val seen = video("seen")
        rank.expose(seen)
        assertTrue(rank.plan(
            listOf(seen),
            preceding = listOf(video("preceding")),
            allowExhaustedCatalog = true,
        ).isEmpty())
    }

    @Test fun emptyCatalogAndZeroLimitRemainEmpty() {
        val rank = LocalFeedRanker(Store())
        assertTrue(entry(rank, emptyList()).isEmpty())
        assertTrue(entry(rank, listOf(video("v")), limit = 0).isEmpty())
    }

    @Test fun aSinglePublishedVideoCanBeReopenedWithoutDuplicatingCards() {
        val rank = LocalFeedRanker(Store())
        val item = video("only-video")
        rank.expose(item)
        assertEquals(listOf(item.id), entry(rank, listOf(item, item)).map { it.video.id })
        assertTrue(rank.plan(listOf(item)).isEmpty())
    }

    @Test fun exhaustedCatalogAvoidsTheLastWatchedVideoWhenAlternativesExist() {
        val rank = LocalFeedRanker(Store())
        val catalog = listOf(video("one", "casa"), video("two", "beleza"), video("last", "tech"))
        catalog.forEach(rank::expose)
        val shown = entry(rank, catalog)
        assertTrue(shown.isNotEmpty())
        assertNotEquals("last", shown.first().video.id)
        assertFalse(shown.any { it.video.id == "last" })
    }
}
