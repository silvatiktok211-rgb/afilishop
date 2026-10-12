package com.afilishop.app.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AgeGatePresentationTest {
    @Test fun coldStartDoesNotShowVerificationWhileSnapshotIsUnknown() {
        assertFalse(shouldPresentAgeGate(AgeCheckState.CHECKING, gateRequired = true, wasVisible = false))
    }

    @Test fun resolvedRestrictionAppearsAfterSilentStartup() {
        var visible = shouldPresentAgeGate(AgeCheckState.CHECKING, true, false)
        val review = AgeAssuranceRow("user", "1997-08-15", progressiveEnabled = true,
            ageVerificationStatus = "under_review", socialAllowed = false)
        visible = shouldPresentAgeGate(loadedAgeCheckState(review), true, visible)
        assertTrue(visible)
        assertFalse(review.accessStatus.socialFeaturesAllowed)
    }

    @Test fun explicitSubmissionAndRetryKeepExistingPromptVisible() {
        for (decision in listOf(AgeCheckState.NEEDS_BIRTH_DATE, AgeCheckState.VERIFICATION_REQUIRED,
            AgeCheckState.RESTRICTED_UNDER_13, AgeCheckState.RESTRICTED_13_17, AgeCheckState.RESTRICTED_UNDER_18)) {
            val visible = shouldPresentAgeGate(decision, true, false)
            assertTrue(visible)
            assertTrue(shouldPresentAgeGate(AgeCheckState.CHECKING, true, visible))
        }
    }

    @Test fun normalAccountAndSuccessfulVerificationDismissPrompt() {
        val normal = AgeAssuranceRow("user", "1997-08-15", progressiveEnabled = true,
            ageVerificationStatus = "self_declared", socialAllowed = true, readAllowed = true)
        assertEquals(AgeCheckState.NORMAL_ACCESS, loadedAgeCheckState(normal))
        assertFalse(shouldPresentAgeGate(loadedAgeCheckState(normal), false, false))
        assertFalse(shouldPresentAgeGate(loadedAgeCheckState(normal), false, true))
        assertFalse(shouldPresentAgeGate(AgeCheckState.VERIFIED_18_PLUS, false, true))
    }

    @Test fun failedLookupDoesNotInventMissingBirthdayOrGrantPermission() {
        val failed = AgeAssuranceRow("user", progressiveEnabled = true, loadError = true)
        for (snapshot in listOf(null, failed)) {
            assertEquals(AgeCheckState.CHECKING, loadedAgeCheckState(snapshot))
            assertFalse(shouldPresentAgeGate(loadedAgeCheckState(snapshot), true, false))
        }
        assertFalse(failed.accessStatus.socialFeaturesAllowed)
        assertFalse(failed.adultFeaturesAllowed)
    }

    @Test fun confirmedMissingBirthdayStillPrompts() {
        val missing = AgeAssuranceRow("user", progressiveEnabled = true,
            ageVerificationStatus = "pending_birth_date")
        assertEquals(AgeCheckState.NEEDS_BIRTH_DATE, loadedAgeCheckState(missing))
        assertTrue(shouldPresentAgeGate(loadedAgeCheckState(missing), true, false))
    }

    @Test fun logoutOrDeferredOptionalPromptClosesOverlay() {
        assertFalse(shouldPresentAgeGate(AgeCheckState.CHECKING, false, true))
        assertFalse(shouldPresentAgeGate(AgeCheckState.VERIFICATION_REQUIRED, false, true))
    }
}
