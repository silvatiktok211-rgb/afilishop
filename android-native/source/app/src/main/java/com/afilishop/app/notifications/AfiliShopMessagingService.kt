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
        val type = data["type"].orEmpty().ifBlank { "admin" }
        val notificationId = data["notification_id"]
        val tag = notificationId
            ?: data["tag"]
            ?: message.messageId
            ?: System.currentTimeMillis().toString()
        val link = resolveNotificationLink(data, type)
        val count = data["count"]?.toIntOrNull()?.coerceAtLeast(1) ?: 1

        showNotification(title, body, link, type, tag, notificationId, count)
        sendBroadcast(
            Intent(ACTION_NOTIFICATION_RECEIVED)
                .setPackage(packageName)
                .putExtra(EXTRA_NOTIFICATION_LINK, link)
                .putExtra(EXTRA_NOTIFICATION_TYPE, type)
                .putExtra(EXTRA_NOTIFICATION_ID, notificationId),
        )
    }

    override fun onDeletedMessages() {
        // The database remains the source of truth. The next open/foreground
        // refresh loads any in-app events that FCM could not retain.
        PushTokenSyncWorker.enqueue(this)
        sendBroadcast(
            Intent(ACTION_NOTIFICATION_RECEIVED)
                .setPackage(packageName)
                .putExtra(EXTRA_FULL_SYNC, true),
        )
    }

    private fun resolveNotificationLink(data: Map<String, String>, type: String): String {
        val explicit = (data["url"] ?: data["link"])
            ?.trim()
            ?.takeIf { it.isNotEmpty() && it != "/" }
        if (explicit != null) return explicit

        val conversationId = data["conversation_id"]?.takeIf { it.isNotBlank() }
        if (conversationId != null) return "/mensagens/$conversationId"

        val videoId = data["video_id"]?.takeIf { it.isNotBlank() }
        if (videoId != null) return "/videos?v=$videoId"

        return when (type.lowercase()) {
            "message", "new_message" -> "/comunidade"
            "video_like", "video_comment", "video_reply", "video_share" -> "/notificacoes"
            else -> "/"
        }
    }

    private fun showNotification(
        title: String,
        body: String,
        link: String,
        type: String,
        tag: String,
        notificationId: String?,
        count: Int,
    ) {
        createNotificationChannels(this)

        val isMessage = type.equals("message", ignoreCase = true) ||
            type.equals("new_message", ignoreCase = true)
        val channelId = if (isMessage) MESSAGES_CHANNEL_ID else CHANNEL_ID
        val groupId = if (isMessage) MESSAGE_GROUP else SOCIAL_GROUP
        val requestCode = tag.hashCode()

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            data = Uri.parse("afilishop://notification/${Uri.encode(tag)}")
            putExtra(EXTRA_NOTIFICATION_LINK, link)
            putExtra(EXTRA_NOTIFICATION_TYPE, type)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setColor(0xFFFF6A00.toInt())
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(
                if (isMessage) {
                    NotificationCompat.CATEGORY_MESSAGE
                } else {
                    NotificationCompat.CATEGORY_SOCIAL
                },
            )
            .setVisibility(
                if (isMessage) {
                    NotificationCompat.VISIBILITY_PRIVATE
                } else {
                    NotificationCompat.VISIBILITY_PUBLIC
                },
            )
            .setGroup(groupId)
            .setNumber(count)
            .build()

        if (Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            // A stable notification row id updates the grouped native card instead
            // of generating duplicate Android cards for the same unread event.
            NotificationManagerCompat.from(this).notify(tag, requestCode, notification)
        }
    }

    companion object {
        const val ACTION_NOTIFICATION_RECEIVED = "com.afilishop.app.NOTIFICATION_RECEIVED"
        const val EXTRA_NOTIFICATION_LINK = "notification_link"
        const val EXTRA_NOTIFICATION_TYPE = "notification_type"
        const val EXTRA_NOTIFICATION_ID = "notification_id"
        const val EXTRA_FULL_SYNC = "notification_full_sync"
        const val CHANNEL_ID = "afilishop_updates"
        const val MESSAGES_CHANNEL_ID = "afilishop_messages_v1"
        private const val SOCIAL_GROUP = "afilishop_social_notifications"
        private const val MESSAGE_GROUP = "afilishop_message_notifications"

        fun createNotificationChannels(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

            val manager = context.getSystemService(NotificationManager::class.java)
            val sound = Settings.System.DEFAULT_NOTIFICATION_URI
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .build()

            val socialChannel = NotificationChannel(
                CHANNEL_ID,
                "Atividade social da AfiliShop",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Curtidas, comentários, respostas, compartilhamentos e avisos"
                enableLights(true)
                lightColor = Color.rgb(255, 105, 48)
                enableVibration(true)
                setSound(sound, audioAttributes)
            }
            val messagesChannel = NotificationChannel(
                MESSAGES_CHANNEL_ID,
                "Mensagens da AfiliShop",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Novas mensagens recebidas na Comunidade"
                enableLights(true)
                lightColor = Color.rgb(255, 105, 48)
                enableVibration(true)
                setSound(sound, audioAttributes)
            }
            manager.createNotificationChannels(listOf(socialChannel, messagesChannel))
        }
    }
}
