package com.afilishop.app.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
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
        val link = data["url"] ?: data["link"]
        val type = data["type"] ?: "admin"
        val tag = data["tag"] ?: message.messageId ?: System.currentTimeMillis().toString()
        val route = notificationDestination(link)
        if (isMutedConversation(type, link)) return
        showNotification(title, body, link, route, type, tag)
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

    private fun showNotification(
        title: String,
        body: String,
        link: String?,
        route: String?,
        type: String,
        tag: String,
    ) {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val sound = Settings.System.DEFAULT_NOTIFICATION_URI
            val channel = NotificationChannel(
                CHANNEL_ID,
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
        val requestCode = tag.hashCode()
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            data = Uri.parse("afilishop://notification/${Uri.encode(tag)}")
            putExtra(EXTRA_NOTIFICATION_LINK, link)
            putExtra(EXTRA_NOTIFICATION_ROUTE, route)
            putExtra(EXTRA_NOTIFICATION_TYPE, type)
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setSubText("AfiliShop")
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setOnlyAlertOnce(true)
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
            .setGroup(NOTIFICATION_GROUP)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .build()
        if (Build.VERSION.SDK_INT < 33 || checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            NotificationManagerCompat.from(this).notify(tag, requestCode, notification)
        }
    }

    companion object {
        const val ACTION_NOTIFICATION_RECEIVED = "com.afilishop.app.NOTIFICATION_RECEIVED"
        const val EXTRA_NOTIFICATION_LINK = "notification_link"
        const val EXTRA_NOTIFICATION_ROUTE = "notification_route"
        const val EXTRA_NOTIFICATION_TYPE = "notification_type"
        const val CHANNEL_ID = "afilishop_updates"
        private const val NOTIFICATION_GROUP = "afilishop_notifications"
    }
}
