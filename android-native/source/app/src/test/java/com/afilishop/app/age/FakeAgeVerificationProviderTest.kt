package com.afilishop.app.age

import com.afilishop.app.model.PlayAgeSignalSubmission
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FakeAgeVerificationProviderTest {
    private fun signalFor(band: FakeAgeBand): PlayAgeSignalSubmission {
        var received: PlayAgeSignalSubmission? = null
        FakeAgeVerificationProvider(band).request(
            onResult = { received = it },
            onError = { error(it) },
        )
        return requireNotNull(received)
    }

    @Test
    fun adultFakeReturnsOpenEndedAdultRange() {
        val received = signalFor(FakeAgeBand.ADULT_18_PLUS)
        assertEquals("shared", received.status)
        assertEquals(18, received.ageLower)
        assertNull(received.ageUpper)
    }

    @Test
    fun teenFakeReturns13To17Range() {
        val received = signalFor(FakeAgeBand.TEEN_13_17)
        assertEquals(13, received.ageLower)
        assertEquals(17, received.ageUpper)
    }

    @Test
    fun childFakeReturnsUnder13Range() {
        val received = signalFor(FakeAgeBand.UNDER_13)
        assertEquals(0, received.ageLower)
        assertEquals(12, received.ageUpper)
    }
}
