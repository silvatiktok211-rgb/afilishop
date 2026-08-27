package com.afilishop.app.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OAuthDeepLinkTest {
    @Test
    fun recognizesCustomSchemeFallback() {
        assertTrue(
            OAuthDeepLink.isGoogleCallback(
                "afilishop://oauth-callback?oauth_state=abc#access_token=token",
            ),
        )
    }

    @Test
    fun recognizesNativeSupabasePkceCallback() {
        assertTrue(
            OAuthDeepLink.isGoogleCallback(
                "afilishop://auth-callback?code=authorization-code",
            ),
        )
        assertEquals(
            "authorization-code",
            OAuthDeepLink.parameters(
                "afilishop://auth-callback?code=authorization-code",
            )["code"],
        )
    }

    @Test
    fun recognizesVerifiedHttpsAppLink() {
        assertTrue(
            OAuthDeepLink.isGoogleCallback(
                "https://afilishop.lovable.app/mobile-oauth-callback.html?oauth_state=abc#access_token=token",
            ),
        )
    }

    @Test
    fun rejectsRegularSiteAndUntrustedCallbackLinks() {
        assertFalse(OAuthDeepLink.isGoogleCallback("https://afilishop.lovable.app/login"))
        assertFalse(
            OAuthDeepLink.isGoogleCallback(
                "https://example.com/mobile-oauth-callback.html#access_token=token",
            ),
        )
    }

    @Test
    fun mergesDecodedQueryAndFragmentParameters() {
        val parameters = OAuthDeepLink.parameters(
            "afilishop://oauth-callback?oauth_state=state%2B%2F%3D" +
                "#access_token=access.value&refresh_token=refresh%20value",
        )

        assertEquals("state+/=", parameters["oauth_state"])
        assertEquals("access.value", parameters["access_token"])
        assertEquals("refresh value", parameters["refresh_token"])
    }
}
