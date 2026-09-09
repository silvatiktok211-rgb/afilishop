package com.afilishop.app.data

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoEventRequestTest {
    @Test
    fun disconnectedAnalyticsReturnsFailureInsteadOfCrashingPlayback() = runBlocking {
        assertFalse(videoEventResult { throw IOException("connection interrupted") })
    }

    @Test
    fun successfulAndRejectedEventsKeepTheirResult() = runBlocking {
        assertTrue(videoEventResult { true })
        assertFalse(videoEventResult { false })
    }

    @Test(expected = CancellationException::class)
    fun cancellationStillStopsTheRequest() {
        runBlocking { videoEventResult { throw CancellationException("screen closed") } }
    }
}
