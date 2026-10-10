package com.afilishop.app.data

import org.junit.Assert.*
import org.junit.Test

class ConversationAccessTest {
    private fun access(status: String?, requester: String? = "me", sent: Boolean = false,
        blocked: Boolean = false, locked: Boolean = false, viewer: String? = "me") =
        conversationAccess(viewer, status, requester, sent, blocked, locked)

    @Test fun missingConversationAllowsDraftWithoutSending() {
        assertEquals(ConversationAccess(true, false), access(null))
    }

    @Test fun acceptedEmptyConversationAllowsFirstMessage() {
        assertEquals(ConversationAccess(true, true), access("accepted"))
    }

    @Test fun incomingRequestAllowsDraftButRequiresAcceptanceToSend() {
        assertEquals(ConversationAccess(true, false), access("pending", "other"))
        assertEquals(ConversationAccess(true, true), access("accepted", "other"))
    }

    @Test fun outgoingRequestPermitsOnlyOneMessageUntilAccepted() {
        assertEquals(ConversationAccess(true, true), access("pending"))
        assertEquals(ConversationAccess(true, false), access("pending", sent = true))
        assertEquals(ConversationAccess(true, true), access("accepted", sent = true))
    }

    @Test fun missingRequesterDoesNotAuthorizePendingMessage() {
        assertEquals(ConversationAccess(true, false), access("pending", null))
    }

    @Test fun blockAndModerationLockPreventDraftingAndSending() {
        assertEquals(ConversationAccess(false, false), access("accepted", blocked = true))
        assertEquals(ConversationAccess(false, false), access("accepted", locked = true))
    }

    @Test fun signedOutViewerCannotSendEvenAcceptedConversation() {
        assertEquals(ConversationAccess(false, false), access("accepted", viewer = null))
        assertEquals(ConversationAccess(false, false), access("accepted", viewer = ""))
    }
}
