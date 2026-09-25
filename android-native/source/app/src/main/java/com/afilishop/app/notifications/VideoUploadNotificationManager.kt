package com.afilishop.app.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.afilishop.app.MainActivity
import com.afilishop.app.R

class VideoUploadNotificationManager(context: Context) {
    private val appContext = context.applicationContext
    private val notifications = NotificationManagerCompat.from(appContext)

    fun showStarted() {
        createChannel()
        publish(
            builder()
                .setContentTitle("Estamos recebendo seu vídeo")
                .setContentText("Pode continuar usando o AfiliShop enquanto o envio termina.")
                .setProgress(100, 0, false)
                .setOngoing(true)
                .build(),
        )
    }

    fun showProgress(progress: Int) {
        createChannel()
        val safeProgress = progress.coerceIn(0, 100)
        publish(
            builder()
                .setContentTitle("Estamos recebendo seu vídeo")
                .setContentText("$safeProgress% enviado • preparando sua publicação")
                .setProgress(100, safeProgress, false)
                .setOngoing(true)
                .build(),
        )
    }

    fun showCompleted() {
        createChannel()
        publish(
            builder()
                .setContentTitle("Vídeo recebido")
                .setContentText("Tudo certo. Sua publicação está pronta para aparecer no AfiliShop.")
                .setProgress(0, 0, false)
                .setOngoing(false)
                .setAutoCancel(true)
                .build(),
        )
    }

    fun showFailed() {
        createChannel()
        publish(
            builder()
                .setContentTitle("Não conseguimos receber o vídeo")
                .setContentText("Abra o AfiliShop e tente enviar novamente.")
                .setProgress(0, 0, false)
                .setOngoing(false)
                .setAutoCancel(true)
                .build(),
        )
    }

    fun cancel() {
        notifications.cancel(NOTIFICATION_ID)
    }

    private fun builder(): NotificationCompat.Builder {
        val intent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFFFF6A00.toInt())
            .setContentIntent(pendingIntent)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setSubText("AfiliShop")
    }

    private fun publish(notification: Notification) {
        if (!canNotify()) return
        notifyWithPermission(notification)
    }

    // O acesso chega aqui somente após o runtime check acima. A anotação evita
    // falso positivo do Android Lint, que não acompanha a permissão através de
    // helpers personalizados.
    @SuppressLint("MissingPermission")
    private fun notifyWithPermission(notification: Notification) {
        notifications.notify(NOTIFICATION_ID, notification)
    }

    private fun canNotify(): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = appContext.getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Envio de vídeos",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Progresso do envio de vídeos publicados no AfiliShop"
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private companion object {
        const val CHANNEL_ID = "afilishop_video_uploads"
        const val NOTIFICATION_ID = 4207
    }
}
