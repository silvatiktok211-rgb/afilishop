package com.afilishop.app.auth

import org.junit.Assert.assertEquals
import org.junit.Test

class NativeGoogleLoginTest {
    @Test
    fun googleReceivesLowercaseSha256OfRawNonce() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            NativeGoogleLogin.challenge("abc"),
        )
    }
}
