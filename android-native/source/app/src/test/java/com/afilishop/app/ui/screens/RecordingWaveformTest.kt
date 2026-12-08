package com.afilishop.app.ui.screens

import org.junit.Assert.*
import org.junit.Test

class RecordingWaveformTest {
    @Test fun amplitudeIsRealAndBounded() {
        assertEquals(0f, recordingWaveLevel(0), 0f)
        assertEquals(0f, recordingWaveLevel(-1), 0f)
        assertEquals(1f, recordingWaveLevel(32767), 0f)
        assertEquals(1f, recordingWaveLevel(Int.MAX_VALUE), 0f)
        assertTrue(recordingWaveLevel(1000) < recordingWaveLevel(10000))
    }

    @Test fun newestSampleScrollsIntoBoundedHistory() {
        val samples = List(RECORDING_WAVE_BARS) { 0f }
        val next = appendRecordingWave(samples, 32767)
        assertEquals(RECORDING_WAVE_BARS, next.size)
        assertEquals(1f, next.last(), 0f)
        assertEquals(0f, next.first(), 0f)
    }
}
