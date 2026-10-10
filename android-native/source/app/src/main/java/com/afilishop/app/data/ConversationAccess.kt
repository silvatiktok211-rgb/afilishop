package com.afilishop.app.data

internal data class ConversationAccess(val canCompose: Boolean, val canSend: Boolean)

/** Drafting does not require an accepted request; sending still does. */
internal fun conversationAccess(
    viewerId: String?,
    status: String?,
    requestedBy: String?,
    hasOwnMessage: Boolean,
    blocked: Boolean,
    moderationLocked: Boolean,
): ConversationAccess {
    val canCompose = !viewerId.isNullOrBlank() && !blocked && !moderationLocked
    val firstOutgoingRequest = status == "pending" && requestedBy == viewerId && !hasOwnMessage
    return ConversationAccess(canCompose, canCompose && (status == "accepted" || firstOutgoingRequest))
}
