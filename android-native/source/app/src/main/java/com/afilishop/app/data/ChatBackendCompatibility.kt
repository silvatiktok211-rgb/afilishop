package com.afilishop.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** SELECT * receives deployed safety fields without requiring a newer schema. */
@Serializable
internal data class CommunityConversationRow(
    val id: String,
    @SerialName("user_a") val userA: String,
    @SerialName("user_b") val userB: String,
    val status: String,
    @SerialName("requested_by") val requestedBy: String? = null,
    @SerialName("last_message_at") val lastMessageAt: String? = null,
    @SerialName("last_message_preview") val lastMessagePreview: String? = null,
    @SerialName("last_message_sender") val lastMessageSender: String? = null,
    @SerialName("pinned_by_a") val pinnedByA: Boolean = false,
    @SerialName("pinned_by_b") val pinnedByB: Boolean = false,
    @SerialName("unread_a") val unreadA: Int = 0,
    @SerialName("unread_b") val unreadB: Int = 0,
    @SerialName("moderation_locked") val moderationLocked: Boolean = false,
)

/**
 * Older deployments write through messages directly. Use that path only when
 * PostgREST explicitly reports the submission RPC missing. Both paths use the
 * viewer's JWT and the same RLS and database triggers; rejection, permission,
 * authentication and network failures must never fall through to another write.
 */
internal suspend fun <T> chatRpcOrLegacy(
    submit: suspend () -> T,
    legacy: suspend () -> T,
): T = try {
    submit()
} catch (failure: BackendFailure) {
    if (failure.status != 404 || failure.code != "PGRST202") throw failure
    legacy()
}

/** Reactions are optional metadata, not a prerequisite to display messages. */
internal suspend fun <T> optionalChatMetadata(
    fallback: T,
    load: suspend () -> T,
): T = try {
    load()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    fallback
}
