package com.afilishop.app.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.Person
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.afilishop.app.MainActivity
import com.afilishop.app.R
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class AfiliShopMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        PushTokenStore.savePending(this, token)
        PushTokenSyncWorker.enqueue(this, token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        val title = data["title"] ?: message.notification?.title ?: "AfiliShop"
        val body = data["body"] ?: message.notification?.body ?: "Você tem uma novidade."
        val link = data["url"] ?: data["link"]
        val type = data["type"] ?: "admin"
        val tag = data["tag"] ?: message.messageId ?: System.currentTimeMillis().toString()
        val route = notificationEventDestination(link, type,
            data["video_id"] ?: data["videoId"], data["comment_id"] ?: data["commentId"],
            data["conversation_id"] ?: data["conversationId"])
        if (isMutedConversation(type, link) || (conversationNotificationKey(type, route) != null &&
            AfiliMessageAudio.isMuted(this, route.orEmpty().removePrefix("conversation/")))) return
        NativeNotificationPublisher(this).showNotification(title, body, link, route, type, tag)
        sendBroadcast(Intent(ACTION_NOTIFICATION_RECEIVED).setPackage(packageName))
    }

    private fun isMutedConversation(type: String, link: String?): Boolean {
        if (type != "message" && type != "new_message") return false
        val raw = link.orEmpty()
        val conversationId = when {
            "/mensagens/" in raw -> raw.substringAfter("/mensagens/").substringBefore('/').substringBefore('?')
            "/conversation/" in raw -> raw.substringAfter("/conversation/").substringBefore('/').substringBefore('?')
            "conversation/" in raw -> raw.substringAfter("conversation/").substringBefore('/').substringBefore('?')
            else -> ""
        }.trim()
        if (conversationId.isBlank()) return false
        return getSharedPreferences("afilishop_chat_preferences", MODE_PRIVATE)
            .getBoolean("chat-muted-$conversationId", false)
    }

    companion object {
        const val ACTION_NOTIFICATION_RECEIVED = "com.afilishop.app.NOTIFICATION_RECEIVED"
        const val EXTRA_NOTIFICATION_LINK = "notification_link"
        const val EXTRA_NOTIFICATION_ROUTE = "notification_route"
        const val EXTRA_NOTIFICATION_TYPE = "notification_type"
        const val CHANNEL_ID = "afilishop_updates"
    }
}

/** Stable Android notification identity; separate conversations never overwrite each other. */
internal fun conversationNotificationKey(type: String, route: String?): String? =
    route?.takeIf { type in setOf("message", "new_message") && it.startsWith("conversation/") }
        ?.let { "afilishop-chat-$it" }

internal fun conversationNotificationTitle(title: String): String =
    title.substringBefore(" enviou", title).trim().ifBlank { "Nova mensagem" }

internal class NativeNotificationPublisher(private val context: Context) {
    fun showNotification(
        title: String,
        body: String,
        link: String?,
        route: String?,
        type: String,
        tag: String,
    ) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val sound = Settings.System.DEFAULT_NOTIFICATION_URI
            val channel = NotificationChannel(
                AfiliShopMessagingService.CHANNEL_ID,
                "AfiliShop • Atualizações",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Mensagens, atividades da conta e novidades importantes do AfiliShop"
                enableLights(true)
                lightColor = Color.rgb(255, 105, 48)
                enableVibration(true)
                setSound(sound, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build())
            }
            manager.createNotificationChannel(channel)
        }
        val conversationKey = conversationNotificationKey(type, route)
        if (conversationKey != null && (VisibleConversation.isVisible(route) ||
            AfiliMessageAudio.isMuted(context, route.orEmpty().removePrefix("conversation/")))) return
        val isMessage = type == "message" || type == "new_message"
        val channelId = if (isMessage) AfiliMessageAudio.CHANNEL_ID else AfiliShopMessagingService.CHANNEL_ID
        if (isMessage) AfiliMessageAudio.ensureChannel(context)
        val notificationTag = conversationKey ?: tag
        val requestCode = notificationTag.hashCode()
        val previous = manager.activeNotifications.firstOrNull { it.tag == notificationTag }
        if (isMessage && !MessagePushDedup.claim(notificationTag, tag, body)) return
        val requestTitle = if (conversationKey != null) conversationNotificationTitle(title) else title
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            data = Uri.parse("afilishop://notification/${Uri.encode(notificationTag)}")
            putExtra(AfiliShopMessagingService.EXTRA_NOTIFICATION_LINK, link)
            putExtra(AfiliShopMessagingService.EXTRA_NOTIFICATION_ROUTE, route)
            putExtra(AfiliShopMessagingService.EXTRA_NOTIFICATION_TYPE, type)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val style: NotificationCompat.Style = if (conversationKey != null) {
            val sender = Person.Builder().setName(requestTitle).setKey(conversationKey).build()
            val messagingStyle = NotificationCompat.MessagingStyle(Person.Builder().setName("Você").build())
            messagingStyle.setGroupConversation(false)
            val history = previous?.notification?.let {
                NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(it)?.messages
            }.orEmpty()
            history.takeLast(19).forEach { messagingStyle.addMessage(it) }
            messagingStyle.addMessage(body, System.currentTimeMillis(), sender)
            messagingStyle
        } else NotificationCompat.BigTextStyle().bigText(body)
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(requestTitle)
            .setContentText(body)
            .setSubText("AfiliShop")
            .setStyle(style)
            .setOnlyAlertOnce(!isMessage)
            .apply {
                if (isMessage && Build.VERSION.SDK_INT < Build.VERSION_CODES.O) setSound(AfiliMessageAudio.notificationUri(context))
                if (conversationKey != null && !ChatSoundHandoff.claim(route.orEmpty().removePrefix("conversation/"), true)) setSilent(true)
            }
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setColor(0xFFFF6A00.toInt())
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(
                if (type == "message" || type == "new_message") {
                    NotificationCompat.CATEGORY_MESSAGE
                } else {
                    NotificationCompat.CATEGORY_RECOMMENDATION
                },
            )
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setGroup("afilishop_notifications")
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .build()
        if (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            NotificationManagerCompat.from(context).notify(notificationTag, requestCode, notification)
        }
    }


}

/** FCM retransmission protection; notification grouping stays per conversation. */
private object MessagePushDedup {
    private val recent = LinkedHashMap<String, Long>()
    @Synchronized fun claim(route: String, event: String, body: String): Boolean {
        val now = android.os.SystemClock.elapsedRealtime()
        val key = "$route:$event:${body.hashCode()}"
        val last = recent[key]
        if (last != null && now - last < 60_000L) return false
        recent.remove(key)
        recent[key] = now
        while (recent.size > 128) recent.remove(recent.keys.first())
        return true
    }
}
