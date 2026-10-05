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
    @Test
    fun `missing content and account change cannot reuse the refresh window`() {
        val policy = RefreshPolicy(45_000L) { 10_000L }
        policy.markSuccess()
        assertFalse(policy.shouldRefresh(true))
        assertTrue(policy.shouldRefresh(false))
        policy.invalidate()
        assertTrue(policy.shouldRefresh(true))
    }

    @Test
    fun `a backwards clock expires the refresh window`() {
        var now = 10_000L
        val policy = RefreshPolicy(60_000L) { now }
        policy.markSuccess()
        now = 9_000L
        assertTrue(policy.shouldRefresh(true))
    }
}
