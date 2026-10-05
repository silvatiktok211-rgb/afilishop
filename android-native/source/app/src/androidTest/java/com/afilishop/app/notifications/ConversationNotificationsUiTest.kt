package com.afilishop.app.notifications

import android.app.NotificationManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*

class ConversationNotificationsUiTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val publisher = NativeNotificationPublisher(context)
    private val first = "conversation/11111111-1111-4111-8111-111111111111"
    private val second = "conversation/22222222-2222-4222-8222-222222222222"

    @Before fun prepare() {
        if (Build.VERSION.SDK_INT >= 33) {
            InstrumentationRegistry.getInstrumentation().uiAutomation
                .executeShellCommand("pm grant ${context.packageName} android.permission.POST_NOTIFICATIONS").close()
        }
        manager.cancelAll()
        val until = System.currentTimeMillis() + 5000
        while (manager.activeNotifications.isNotEmpty() && System.currentTimeMillis() < until) Thread.sleep(30)
    }
    @After fun cleanup() { manager.cancelAll() }

    private fun awaitMessages(route: String, count: Int, lastText: String? = null) {
        val until = System.currentTimeMillis() + 5000
        while (System.currentTimeMillis() < until) {
            val n = manager.activeNotifications.firstOrNull { it.tag == conversationNotificationKey("message", route) }
            val messages = n?.notification?.let { NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(it)?.messages }
            if (messages?.size == count && (lastText == null || messages.last().text.toString() == lastText)) return
            Thread.sleep(30)
        }
        fail("Expected $count messages for $route")
    }

    @Test fun messagesReplaceOneNotificationAndKeepSeparateConversations() {
        repeat(3) { index ->
            publisher.showNotification("Pessoa enviou uma mensagem", "texto $index", "/mensagens/${first.substringAfter('/')}", first, "message", "random-$index")
            awaitMessages(first, index + 1)
        }
        assertEquals(1, manager.activeNotifications.size)
        val n = manager.activeNotifications.single()
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n.notification)!!
        assertEquals(listOf("texto 0", "texto 1", "texto 2"), style.messages.map { it.text.toString() })
        assertEquals("Pessoa", style.messages.last().person!!.name.toString())
        assertNotNull(n.notification.contentIntent)
        publisher.showNotification("Outra pessoa enviou uma mensagem", "outra", "/mensagens/${second.substringAfter('/')}", second, "new_message", "different")
        awaitMessages(second, 1)
        assertEquals(2, manager.activeNotifications.size)
        manager.cancel(n.tag, n.id)
        val until = System.currentTimeMillis() + 5000
        while (manager.activeNotifications.any { it.tag == n.tag } && System.currentTimeMillis() < until) Thread.sleep(30)
        publisher.showNotification("Pessoa", "depois de limpar", "/mensagens/${first.substringAfter('/')}", first, "message", "later")
        awaitMessages(first, 1)
        assertEquals(2, manager.activeNotifications.size)
        println("CHAT_NOTIFICATIONS: one card per conversation, ordered history, clean sender and dismissal reset PASS")
    }

    @Test fun visibleConversationIsQuietButOtherConversationsAndBackgroundStillNotify() {
        val lease = Any()
        try {
            VisibleConversation.show(lease, first.substringAfter('/'))
            publisher.showNotification("Pessoa", "já estou lendo", "/mensagens/${first.substringAfter('/')}", first, "message", "visible")
            Thread.sleep(200)
            assertTrue(manager.activeNotifications.isEmpty())
            publisher.showNotification("Outra", "outra conversa", "/mensagens/${second.substringAfter('/')}", second, "message", "other")
            awaitMessages(second, 1)
            VisibleConversation.hide(lease)
            publisher.showNotification("Pessoa", "após sair", "/mensagens/${first.substringAfter('/')}", first, "message", "background")
            awaitMessages(first, 1)
            assertEquals(2, manager.activeNotifications.size)
            println("CHAT_NOTIFICATIONS: visible conversation quiet; other chats/background still notify PASS")
        } finally {
            VisibleConversation.hide(lease)
        }
    }

    @Test fun nonChatNotificationsStayIndependentAndHistoryIsBounded() {
        repeat(23) { index ->
            publisher.showNotification("Pessoa", "texto $index", "/mensagens/${first.substringAfter('/')}", first, "message", "event-$index")
            awaitMessages(first, (index + 1).coerceAtMost(20), "texto $index")
            // Keep the fixture below Android\'s per-package notification rate limit.
            Thread.sleep(250)
        }
        val n = manager.activeNotifications.single()
        val texts = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n.notification)!!.messages.map { it.text.toString() }
        assertEquals("texto 3", texts.first())
        assertEquals("texto 22", texts.last())
        publisher.showNotification("Vídeo", "novo vídeo", "/videos", "videos", "video", "video-event")
        publisher.showNotification("Conta", "aviso", "/conta", "account", "admin", "account-event")
        val until = System.currentTimeMillis() + 5000
        while (manager.activeNotifications.size < 3 && System.currentTimeMillis() < until) Thread.sleep(30)
        assertEquals(3, manager.activeNotifications.size)
        assertNull(conversationNotificationKey("message", "community"))
        assertNull(conversationNotificationKey("admin", first))
        println("CHAT_NOTIFICATIONS: bounded 20-message history and unrelated notifications preserved PASS")
    }
}
