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
}
