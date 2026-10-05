package com.afilishop.app.age

import com.afilishop.app.model.PlayAgeSignalSubmission
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FakeAgeVerificationProviderTest {
    @Test
    fun adultFakeReturnsOpenEndedAdultRange() {
        var received: PlayAgeSignalSubmission? = null
        FakeAgeVerificationProvider(adult = true).request(
            onResult = { received = it },
            onError = { error(it) },
        )
        assertEquals("shared", received?.status)
        assertEquals(18, received?.ageLower)
        assertNull(received?.ageUpper)
    }

    @Test
    fun minorFakeReturnsRestrictedRange() {
        var received: PlayAgeSignalSubmission? = null
        FakeAgeVerificationProvider(adult = false).request(
            onResult = { received = it },
            onError = { error(it) },
        )
        assertEquals("shared", received?.status)
        assertEquals(16, received?.ageLower)
        assertEquals(17, received?.ageUpper)
    }
}
