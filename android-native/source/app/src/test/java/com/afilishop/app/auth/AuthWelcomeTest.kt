package com.afilishop.app.auth

import org.junit.Assert.*
import org.junit.Test

class AuthWelcomeTest {
    @Test fun firstVisitWithoutSuccessfulAuthenticationIsNotAReturn() {
        val first = AuthWelcomeHistory()
        assertFalse(first.isReturning(""))
        assertFalse(first.isReturning("novo@exemplo.com"))
    }

    @Test fun typingAnEmailDoesNotMarkAnAccountAsReturning() {
        val first = AuthWelcomeHistory()
        repeat(3) { assertFalse(first.isReturning("teste@exemplo.com")) }
        assertFalse(first.hasCompletedSignIn)
        assertTrue(first.accountFingerprints.isEmpty())
    }

    @Test fun returningEmailIgnoresWhitespaceAndLetterCase() {
        val known = AuthWelcomeHistory(true, setOf(authAccountFingerprint("USER@exemplo.com")))
        assertTrue(known.isReturning(" user@EXEMPLO.com "))
    }

    @Test fun switchingToAnUnknownEmailDoesNotInheritThePreviousAccountGreeting() {
        val known = AuthWelcomeHistory(true, setOf(authAccountFingerprint("dono@exemplo.com")))
        assertTrue(known.isReturning("dono@exemplo.com"))
        assertFalse(known.isReturning("novo@exemplo.com"))
        assertTrue(known.isReturning("dono@exemplo.com"))
    }

    @Test fun emptyFormUsesPreviousSuccessfulAccessAsAPresentationHint() {
        assertTrue(AuthWelcomeHistory(true).isReturning(""))
        assertTrue(AuthWelcomeHistory(true).isReturning("   "))
    }

    @Test fun fingerprintDoesNotContainReadableEmailAndSeparatesAccounts() {
        val a = authAccountFingerprint("a@exemplo.com")
        assertEquals(64, a.length)
        assertFalse(a.contains("@"))
        assertNotEquals(a, authAccountFingerprint("b@exemplo.com"))
    }

    @Test fun dateEntryUsesBrazilianFormatAndLimitsEightDigits() {
        assertEquals("15/08/1997", authBirthDateInput("15081997"))
        assertEquals("15/08/1997", authBirthDateInput("15/08/1997extra123"))
        assertEquals("15/0", authBirthDateInput("150"))
        assertEquals("", authBirthDateInput(""))
    }

    @Test fun displayDateIsConvertedWithoutChangingItsMeaning() {
        assertEquals("1997-08-15", authBirthDateIso("15/08/1997"))
        assertEquals("2000-02-29", authBirthDateIso("29/02/2000"))
    }

    @Test fun invalidDatesCannotBeSubmittedAsValidBirthDates() {
        assertNull(authBirthDateIso("31/02/1997"))
        assertNull(authBirthDateIso("29/02/1997"))
        assertNull(authBirthDateIso("15/13/1997"))
        assertNull(authBirthDateIso("15/08/199"))
    }
}
