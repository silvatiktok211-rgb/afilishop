package com.afilishop.app.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class PublicScreenRefreshTest {
    @Test fun slowVideosDoNotHoldTheHomeCallback() = runBlocking {
        val release = CompletableDeferred<Unit>()
        val homeShown = CompletableDeferred<String>()
        var homeRequests = 0
        var videoRequests = 0
        val refresh = async(start = CoroutineStart.UNDISPATCHED) {
            loadPublicScreens(
                loadHome = { homeRequests++; "home" },
                loadVideos = { videoRequests++; release.await(); "videos" },
                onHomeLoaded = { homeShown.complete(it) },
            )
        }
        assertEquals("home", homeShown.await())
        assertFalse(refresh.isCompleted)
        release.complete(Unit)
        assertEquals("home" to "videos", refresh.await())
        assertEquals(1, homeRequests)
        assertEquals(1, videoRequests)
    }

    @Test fun offlineSnapshotStillReachesBothScreens() = runBlocking {
        val displayed = mutableListOf<String>()
        val result = loadPublicScreens(
            loadHome = { HomeLoadResult(com.afilishop.app.model.HomePayload(), true, "offline") },
            loadVideos = { listOf("cached-video") },
            onHomeLoaded = { displayed += it.errorMessage.orEmpty() },
        )
        assertTrue(result.first.usingOfflineData)
        assertEquals(listOf("offline"), displayed)
        assertEquals(listOf("cached-video"), result.second)
    }

    @Test fun cancellationDoesNotPublishAnUnfinishedHome() = runBlocking {
        val release = CompletableDeferred<Unit>()
        var displayed = false
        val refresh = async(start = CoroutineStart.UNDISPATCHED) {
            loadPublicScreens(
                loadHome = { release.await(); "home" },
                loadVideos = { release.await(); "videos" },
                onHomeLoaded = { displayed = true },
            )
        }
        refresh.cancel()
        refresh.join()
        assertFalse(displayed)
    }
}
