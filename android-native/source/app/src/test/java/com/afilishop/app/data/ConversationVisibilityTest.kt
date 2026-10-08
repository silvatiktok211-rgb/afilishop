package com.afilishop.app.data

import org.junit.Assert.*
import org.junit.Test

class ConversationVisibilityTest {
    private val hidden = "2026-10-08T16:00:00Z"
    @Test fun oldAndEmptyConversationsStayRemoved() {
        assertTrue(conversationHiddenAt(hidden, "2026-10-08T15:59:00Z"))
        assertTrue(conversationHiddenAt(hidden, hidden))
        assertTrue(conversationHiddenAt(hidden, null))
    }
    @Test fun aNewMessageReopensTheConversation() {
        assertFalse(conversationHiddenAt(hidden, "2026-10-08T16:00:01Z"))
    }
    @Test fun serverTimezoneOffsetsUseTheSameInstant() {
        assertTrue(conversationHiddenAt(hidden, "2026-10-08T13:00:00-03:00"))
        assertFalse(conversationHiddenAt(hidden, "2026-10-08T13:00:01-03:00"))
    }
    @Test fun absentOrCorruptLocalStateDoesNotHideConversations() {
        assertFalse(conversationHiddenAt(null, hidden))
        assertFalse(conversationHiddenAt("invalid", hidden))
    }
}
