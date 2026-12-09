package com.afilishop.app.media

import org.junit.Assert.*
import org.junit.Test

class SmartVideoCompressionTest {
    @Test fun noArtificialUpscaling() {
        assertTrue(SmartVideoCompression.plan(30_000, 480, 30f, 0.8).shortSide <= 480)
    }
    @Test fun complexityAdjustsBitrateForShortVideo() {
        val simple = SmartVideoCompression.plan(15_000, 1080, 30f, 0.0)
        val complex = SmartVideoCompression.plan(15_000, 1080, 30f, 1.0)
        assertEquals(1080, simple.shortSide)
        assertEquals(1080, complex.shortSide)
        assertTrue(simple.bitrate < complex.bitrate)
    }
    @Test fun longVideosReduceResolutionAndRespectBudget() {
        val short = SmartVideoCompression.plan(30_000, 1080, 30f, 0.5)
        val long = SmartVideoCompression.plan(300_000, 1080, 30f, 0.5)
        assertTrue(long.shortSide < short.shortSide)
        assertTrue((long.bitrate.toLong()+256_000)*300_000/8000 <= 34L*1024*1024)
    }
    @Test fun retryLowersBitrateWithoutIncreasingResolution() {
        val plan = SmartVideoCompression.Plan(720, 2_000_000)
        val retry = SmartVideoCompression.retry(plan, 55L*1024*1024)
        assertTrue(retry.bitrate < plan.bitrate)
        assertTrue(retry.shortSide <= plan.shortSide)
    }
    @Test fun missingMetadataHasBoundedFallback() {
        val p = SmartVideoCompression.plan(null, null, null, Double.NaN)
        assertTrue(p.bitrate in 96_000..6_000_000)
        assertTrue(p.shortSide <= 720)
    }
}
