package com.afilishop.app.data

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QualifiedVideoViewRequestsTest {
    private class Store : VideoViewGuestStore {
        var token: String? = null
        override fun read() = token
        override fun write(token: String?) { this.token = token }
    }
    private class Fixture {
        val store = Store()
        var actor = "user-1"
        var now = 0L
        var starts = 0
        var confirmations = 0
        val waits = mutableListOf<Long>()
        val confirmedTokens = mutableListOf<String>()
        var start: suspend (String?) -> QualifiedVideoViewStart = {
            QualifiedVideoViewStart(ok = true, viewToken = "server-challenge", viewsCount = 40)
        }
        var receipt: suspend (String, Long, String?) -> QualifiedVideoViewReceipt = { _, watched, _ ->
            assertEquals(3_000L, watched)
            QualifiedVideoViewReceipt(ok = true, counted = true, viewsCount = 41)
        }
        var afterWait: () -> Unit = {}
        fun client() = QualifiedVideoViewRequests(
            store, { actor },
            beginRequest = { _, _, guest -> starts++; start(guest) },
            confirmRequest = { token, watched, guest ->
                confirmations++; confirmedTokens += token; receipt(token, watched, guest)
            },
            clock = { now },
            wait = { ms -> waits += ms; now += ms; afterWait() },
        )
    }

    @Test
    fun lessThanThreeSecondsMakesNoRequests() = runBlocking {
        val fixture = Fixture()
        assertNull(fixture.client().confirm("video", "impression", 2_999))
        assertEquals(0, fixture.starts)
        assertEquals(0, fixture.confirmations)
    }

    @Test
    fun startIsIdempotentAndConfirmationUsesServerIssuedChallenge() = runBlocking {
        val fixture = Fixture()
        val client = fixture.client()
        client.begin("video", "impression")
        client.begin("video", "impression")
        fixture.now = 3_000
        val result = client.confirm("video", "impression", 3_000)
        assertEquals(1, fixture.starts)
        assertEquals(listOf("server-challenge"), fixture.confirmedTokens)
        assertEquals(41L, result?.viewsCount)
        assertTrue(result?.counted == true)
    }

    @Test
    fun delayedServerStartIsConservativelyTimedFromAcknowledgement() = runBlocking {
        val fixture = Fixture()
        fixture.start = { fixture.now += 2_000; QualifiedVideoViewStart(ok = true, viewToken = "nonce") }
        val client = fixture.client()
        client.begin("video", "impression")
        fixture.now = 3_000 // Local playback qualified; server acknowledged at 2s.
        client.confirm("video", "impression", 3_000)
        assertEquals(listOf(2_000L), fixture.waits)
        assertEquals(5_000L, fixture.now)
        assertEquals(1, fixture.confirmations)
    }

    @Test
    fun guestIdentityIsReusedAfterClientRecreation() = runBlocking {
        val fixture = Fixture()
        fixture.actor = "guest"
        fixture.start = { guest ->
            if (fixture.starts == 1) {
                assertNull(guest)
                QualifiedVideoViewStart(ok = true, viewToken = "one", viewerToken = "opaque-guest")
            } else {
                assertEquals("opaque-guest", guest)
                QualifiedVideoViewStart(ok = true, viewToken = "two")
            }
        }
        fixture.client().begin("video", "first")
        fixture.client().begin("video", "second")
        assertEquals("opaque-guest", fixture.store.token)
        assertEquals(2, fixture.starts)
    }

    @Test
    fun expiredGuestCredentialIsReplacedOnlyAfterServerRejection() = runBlocking {
        val fixture = Fixture()
        fixture.store.token = "expired"
        fixture.start = { guest ->
            if (guest == "expired") QualifiedVideoViewStart(reason = "invalid_guest")
            else QualifiedVideoViewStart(ok = true, viewToken = "nonce", viewerToken = "replacement")
        }
        val result = fixture.client().begin("video", "impression")
        assertTrue(result?.ok == true)
        assertEquals(2, fixture.starts)
        assertEquals("replacement", fixture.store.token)
    }

    @Test
    fun cooldownReturnsOfficialCountWithoutConfirmingOrIncrementingLocally() = runBlocking {
        val fixture = Fixture()
        fixture.start = { QualifiedVideoViewStart(ok = true, reason = "cooldown", viewsCount = 57) }
        val result = fixture.client().confirm("video", "impression", 3_000)
        assertEquals(57L, result?.viewsCount)
        assertFalse(result?.counted ?: true)
        assertEquals(0, fixture.confirmations)
    }

    @Test
    fun earlyResponseHasOneBoundedRetryWithSameToken() = runBlocking {
        val fixture = Fixture()
        fixture.receipt = { _, _, _ ->
            if (fixture.confirmations == 1) QualifiedVideoViewReceipt(reason = "too_early", retryAfterMs = 100)
            else QualifiedVideoViewReceipt(ok = true, counted = true, viewsCount = 41)
        }
        val result = fixture.client().confirm("video", "impression", 3_000)
        assertEquals(listOf("server-challenge", "server-challenge"), fixture.confirmedTokens)
        assertEquals(listOf(3_000L, 150L), fixture.waits)
        assertTrue(result?.counted == true)
    }

    @Test
    fun repeatedTooEarlyResponseDoesNotCreateRetryLoop() = runBlocking {
        val fixture = Fixture()
        fixture.receipt = { _, _, _ -> QualifiedVideoViewReceipt(reason = "too_early", retryAfterMs = 60_000) }
        val result = fixture.client().confirm("video", "impression", 3_000)
        assertEquals("too_early", result?.reason)
        assertEquals(2, fixture.confirmations)
        assertEquals(listOf(3_000L, 3_050L), fixture.waits)
    }

    @Test
    fun changingAccountDuringWaitDoesNotConfirmForAnotherUser() = runBlocking {
        val fixture = Fixture()
        fixture.afterWait = { fixture.actor = "user-2" }
        assertNull(fixture.client().confirm("video", "impression", 3_000))
        assertEquals(0, fixture.confirmations)
    }

    @Test
    fun missingRpcOrDisconnectedAnalyticsDoesNotStopPlaybackOrInventViews() = runBlocking {
        val missing = Fixture()
        missing.start = { throw IOException("RPC not deployed") }
        assertNull(missing.client().confirm("video", "impression", 3_000))
        assertEquals(0, missing.confirmations)
        val disconnected = Fixture()
        disconnected.receipt = { _, _, _ -> throw IOException("response lost") }
        assertNull(disconnected.client().confirm("video", "impression", 3_000))
        assertEquals(1, disconnected.confirmations)
    }

    @Test
    fun duplicateAcknowledgementCarriesTheSameOfficialCount() = runBlocking {
        val fixture = Fixture()
        fixture.receipt = { _, _, _ -> QualifiedVideoViewReceipt(ok = true, reason = "duplicate", viewsCount = 41) }
        val client = fixture.client()
        assertEquals(41L, client.confirm("video", "impression", 3_000)?.viewsCount)
        assertEquals(41L, client.confirm("video", "impression", 3_000)?.viewsCount)
        assertEquals(1, fixture.starts)
    }

    @Test(expected = CancellationException::class)
    fun coroutineCancellationStillCancelsTheOperation() {
        val fixture = Fixture()
        fixture.start = { throw CancellationException("account changed") }
        runBlocking { fixture.client().begin("video", "impression") }
    }
}
