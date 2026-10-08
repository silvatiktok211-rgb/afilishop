package com.afilishop.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QualifiedVideoPlaybackTest {
    @Test
    fun countsOnlyAfterThreeSecondsOfVisiblePlayback() {
        val playback = QualifiedVideoPlayback()
        assertFalse(playback.update(0, true, true, true))
        for (at in 250L..2_750L step 250) assertFalse(playback.update(at, true, true, true))
        assertEquals(2_750L, playback.playedMs)
        assertTrue(playback.update(3_000, true, true, true))
        assertEquals(3_000L, playback.playedMs)
    }

    @Test
    fun pauseAndBufferingDoNotSupplyWatchedTime() {
        val playback = QualifiedVideoPlayback()
        playback.update(0, true, true, true)
        playback.update(500, false, true, true)
        for (at in 750L..5_000L step 250) assertFalse(playback.update(at, false, true, true))
        assertEquals(500L, playback.playedMs)
        playback.update(5_000, true, true, true)
        for (at in 5_250L..7_250L step 250) assertFalse(playback.update(at, true, true, true))
        assertTrue(playback.update(7_500, true, true, true))
    }

    @Test
    fun backgroundAudioAndOffscreenPlayersNeverQualify() {
        val background = QualifiedVideoPlayback()
        val offscreen = QualifiedVideoPlayback()
        for (at in 0L..10_000L step 250) {
            assertFalse(background.update(at, true, false, true))
            assertFalse(offscreen.update(at, true, true, false))
        }
        assertEquals(0L, background.playedMs)
        assertEquals(0L, offscreen.playedMs)
    }

    @Test
    fun crossingForegroundBoundaryStopsAccumulationUntilResume() {
        val playback = QualifiedVideoPlayback()
        playback.update(0, true, true, true)
        playback.update(500, true, false, true)
        for (at in 750L..4_000L step 250) playback.update(at, true, false, true)
        assertEquals(500L, playback.playedMs)
        playback.update(4_000, true, true, true)
        for (at in 4_250L..6_250L step 250) assertFalse(playback.update(at, true, true, true))
        assertTrue(playback.update(6_500, true, true, true))
    }

    @Test
    fun replayQualifiesAtMostOncePerImpression() {
        val playback = QualifiedVideoPlayback()
        val submissions = (0L..20_000L step 250).count { playback.update(it, true, true, true) }
        assertEquals(1, submissions)
    }

    @Test
    fun lostTicksCannotClaimAnEntireBackgroundOrBlockedInterval() {
        val playback = QualifiedVideoPlayback()
        playback.update(0, true, true, true)
        assertFalse(playback.update(60_000, true, true, true))
        assertEquals(500L, playback.playedMs)
        assertFalse(playback.update(59_000, true, true, true))
        assertEquals(500L, playback.playedMs)
    }
}
