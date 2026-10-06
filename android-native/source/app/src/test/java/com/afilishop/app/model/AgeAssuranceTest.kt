package com.afilishop.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgeAssuranceTest {
    @Test
    fun onlyVerifiedAdultAllowsSocialFeatures() {
        assertTrue(AgeAccessStatus.VERIFIED_18_PLUS.socialFeaturesAllowed)
        assertFalse(AgeAccessStatus.AGE_UNVERIFIED.socialFeaturesAllowed)
        assertFalse(AgeAccessStatus.VERIFICATION_REQUIRED.socialFeaturesAllowed)
        assertFalse(AgeAccessStatus.RESTRICTED_UNDER_18.socialFeaturesAllowed)
    }

    @Test
    fun wireValuesFailClosed() {
        assertEquals(
            AgeAccessStatus.VERIFIED_18_PLUS,
            AgeAccessStatus.fromWire("verified_18_plus"),
        )
        assertEquals(
            AgeAccessStatus.RESTRICTED_UNDER_18,
            AgeAccessStatus.fromWire("restricted_under_18"),
        )
        assertEquals(
            AgeAccessStatus.VERIFICATION_REQUIRED,
            AgeAccessStatus.fromWire("verification_required"),
        )
        assertEquals(AgeAccessStatus.AGE_UNVERIFIED, AgeAccessStatus.fromWire("not_shared"))
        assertEquals(AgeAccessStatus.AGE_UNVERIFIED, AgeAccessStatus.fromWire(null))
        assertEquals(AgeAccessStatus.AGE_UNVERIFIED, AgeAccessStatus.fromWire("unexpected"))
    }

    @Test
    fun ageBandsMapExplicitly() {
        assertEquals(AgeBand.UNDER_13, AgeBand.fromWire("under_13"))
        assertEquals(AgeBand.TEEN_13_17, AgeBand.fromWire("teen_13_17"))
        assertEquals(AgeBand.ADULT_18_PLUS, AgeBand.fromWire("adult_18_plus"))
        assertEquals(AgeBand.UNKNOWN, AgeBand.fromWire(null))
        assertEquals(AgeBand.UNKNOWN, AgeBand.fromWire("unexpected"))
    }

    @Test
    fun checkingStateRequiresCanonicalBirthDateBeforePlay() {
        val missingDob = AgeAssuranceRow(
            userId = "u1",
            declaredBirthDate = null,
            status = "verified_18_plus",
            ageBandWire = "adult_18_plus",
        )
        assertEquals(AgeCheckState.NEEDS_BIRTH_DATE, AgeCheckState.from(missingDob))
    }

    @Test
    fun checkingStateSeparatesChildTeenAndAdult() {
        assertEquals(
            AgeCheckState.RESTRICTED_UNDER_13,
            AgeCheckState.from(
                AgeAssuranceRow(
                    userId = "child",
                    declaredBirthDate = "2018-01-01",
                    status = "restricted_under_18",
                    ageBandWire = "under_13",
                ),
            ),
        )
        assertEquals(
            AgeCheckState.RESTRICTED_13_17,
            AgeCheckState.from(
                AgeAssuranceRow(
                    userId = "teen",
                    declaredBirthDate = "2011-01-01",
                    status = "restricted_under_18",
                    ageBandWire = "teen_13_17",
                ),
            ),
        )
        assertEquals(
            AgeCheckState.VERIFIED_18_PLUS,
            AgeCheckState.from(
                AgeAssuranceRow(
                    userId = "adult",
                    declaredBirthDate = "1995-01-01",
                    status = "verified_18_plus",
                    ageBandWire = "adult_18_plus",
                ),
            ),
        )
    }
}
