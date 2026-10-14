package com.afilishop.app.model

import org.junit.Assert.*
import org.junit.Test

class LiveBroadcastSettingsTest {
    @Test fun automaticQualityUsesConnectionCostAndDataSaver() {
        assertEquals(LiveVideoQuality.HD, liveQualityForConnection(metered = false, dataSaver = false))
        assertEquals(LiveVideoQuality.BALANCED, liveQualityForConnection(metered = true, dataSaver = false))
        assertEquals(LiveVideoQuality.ECONOMY, liveQualityForConnection(metered = true, dataSaver = true))
        assertEquals(LiveVideoQuality.ECONOMY, liveQualityForConnection(metered = false, dataSaver = true))
    }

    @Test fun cameraParityPreservesThePreviewChoiceAcrossRecreationAndRepeatedSwitches() {
        assertFalse(liveFrontCamera(initialFront = false, switchCount = 0))
        assertTrue(liveFrontCamera(initialFront = false, switchCount = 1))
        assertFalse(liveFrontCamera(initialFront = false, switchCount = 2))
        assertTrue(liveFrontCamera(initialFront = true, switchCount = 0))
        assertFalse(liveFrontCamera(initialFront = true, switchCount = 3))
        assertTrue(liveFrontCamera(initialFront = true, switchCount = 4))
    }
}
