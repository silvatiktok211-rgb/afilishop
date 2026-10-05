package com.afilishop.app.model

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

class AgeAssuranceTest {
    @Test
    fun `only verified adult status unlocks social features`() {
        assertFalse(AgeAccessStatus.AGE_UNVERIFIED.socialFeaturesAllowed)
        assertFalse(AgeAccessStatus.VERIFICATION_REQUIRED.socialFeaturesAllowed)
        assertFalse(AgeAccessStatus.RESTRICTED_UNDER_18.socialFeaturesAllowed)
        assertTrue(AgeAccessStatus.VERIFIED_18_PLUS.socialFeaturesAllowed)
    }

    @Test
    fun `wire status fails closed for unknown values`() {
        assertEquals(
            AgeAccessStatus.AGE_UNVERIFIED,
            AgeAccessStatus.fromWire("unexpected_status"),
        )
        assertEquals(
            AgeAccessStatus.AGE_UNVERIFIED,
            AgeAccessStatus.fromWire(null),
        )
    }

    @Test
    fun `wire status maps every supported backend state`() {
        assertEquals(
            AgeAccessStatus.AGE_UNVERIFIED,
            AgeAccessStatus.fromWire("age_unverified"),
        )
        assertEquals(
            AgeAccessStatus.VERIFICATION_REQUIRED,
            AgeAccessStatus.fromWire("verification_required"),
        )
        assertEquals(
            AgeAccessStatus.RESTRICTED_UNDER_18,
            AgeAccessStatus.fromWire("restricted_under_18"),
        )
        assertEquals(
            AgeAccessStatus.VERIFIED_18_PLUS,
            AgeAccessStatus.fromWire("verified_18_plus"),
        )
    }
}
