package com.afilishop.app.data

import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class SearchResultsTest {
    @Test fun emptySuccessDoesNotLoadFallbackOrReviveOldItems() = runBlocking {
        var fallbackCalls = 0
        val result = resolveSearchResults(primary = { emptyList<String>() },
            fallback = { fallbackCalls++; listOf("unrelated") }, cached = listOf("old"))
        assertTrue(result.isEmpty())
        assertEquals(0, fallbackCalls)
    }
    @Test fun networkFailureUsesMatchingSnapshot() = runBlocking {
        val result = resolveSearchResults(primary = { throw java.io.IOException() },
            fallback = { null }, cached = listOf("matching"))
        assertEquals(listOf("matching"), result)
    }
    @Test fun fallbackEmptySuccessClearsStaleSnapshot() = runBlocking {
        val result = resolveSearchResults(primary = { null },
            fallback = { emptyList<String>() }, cached = listOf("stale"))
        assertTrue(result.isEmpty())
    }
    @Test fun cancellationNeverStartsFallback() = runBlocking {
        var fallbackCalls = 0
        try {
            resolveSearchResults<String>(primary = { throw CancellationException("obsolete") },
                fallback = { fallbackCalls++; emptyList() }, cached = listOf("old"))
            fail("Cancellation must propagate")
        } catch (_: CancellationException) {
            assertEquals(0, fallbackCalls)
        }
    }
    @Test fun snapshotsAreBoundedAndRecentlyUsedItemsSurvive() {
        val cache = SearchSnapshotCache<String>(2)
        cache.put("one", null, 1000, listOf("1"))
        cache.put("two", null, 1000, listOf("2"))
        cache.get("one", null)
        cache.put("three", null, 1000, listOf("3"))
        assertNotNull(cache.get("one", null))
        assertNull(cache.get("two", null))
        assertNotNull(cache.get("three", null))
    }
    @Test fun emptySnapshotIsDifferentFromMissingAndKeysIncludeCategoryAndLimit() {
        val cache = SearchSnapshotCache<String>()
        cache.put("query", "a", 30, emptyList())
        assertEquals(emptyList<String>(), cache.get("query", "a", 30))
        assertNull(cache.get("query", "b", 30))
        assertNull(cache.get("query", "a", 1000))
    }
    @Test fun normalizationDoesNotDependOnPhoneLocaleAndCopiesMutableResults() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            val cache = SearchSnapshotCache<String>()
            val items = mutableListOf("item")
            cache.put(" IPHONE ", null, 1000, items)
            items.clear()
            assertEquals(listOf("item"), cache.get("iphone", null))
        } finally { Locale.setDefault(previous) }
    }
    @Test fun freshSnapshotAvoidsReloadButExpiredDataRemainsDisplayable() {
        var now = 1_000L
        val cache = SearchSnapshotCache<String>(clock = { now })
        cache.put("query", null, 1000, listOf("item"))
        assertEquals(listOf("item"), cache.fresh("query", null))
        now += 30_000L
        assertNull(cache.fresh("query", null))
        assertEquals(listOf("item"), cache.get("query", null))
    }
    @Test fun failedRefreshDoesNotExtendFreshnessWindow() = runBlocking {
        var writes = 0
        resolveSearchResults(primary = { null }, fallback = { null },
            cached = listOf("old"), onFresh = { writes++ })
        assertEquals(0, writes)
    }
}
