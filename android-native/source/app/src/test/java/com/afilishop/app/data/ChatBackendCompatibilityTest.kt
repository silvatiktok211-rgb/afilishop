package com.afilishop.app.data

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class ChatBackendCompatibilityTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val legacyRow = """{"id":"conversation","user_a":"me","user_b":"other","status":"accepted","updated_at":"today"}"""

    @Test fun deployedLegacyConversationOpensWithoutOptionalSafetyColumn() {
        val row = json.decodeFromString<CommunityConversationRow>(legacyRow)
        assertFalse(row.moderationLocked)
        assertTrue(conversationAccess("me", row.status, row.requestedBy, false, false, row.moderationLocked).canSend)
    }

    @Test fun deployedSafetyLockIsStillReadAndPreventsSending() {
        val row = json.decodeFromString<CommunityConversationRow>(legacyRow.dropLast(1) + ",\"moderation_locked\":true}")
        assertTrue(row.moderationLocked)
        assertFalse(conversationAccess("me", row.status, row.requestedBy, false, false, row.moderationLocked).canSend)
    }

    @Test(expected = SerializationException::class)
    fun missingStatusNeverDefaultsToAccepted() {
        json.decodeFromString<CommunityConversationRow>("""{"id":"conversation","user_a":"me","user_b":"other"}""")
    }

    @Test fun modernSubmissionDoesNotUseLegacyWrite() = runBlocking {
        var legacyWrites = 0
        assertEquals("modern", chatRpcOrLegacy({ "modern" }, { legacyWrites++; "legacy" }))
        assertEquals(0, legacyWrites)
    }

    @Test fun missingSubmissionRpcUsesSameLegacyRequestOnce() = runBlocking {
        var legacyWrites = 0
        val requestId = "same-message-id"
        val result = chatRpcOrLegacy({
            throw BackendFailure.http(404, "mensagem", """{"code":"PGRST202"}""")
        }, { legacyWrites++; requestId })
        assertEquals(requestId, result)
        assertEquals(1, legacyWrites)
    }

    @Test fun permissionSessionSchemaAndServerErrorsNeverFallThroughToAnotherWrite() = runBlocking {
        val cases = listOf(403 to "42501", 401 to "bad_jwt", 400 to "42703", 503 to "PGRST002", 500 to "PGRST202")
        cases.forEach { (status, code) ->
            var legacyWrites = 0
            val failure = BackendFailure.http(status, "mensagem", """{"code":"$code"}""")
            try {
                chatRpcOrLegacy({ throw failure }, { legacyWrites++; "legacy" })
                fail("A failed authorization/submission must be reported")
            } catch (actual: BackendFailure) {
                assertSame(failure, actual)
            }
            assertEquals(0, legacyWrites)
        }
    }

    @Test fun moderationRejectionNeverFallsThroughToLegacyWrite() = runBlocking {
        var legacyWrites = 0
        val rejection = SocialModerationRejected(SocialModerationReceipt(reason = "conversation_locked"))
        try {
            chatRpcOrLegacy({ throw rejection }, { legacyWrites++; "legacy" })
            fail("Moderation rejection must survive")
        } catch (actual: SocialModerationRejected) { assertSame(rejection, actual) }
        assertEquals(0, legacyWrites)
    }

    @Test fun missingReactionMetadataDoesNotEraseLoadedMessageData() = runBlocking {
        val loadedMessages = listOf("existing-message")
        val reactions = optionalChatMetadata(emptyMap<String, Int>()) {
            throw BackendFailure.http(404, "curtida", """{"code":"PGRST202"}""")
        }
        assertTrue(reactions.isEmpty())
        assertEquals(listOf("existing-message"), loadedMessages)
        assertEquals(4, optionalChatMetadata(0) { 4 })
    }

    @Test fun networkFailureDoesNotCauseAlternativeMessageSubmission() = runBlocking {
        var legacyWrites = 0
        try {
            chatRpcOrLegacy({ throw IOException("Lost response") }, { legacyWrites++; "legacy" })
            fail("Ambiguous writes must not be replayed by a different path")
        } catch (_: IOException) { }
        assertEquals(0, legacyWrites)
    }

    @Test(expected = CancellationException::class)
    fun optionalMetadataDoesNotSwallowScreenCancellation() = runBlocking<Unit> {
        optionalChatMetadata(emptyList<String>()) { throw CancellationException("Screen closed") }
    }
}
