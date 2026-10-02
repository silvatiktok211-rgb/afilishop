package com.afilishop.app.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OAuthDeepLinkTest {
    @Test
    fun requestsGoogleAccountSelectionWithoutStoreLoginForBothPackages() {
        val state = "AfiliShopState_0123456789abcdef0123456789"
        for (appPackage in listOf("com.afilishop.app", "com.afilishop.app.debug")) {
            val url = OAuthDeepLink.managedGoogleUrl("https://afilishop.lovable.app/", state, appPackage)
            assertNotNull(url)
            assertTrue(url!!.startsWith("https://afilishop.lovable.app/~oauth/initiate?"))
            val parameters = OAuthDeepLink.parameters(url)
            assertEquals("google", parameters["provider"])
            assertEquals(state, parameters["state"])
            assertEquals("select_account", parameters["prompt"])
            val callback = parameters["redirect_uri"].orEmpty()
            assertTrue(callback.startsWith("https://afilishop.lovable.app/mobile-oauth-callback.html?"))
            assertEquals(state, OAuthDeepLink.parameters(callback)["oauth_state"])
            assertEquals(appPackage, OAuthDeepLink.parameters(callback)["app_package"])
            assertFalse(url.contains("/auth/v1/authorize"))
            assertFalse(url.contains("/login"))
        }
    }

    @Test
    fun refusesUntrustedSiteLoginDestinations() {
        val state = "AfiliShopState_0123456789abcdef0123456789"
        val untrusted = listOf(
            "http://afilishop.lovable.app",
            "https://afilishop.lovable.app.evil.example",
            "https://afilishop.lovable.app@evil.example",
            "https://user@afilishop.lovable.app",
            "https://afilishop.lovable.app:8443",
            "https://afilishop.lovable.app?next=https://evil.example",
            "https://afilishop.lovable.app#fragment",
            "https://afilishop.lovable.app/unexpected",
        )
        for (baseUrl in untrusted) {
            assertEquals(baseUrl, null, OAuthDeepLink.managedGoogleUrl(baseUrl, state, "com.afilishop.app"))
        }
    }

    @Test
    fun refusesInvalidMobileStateOrPackage() {
        val baseUrl = "https://afilishop.lovable.app"
        val state = "AfiliShopState_0123456789abcdef0123456789"
        for (invalidState in listOf("short", "a".repeat(129), state + "&next=evil", state + "#token")) {
            assertEquals(null, OAuthDeepLink.managedGoogleUrl(baseUrl, invalidState, "com.afilishop.app"))
        }
        assertEquals(null, OAuthDeepLink.managedGoogleUrl(baseUrl, state, "com.fake.app"))
    }

    @Test
    fun buildsDirectSupabaseGoogleFlow() {
        val state = "AfiliShopState_0123456789abcdef0123456789"
        val url = OAuthDeepLink.supabaseGoogleUrl(
            supabaseUrl = "https://mdfmqslxlpwjczleyfjn.supabase.co",
            state = state,
            appPackage = "com.afilishop.app",
        )

        assertNotNull(url)
        assertTrue(url!!.startsWith("https://mdfmqslxlpwjczleyfjn.supabase.co/auth/v1/authorize?"))
        val parameters = OAuthDeepLink.parameters(url)
        assertEquals("google", parameters["provider"])

        val callback = parameters["redirect_to"].orEmpty()
        assertTrue(callback.startsWith("afilishop://oauth-callback?"))
        val callbackParameters = OAuthDeepLink.parameters(callback)
        assertEquals(state, callbackParameters["oauth_state"])
        assertEquals("com.afilishop.app", callbackParameters["app_package"])
    }

    @Test
    fun buildsLovableManagedGoogleFlowWithoutOpeningTheSite() {
        val state = "AfiliShopState_0123456789abcdef0123456789"
        val url = OAuthDeepLink.managedGoogleUrl(
            appBaseUrl = "https://afilishop.lovable.app",
            state = state,
            appPackage = "com.afilishop.app",
        )

        assertNotNull(url)
        assertTrue(url!!.startsWith("https://afilishop.lovable.app/~oauth/initiate?"))
        assertFalse(url.contains("/login"))
        assertFalse(url.contains("mobile_oauth=google"))

        val brokerParameters = OAuthDeepLink.parameters(url)
        assertEquals("google", brokerParameters["provider"])
        assertEquals(state, brokerParameters["state"])
        assertEquals("select_account", brokerParameters["prompt"])

        val callback = brokerParameters["redirect_uri"].orEmpty()
        assertTrue(callback.startsWith("https://afilishop.lovable.app/mobile-oauth-callback.html?"))
        val callbackParameters = OAuthDeepLink.parameters(callback)
        assertEquals(state, callbackParameters["oauth_state"])
        assertEquals("com.afilishop.app", callbackParameters["app_package"])
    }

    @Test
    fun refusesUntrustedManagedOAuthInputs() {
        val state = "AfiliShopState_0123456789abcdef0123456789"
        assertEquals(
            null,
            OAuthDeepLink.managedGoogleUrl(
                "https://example.com",
                state,
                "com.afilishop.app",
            ),
        )
        assertEquals(
            null,
            OAuthDeepLink.managedGoogleUrl(
                "https://afilishop.lovable.app",
                "short",
                "com.fake.app",
            ),
        )
    }

    @Test
    fun recognizesCustomSchemeFallback() {
        assertTrue(
            OAuthDeepLink.isGoogleCallback(
                "afilishop://oauth-callback?oauth_state=abc&access_token=token",
            ),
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
        assertFalse(OAuthDeepLink.isGoogleCallback("https://afilishop.lovable.app/"))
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
