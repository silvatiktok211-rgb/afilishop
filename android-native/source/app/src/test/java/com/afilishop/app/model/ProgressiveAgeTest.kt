package com.afilishop.app.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProgressiveAgeTest {
    @Test fun disabledProgressiveContractNeverRequestsIdentity() {
        val row = AgeAssuranceRow("user", "1997-08-15", contractVersion = 1,
            ageVerificationStatus = "self_declared", progressiveEnabled = false)
        assertEquals(AgeCheckState.CHECKING, AgeCheckState.from(row))
    }
    @Test fun adultDeclarationUsesNormalAccessWithoutDocument() {
        val row = AgeAssuranceRow("user", "1997-08-15", contractVersion = 1,
            ageVerificationStatus = "self_declared", progressiveEnabled = true, socialAllowed = true, adultAllowed = true)
        assertEquals(AgeCheckState.NORMAL_ACCESS, AgeCheckState.from(row))
        assertTrue(row.adultFeaturesAllowed)
    }
    @Test fun brazilianDateIsNormalAndConvertedOnlyAtSubmission() {
        assertEquals("15/08/1997", formatAgeBirthDateInput("15081997"))
        assertEquals("15/08/1997", formatAgeBirthDateInput("15/08/1997"))
        assertEquals("1997-08-15", ageBirthDateForSubmission("15/08/1997"))
    }
    @Test fun invalidCalendarDatesCannotBeSubmitted() {
        for (value in listOf("31/02/1997", "29/02/1997", "00/08/1997", "15/13/1997", "15/08/97")) {
            assertNull(ageBirthDateForSubmission(value))
        }
        assertEquals("2000-02-29", ageBirthDateForSubmission("29/02/2000"))
    }
    @Test fun teenIsAllowedSociallyButNotAdultFeatures() {
        val row = AgeAssuranceRow("user", "2011-08-15", progressiveEnabled = true,
            ageVerificationStatus = "self_declared", socialAllowed = true, adultAllowed = false)
        assertEquals(AgeCheckState.NORMAL_ACCESS, AgeCheckState.from(row))
        assertTrue(row.accessStatus.socialFeaturesAllowed)
        assertFalse(row.adultFeaturesAllowed)
    }
    @Test fun reviewDoesNotInheritLegacyApproval() {
        val row = AgeAssuranceRow("user", "1997-08-15", status = "verified_18_plus",
            progressiveEnabled = true, ageVerificationStatus = "under_review", socialAllowed = false)
        assertEquals(AgeCheckState.VERIFICATION_REQUIRED, AgeCheckState.from(row))
        assertFalse(row.accessStatus.socialFeaturesAllowed)
    }
    @Test fun bannedAccountAndMissingDobCannotBeBypassed() {
        val row = AgeAssuranceRow("user", "2017-08-15", progressiveEnabled = true, ageVerificationStatus = "banned_underage")
        assertEquals(AgeCheckState.RESTRICTED_UNDER_13, AgeCheckState.from(row))
        assertFalse(row.accessStatus.socialFeaturesAllowed)
        assertEquals(AgeCheckState.NEEDS_BIRTH_DATE, AgeCheckState.from(row.copy(declaredBirthDate = null)))
    }
    @Test fun networkFailureCannotGrantOldAdultAccess() {
        val row = AgeAssuranceRow("user", status = "verified_18_plus", progressiveEnabled = true, loadError = true)
        assertEquals(AgeCheckState.CHECKING, AgeCheckState.from(row))
        assertFalse(row.accessStatus.socialFeaturesAllowed)
    }
}

