package com.afilishop.app.notifications

import org.junit.Assert.*
import org.junit.Test

class NotificationRoutesTest {
    private val id = "00000000-0000-0000-0000-000000000001"
    @Test fun applicationTargetsAreResolved() {
        assertEquals("videos/$id", notificationDestination("/videos?v=$id"))
        assertEquals("conversation/$id", notificationDestination("/mensagens/$id"))
        assertEquals("profile/$id", notificationDestination("https://afilishop.lovable.app/perfil/$id"))
        assertEquals("product/$id", notificationDestination("/produto/$id"))
        assertEquals("settings", notificationDestination("/conta/configuracoes"))
        assertEquals("commercial-account", notificationDestination("/commercial-account"))
    }
    @Test fun specificNotificationTargetsArePreserved() {
        val comment = "00000000-0000-0000-0000-000000000002"
        assertEquals("videos/$id?activityComment=$comment", notificationDestination("/videos?v=$id&commentId=$comment"))
        assertEquals("videos/$id?activityComment=$comment", notificationDestination("videos/$id?activityComment=$comment"))
        assertEquals("videos/$id?activityComment=$comment", notificationEventDestination("/videos?v=$id", "video_reply", commentId = comment))
        assertEquals("videos/$id?activityComment=open", notificationEventDestination("/videos?v=$id", "video_comment"))
        assertEquals("conversation/$id", notificationEventDestination("/mensagens", "new_message", conversationId = id))
        assertEquals("conversation/$id", notificationDestination("/mensagens?conversation_id=$id"))
        assertEquals("videos/$id", notificationDestination("/videos?v=$id&commentId=invalid"))
    }
    @Test fun externalAndMalformedLinksAreRejected() {
        for (link in listOf("https://evil.example/perfil/$id", "https://afilishop.lovable.app.evil.example/perfil/$id",
            "//evil.example/perfil/$id", "https://user@afilishop.lovable.app/perfil/$id", "/videos?v=missing",
            "/perfil/invalid", "/missing", "javascript:alert(1)", "/videos?v=%2Fprofile")) {
            assertNull(link, notificationDestination(link))
        }
    }
}
