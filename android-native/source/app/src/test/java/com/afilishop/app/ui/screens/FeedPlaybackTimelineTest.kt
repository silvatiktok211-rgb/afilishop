package com.afilishop.app.ui.screens

import org.junit.Assert.*
import org.junit.Test

class FeedPlaybackTimelineTest {
    @Test fun seekIsClampedAndInvalidDurationIsSafe() {
        assertEquals(0L, feedSeekPosition(0L, .5f))
        assertEquals(5000L, feedSeekPosition(10000L, .5f))
        assertEquals(9999L, feedSeekPosition(10000L, 1f))
        assertEquals(0L, feedSeekPosition(10000L, -.5f))
        assertEquals(0f, feedSeekFraction(-5f, 100f), 0f)
        assertEquals(1f, feedSeekFraction(110f, 100f), 0f)
        assertEquals(.5f, feedSeekFraction(50f, 100f), 0f)
    }
    @Test fun timeIsFormattedForShortAndLongVideos() {
        assertEquals("00:00", feedTimelineTime(0))
        assertEquals("00:15", feedTimelineTime(15000))
        assertEquals("02:05", feedTimelineTime(125000))
        assertEquals("1:00:05", feedTimelineTime(3605000))
    }
}
