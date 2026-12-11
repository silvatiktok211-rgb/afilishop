package com.afilishop.app.media

import org.junit.Assert.*
import org.junit.Test

class SmartVideoCompressionTest {
    @Test fun noArtificialUpscaling() {
        assertEquals(480, SmartVideoCompression.plan(30_000, 480, 30f, 0.8).shortSide)
    }
    @Test fun complexityAdjustsBitrateForShortVideo() {
        val simple = SmartVideoCompression.plan(15_000, 1080, 30f, 0.0)
        val complex = SmartVideoCompression.plan(15_000, 1080, 30f, 1.0)
        assertEquals(720, simple.shortSide)
        assertEquals(720, complex.shortSide)
        assertTrue(simple.bitrate < complex.bitrate)
    }
    @Test fun hdCapHandlesBothOrientationsAndWideVideo() {
        assertEquals(720, SmartVideoCompression.cappedShortSide(1080,1920))
        assertEquals(720, SmartVideoCompression.cappedShortSide(1920,1080))
        assertEquals(480, SmartVideoCompression.cappedShortSide(1920,720))
        assertEquals(480, SmartVideoCompression.cappedShortSide(480,854))
    }
    @Test fun longVideosFailRatherThanLosingHd() {
        assertTrue(runCatching { SmartVideoCompression.plan(300_000,1080,30f,0.5) }.isFailure)
        val p = SmartVideoCompression.plan(90_000,1080,30f,0.5)
        assertEquals(720,p.shortSide)
        assertTrue(p.bitrate >= 2_500_000)
        assertTrue((p.bitrate.toLong()+256_000)*90_000/8000 <= 37L*1024*1024)
    }
    @Test fun retryPreservesResolutionAndQualityFloor() {
        val p = SmartVideoCompression.Plan(720,4_000_000,2_500_000)
        val retry = SmartVideoCompression.retry(p,45L*1024*1024)
        assertEquals(720,retry.shortSide)
        assertTrue(retry.bitrate < p.bitrate)
        assertTrue(retry.bitrate >= p.minimumBitrate)
        assertTrue(runCatching { SmartVideoCompression.retry(p,100L*1024*1024) }.isFailure)
    }
    @Test fun missingDurationHasBoundedFallback() {
        val p = SmartVideoCompression.plan(null,null,null,Double.NaN)
        assertTrue(p.bitrate in 2_500_000..7_000_000)
        assertEquals(720,p.shortSide)
    }
}
