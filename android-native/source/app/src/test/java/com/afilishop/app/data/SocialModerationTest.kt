package com.afilishop.app.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.*
import org.junit.Test

class SocialModerationTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test fun `accepted receipt preserves published id`() {
        val receipt = json.decodeFromString<SocialModerationReceipt>("""{"accepted":true,"id":"post-id","reason":"allowed","strikes":0,"blocked_until":null,"conversation_locked":false}""")
        assertSame(receipt, receipt.requireAccepted())
        assertEquals("post-id", receipt.id)
    }

    @Test fun `rejected receipt never looks like a successful write`() {
        val receipt = SocialModerationReceipt(reason = "profanity", strikes = 1)
        try { receipt.requireAccepted(); fail("must reject") }
        catch (rejected: SocialModerationRejected) {
            assertSame(receipt, rejected.receipt)
            assertTrue(backendFailureMessage(rejected, "comentário").contains("primeiro aviso"))
        }
    }

    @Test fun `missing accepted field fails closed`() {
        assertFalse(json.decodeFromString<SocialModerationReceipt>("""{"reason":"unknown"}""").accepted)
    }

    @Test fun `evidence is never shown in a user warning`() {
        val receipt = json.decodeFromString<SocialModerationReceipt>("""{"accepted":false,"reason":"minor_age_exchange","conversation_locked":true,"content":"sensitive-test-text","context":{"age":13}}""")
        assertTrue(receipt.userMessage().contains("segurança"))
        assertFalse(receipt.userMessage().contains("13"))
        assertFalse(receipt.userMessage().contains("sensitive-test-text"))
    }

    @Test fun `comment age exchange warning does not mention a nonexistent conversation`() {
        assertTrue(SocialModerationReceipt(reason="minor_age_exchange").userMessage().contains("comentário"))
    }

    @Test fun `light pause leaves whole app usable and handles invalid date`() {
        val receipt = SocialModerationReceipt(reason="comment_pause", blockedUntil="invalid")
        assertTrue(receipt.userMessage().contains("continuar usando o app"))
        assertTrue(SocialModerationReceipt(reason="comment_pause", blockedUntil="2026-10-08T21:30:00+00:00")
            .userMessage().contains("08/10"))
    }

    @Test fun `submission keeps ordering of text and reply target and request identifier`() {
        val payload = socialTextSubmission("video","video-id","  Minha resposta  ",parentId="parent-id",requestId="stable-request-id")
        assertEquals("Minha resposta",payload["_content"]?.jsonPrimitive?.contentOrNull)
        assertEquals("parent-id",payload["_parent_id"]?.jsonPrimitive?.contentOrNull)
        assertEquals("stable-request-id",payload["_request_id"]?.jsonPrimitive?.contentOrNull)
    }

    @Test fun `independent gestures get independent identifiers`() {
        assertNotEquals(socialTextSubmission("message","conversation","Olá")["_request_id"],
            socialTextSubmission("message","conversation","Olá")["_request_id"])
        assertNotEquals(socialTextEdit("message","id","Olá")["_request_id"],socialTextEdit("message","id","Olá")["_request_id"])
    }
}
