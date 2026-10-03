package com.afilishop.app.model

import org.junit.Assert.*
import org.junit.Test

class ProfileFramesTest {
    @Test fun inactivityHidesFrameAndReturnRestoresTheSameSelection() {
        val earned = ProfileFrameSelection("owner", 3, "dragon", xp = 500)
        assertNotNull(ProfileFrames.visibleFrame(earned))
        val inactive = earned.copy(benefitsActive = false)
        assertNull(ProfileFrames.visibleFrame(inactive))
        assertEquals(500L, inactive.xp)
        assertEquals("dragon", inactive.selectedFrameId)
        assertEquals(ProfileFrames.visibleFrame(earned), ProfileFrames.visibleFrame(inactive.copy(benefitsActive = true)))
    }

    @Test fun eachLevelOffersMasculineAndFeminineStyles() {
        for (level in 1..4) {
            for (style in FrameStyle.values()) {
                assertTrue(ProfileFrames.all.count { it.minimumLevel == level && it.style == style } >= 2)
            }
        }
    }

    @Test fun higherLevelsIncludeEarlierFrames() {
        for (level in 1..4) {
            val unlocked = ProfileFrames.all.filter { ProfileFrames.canSelect(it.id, level) }
            assertEquals(level * 5, unlocked.size)
            assertTrue(unlocked.all { it.minimumLevel <= level })
        }
    }

    @Test fun downgradeHidesPreviouslySelectedHighLevelFrame() {
        val premium = ProfileFrameSelection("owner", 4, "royal_purple")
        assertNotNull(ProfileFrames.visibleFrame(premium))
        assertNull(ProfileFrames.visibleFrame(premium.copy(level = 1)))
        assertNotNull(ProfileFrames.visibleFrame(premium.copy(level = 1, selectedFrameId = "heart")))
    }

    @Test fun absentMalformedAndFutureSelectionsFallBackToPlainAvatar() {
        assertNull(ProfileFrames.visibleFrame(null))
        assertNull(ProfileFrames.visibleFrame(ProfileFrameSelection("owner")))
        assertNull(ProfileFrames.visibleFrame(ProfileFrameSelection("owner", 4, "future-frame")))
        for (level in listOf(-1, 0, 5, Int.MAX_VALUE)) {
            assertFalse(ProfileFrames.canSelect("heart", level))
            assertNull(ProfileFrames.visibleFrame(ProfileFrameSelection("owner", level, "heart")))
        }
    }

    @Test fun removalIsAlwaysPossibleAndUnknownIdsCannotBeSelected() {
        for (level in 0..4) assertTrue(ProfileFrames.canSelect(null, level))
        assertFalse(ProfileFrames.canSelect("", 4))
        assertFalse(ProfileFrames.canSelect("not-in-catalog", 4))
    }
}
