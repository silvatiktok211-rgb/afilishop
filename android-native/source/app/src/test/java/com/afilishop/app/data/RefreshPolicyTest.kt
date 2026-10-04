package com.afilishop.app.data

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RefreshPolicyTest {
    @Test
    fun `refreshes missing content and reuses fresh content`() {
        var now = 1_000L
        val policy = RefreshPolicy(ttlMillis = 60_000L) { now }

        assertTrue(policy.shouldRefresh(hasContent = false))
        policy.markSuccess()
        assertFalse(policy.shouldRefresh(hasContent = true))

        now += 60_000L
        assertTrue(policy.shouldRefresh(hasContent = true))
    }

    @Test
    fun `forced refresh ignores freshness window`() {
        val policy = RefreshPolicy(ttlMillis = 60_000L) { 5_000L }
        policy.markSuccess()

        assertTrue(policy.shouldRefresh(hasContent = true, force = true))
    }
}