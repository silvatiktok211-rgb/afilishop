package com.afilishop.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConversationRpcIdTest {
    private val id = "d14735b0-5b8d-43e3-83b2-6a6f5ffbfe2d"
    @Test fun postgrestJsonScalarAndPlainUuidResolveToSameId() {
        assertEquals(id, parseConversationRpcId("\"$id\""))
        assertEquals(id, parseConversationRpcId("  $id  "))
    }
    @Test fun invalidResponseNeverBecomesNavigationRoute() {
        for (raw in listOf("", "null", "{}", "[\"$id\"]", "1-1-1-1-1", "\"$id/extra\"", "\"$id")) {
            assertNull(parseConversationRpcId(raw))
        }
    }
}
