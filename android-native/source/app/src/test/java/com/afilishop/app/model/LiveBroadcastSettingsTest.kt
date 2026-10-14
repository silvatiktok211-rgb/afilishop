package com.afilishop.app.model

import org.junit.Assert.*
import org.junit.Test

class LiveBroadcastSettingsTest {
    @Test fun automaticQualityUsesConnectionCostAndDataSaver() {
        assertEquals(LiveVideoQuality.HD, LiveVideoQuality.AUTOMATIC.forConnection(metered = false, dataSaver = false))
        assertEquals(LiveVideoQuality.BALANCED, LiveVideoQuality.AUTOMATIC.forConnection(metered = true, dataSaver = false))
        assertEquals(LiveVideoQuality.ECONOMY, LiveVideoQuality.AUTOMATIC.forConnection(metered = true, dataSaver = true))
        assertEquals(LiveVideoQuality.ECONOMY, LiveVideoQuality.AUTOMATIC.forConnection(metered = false, dataSaver = true))
    }

    @Test fun manualQualityIsNotOverriddenByNetworkChanges() {
        for (quality in listOf(LiveVideoQuality.ECONOMY, LiveVideoQuality.BALANCED, LiveVideoQuality.HD)) {
            assertEquals(quality, quality.forConnection(metered = true, dataSaver = true))
            assertEquals(quality, quality.forConnection(metered = false, dataSaver = false))
        }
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
