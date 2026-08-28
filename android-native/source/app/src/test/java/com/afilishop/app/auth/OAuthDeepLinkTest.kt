package com.afilishop.app.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OAuthDeepLinkTest {
    @Test
    fun readsRecoveryTokensFromQueryAndFragment() {
        val parameters = OAuthDeepLink.parameters(
            "afilishop://reset-password?type=recovery" +
                "#access_token=access.value&refresh_token=refresh%20value",
        )

        assertEquals("recovery", parameters["type"])
        assertEquals("access.value", parameters["access_token"])
        assertEquals("refresh value", parameters["refresh_token"])
    }

    @Test
    fun decodesParametersWithoutOpeningAnyWebLogin() {
        val parameters = OAuthDeepLink.parameters(
            "afilishop://reset-password?email=deivid%2Bapp%40gmail.com",
        )

        assertEquals("deivid+app@gmail.com", parameters["email"])
    }

    @Test
    fun ignoresInvalidOrEmptyLinks() {
        assertTrue(OAuthDeepLink.parameters("").isEmpty())
        assertTrue(OAuthDeepLink.parameters("not a valid URI []").isEmpty())
    }
}
