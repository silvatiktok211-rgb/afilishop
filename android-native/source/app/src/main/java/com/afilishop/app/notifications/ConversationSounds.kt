package com.afilishop.app.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentResolver
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import com.afilishop.app.R

/** New channel is necessary because Android does not let apps change a registered channel's sound. */
internal object AfiliMessageAudio {
    const val CHANNEL_ID = "afilishop_messages_v2"
    private val notificationAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    fun notificationUri(context: Context): Uri = Uri.Builder()
        .scheme(ContentResolver.SCHEME_ANDROID_RESOURCE)
        .authority(context.packageName)
        .appendPath("raw")
        .appendPath("afilishop_notificacao_v2")
        .build()

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val previous = manager.getNotificationChannel(AfiliShopMessagingService.CHANNEL_ID)
        val channel = NotificationChannel(CHANNEL_ID, "AfiliShop • Mensagens",
            previous?.importance ?: NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Avisos de novas mensagens e conversas"
            enableLights(previous?.shouldShowLights() ?: true)
            lightColor = android.graphics.Color.rgb(255, 105, 48)
            enableVibration(previous?.shouldVibrate() ?: true)
            if (previous?.shouldVibrate() == true) previous.vibrationPattern?.let { vibrationPattern = it }
            // Keep an existing silent/custom user preference. Otherwise use the approved clip.
            val userSound = previous != null && Build.VERSION.SDK_INT >= 30 && previous.hasUserSetSound()
            val sound = if (previous != null && (previous.sound == null || userSound)) previous.sound else notificationUri(context)
            setSound(sound, if (userSound) previous?.audioAttributes ?: notificationAttributes else notificationAttributes)
        }
        manager.createNotificationChannel(channel)
    }

    fun isMuted(context: Context, conversationId: String): Boolean =
        context.getSharedPreferences("afilishop_chat_preferences", Context.MODE_PRIVATE)
            .getBoolean("chat-muted-$conversationId", false)

    fun mayPlayInChat(context: Context, conversationId: String): Boolean {
        if (!VisibleConversation.isVisible("conversation/$conversationId") || isMuted(context, conversationId)) return false
        val audio = context.getSystemService(AudioManager::class.java)
        if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL ||
            audio.getStreamVolume(AudioManager.STREAM_NOTIFICATION) <= 0) return false
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return false
        if (manager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL &&
            manager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = manager.getNotificationChannel(CHANNEL_ID)
                ?: manager.getNotificationChannel(AfiliShopMessagingService.CHANNEL_ID)
            if (channel != null && (channel.importance < NotificationManager.IMPORTANCE_DEFAULT || channel.sound == null)) return false
        }
        return true
    }
}

/** In-memory bounded handoff: prevent the same arrival ringing twice during a route transition. */
internal object ChatSoundHandoff {
    private data class Alert(val at: Long, val external: Boolean)
    private val alerts = LinkedHashMap<String, Alert>()
    @Synchronized fun claim(conversationId: String, external: Boolean): Boolean {
        val now = SystemClock.elapsedRealtime()
        val old = alerts[conversationId]
        if (old != null && old.external != external && now - old.at < 1_500L) return false
        alerts.remove(conversationId)
        alerts[conversationId] = Alert(now, external)
        while (alerts.size > 64) alerts.remove(alerts.keys.first())
        return true
    }
}

/** Preloaded short local effects; no network, no media volume, no looping. */
internal class ConversationSounds(context: Context, private val conversationId: String) {
    private val app = context.applicationContext
    private val pool = SoundPool.Builder().setMaxStreams(1).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    ).build()
    private val loaded = java.util.concurrent.ConcurrentHashMap.newKeySet<Int>()
    private val heard = LinkedHashSet<String>()
    private var closed = false
    private var sent = 0
    private var received = 0

    init {
        pool.setOnLoadCompleteListener { _, sample, status -> if (status == 0) loaded.add(sample) }
        sent = pool.load(app, R.raw.afilishop_enviada, 1)
        received = pool.load(app, R.raw.afilishop_recebida_chat_v2, 1)
    }

    fun sent(messageId: String) = play("sent:$messageId", sent, false)
    fun received(messageId: String) = play("received:$messageId", received, true)

    private fun play(key: String, sound: Int, incoming: Boolean) {
        if (closed || !heard.add(key)) return
        while (heard.size > 128) heard.remove(heard.first())
        if (sound !in loaded) return
        runCatching {
            if (AfiliMessageAudio.mayPlayInChat(app, conversationId) &&
                (!incoming || ChatSoundHandoff.claim(conversationId, false))) {
                pool.play(sound, .80f, .80f, 1, 0, 1f)
            }
        }
    }

    fun close() {
        if (!closed) {
            closed = true
            pool.release()
            loaded.clear()
        }
    }
}
