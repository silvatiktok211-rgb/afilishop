package com.afilishop.app.model

import org.junit.Assert.*
import org.junit.Test

class SocialInteractionAccessTest {
    @Test fun administratorCanTestSocialActionsInInternalPreview() {
        assertTrue(socialInteractionAllowed(false, true, true))
    }
    @Test fun previewDoesNotUnlockOrdinaryAccounts() {
        assertFalse(socialInteractionAllowed(false, false, true))
    }
    @Test fun productionAdministratorStillRequiresAgeAssurance() {
        assertFalse(socialInteractionAllowed(false, true, false))
    }
    @Test fun verifiedAdultAccessWorksInBothBuilds() {
        assertTrue(socialInteractionAllowed(true, false, false))
        assertTrue(socialInteractionAllowed(true, false, true))
    }
}
