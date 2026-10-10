package com.afilishop.app.media

import org.junit.Assert.*
import org.junit.Test

class CameraCapturePolicyTest {
    @Test fun frontCameraWithoutZoomDoesNotOfferUnsupportedStops() {
        assertEquals(listOf(1f), cameraZoomStops(1f, 1f))
    }

    @Test fun ordinaryCameraDoesNotInventUltraWideCapability() {
        assertEquals(listOf(1f, 2f, 3f), cameraZoomStops(1f, 10f))
    }

    @Test fun hardwareUltraWideIsIncludedWhenAvailable() {
        assertEquals(listOf(0.5f, 1f, 2f, 3f), cameraZoomStops(0.5f, 4f))
    }

    @Test fun narrowerHardwareRangeOffersItsUsableEndpoint() {
        assertEquals(listOf(1f, 1.5f), cameraZoomStops(1f, 1.5f))
        assertEquals(listOf(1.2f, 1.5f), cameraZoomStops(1.2f, 1.5f))
    }

    @Test fun invalidHardwareRangesCannotGenerateClickableZoomCommands() {
        assertTrue(cameraZoomStops(Float.NaN, 3f).isEmpty())
        assertTrue(cameraZoomStops(1f, Float.POSITIVE_INFINITY).isEmpty())
        assertTrue(cameraZoomStops(0f, 3f).isEmpty())
        assertTrue(cameraZoomStops(3f, 1f).isEmpty())
    }

    @Test fun everyShortcutFitsItsActualCameraRange() {
        for (min in listOf(0.5f, 0.7f, 1f, 1.2f, 2f, 4f)) {
            for (max in listOf(min, min + 0.2f, min + 2f, min + 10f)) {
                val stops = cameraZoomStops(min, max)
                assertTrue(stops.all { it in min..max })
                assertEquals(stops.distinct().sorted(), stops)
            }
        }
    }

    @Test fun intermediatePinchZoomIsShownAsActualRatio() {
        assertEquals(2f, selectedCameraZoomStop(listOf(1f, 2f, 3f), 2.4f))
        assertEquals("2.4×", cameraZoomLabel(2.4f))
        assertEquals("1×", cameraZoomLabel(1f))
        assertEquals("0.5×", cameraZoomLabel(0.5f))
    }

    @Test fun shortVideoRetainsFullHdAndHigherBitrate() {
        val bitrate = cameraVideoExportBitrate(30_000L)
        assertEquals(6_000_000, bitrate)
        assertEquals(1080, cameraVideoExportShortSide(bitrate))
    }

    @Test fun longerVideoRespectsBudgetIncludingAudio() {
        for (duration in listOf(60_000L, 120_000L, 210_000L, 600_000L)) {
            val bitrate = cameraVideoExportBitrate(duration)
            val estimatedBytes = (bitrate.toLong() + 256_000L) * duration / 8_000L
            assertTrue(estimatedBytes <= 34L * 1024L * 1024L)
        }
        assertEquals(720, cameraVideoExportShortSide(cameraVideoExportBitrate(210_000L)))
    }

    @Test fun missingOrMalformedDurationUsesConservativeExistingBitrate() {
        assertEquals(3_000_000, cameraVideoExportBitrate(null))
        assertEquals(3_000_000, cameraVideoExportBitrate(0L))
        assertEquals(3_000_000, cameraVideoExportBitrate(-1L))
        assertEquals(720, cameraVideoExportShortSide(cameraVideoExportBitrate(null)))
    }

    @Test fun ExtremeDurationKeepsEncoderBitratePositiveWithoutOverflow() {
        assertEquals(128_000, cameraVideoExportBitrate(Long.MAX_VALUE))
        assertEquals(6_000_000, cameraVideoExportBitrate(1L))
    }
}
