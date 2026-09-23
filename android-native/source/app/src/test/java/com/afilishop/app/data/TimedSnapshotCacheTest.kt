package com.afilishop.app.data

import com.afilishop.app.data.cache.TimedSnapshotCache
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Test

class TimedSnapshotCacheTest {
    @Test fun concurrentScreenAndWarmupShareOneRequest() = runBlocking {
        val cache = TimedSnapshotCache<String, String>(120_000L)
        val release = CompletableDeferred<Unit>()
        var requests = 0
        val first = async(start = CoroutineStart.UNDISPATCHED) {
            cache.getOrLoad("user") { requests++; release.await(); "settings" }
        }
        val second = async(start = CoroutineStart.UNDISPATCHED) {
            cache.getOrLoad("user") { requests++; "duplicate" }
        }
        release.complete(Unit)
        assertEquals("settings", first.await())
        assertEquals("settings", second.await())
        assertEquals(1, requests)
    }

    @Test fun expiredCacheRefreshesButKeepsDisplaySnapshot() = runBlocking {
        var now = 1_000L
        val cache = TimedSnapshotCache<String, String>(120_000L) { now }
        cache.getOrLoad("a") { "old" }
        now += 120_000L
        assertEquals("old", cache.get("a"))
        assertFalse(cache.isFresh("a"))
        assertEquals("new", cache.getOrLoad("a") { "new" })
        now = 500L
        assertFalse(cache.isFresh("a"))
    }

    @Test fun accountSnapshotsNeverCrossUsers() = runBlocking {
        val cache = TimedSnapshotCache<String, String>(120_000L)
        cache.getOrLoad("a") { "private-a" }
        assertNull(cache.get("b"))
        assertEquals("private-b", cache.getOrLoad("b") { "private-b" })
        assertEquals("private-a", cache.get("a"))
    }

    @Test fun successfulEditWinsOverOlderNetworkResponse() = runBlocking {
        val cache = TimedSnapshotCache<String, String>(120_000L)
        cache.getOrLoad("a") { "old" }
        val release = CompletableDeferred<Unit>()
        val refresh = async(start = CoroutineStart.UNDISPATCHED) {
            cache.getOrLoad("a", forceRefresh = true) { release.await(); "stale-response" }
        }
        cache.update("a") { "edited" }
        release.complete(Unit)
        assertEquals("edited", refresh.await())
        assertEquals("edited", cache.get("a"))
    }

    @Test fun clearingAccountDuringRequestDoesNotRestoreItsCache() = runBlocking {
        val cache = TimedSnapshotCache<String, String>(120_000L)
        val release = CompletableDeferred<Unit>()
        val refresh = async(start = CoroutineStart.UNDISPATCHED) {
            cache.getOrLoad("a") { release.await(); "removed-user" }
        }
        cache.clear("a")
        release.complete(Unit)
        refresh.await()
        assertNull(cache.get("a"))
    }

    @Test fun cancellationReleasesRefreshLockForRetry() = runBlocking {
        val cache = TimedSnapshotCache<String, String>(120_000L)
        val release = CompletableDeferred<Unit>()
        val refresh = async(start = CoroutineStart.UNDISPATCHED) {
            cache.getOrLoad("a") { release.await(); "cancelled" }
        }
        refresh.cancel()
        refresh.join()
        assertNull(cache.get("a"))
        assertEquals("retry", cache.getOrLoad("a") { "retry" })
    }

    @Test fun emptyResultCanBeFreshWithoutRepeatedRequests() = runBlocking {
        val cache = TimedSnapshotCache<String, List<String>>(120_000L)
        cache.getOrLoad("a") { emptyList() }
        assertEquals(emptyList<String>(), cache.getOrLoad("a") { listOf("unexpected") })
    }
}
