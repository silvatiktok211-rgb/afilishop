package com.afilishop.app.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.afilishop.app.notifications.PushTokenStore
import com.afilishop.app.notifications.PushTokenSyncWorker
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging

@Composable
fun NativePushRegistrar(userId: String?) {
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        PushTokenStore.markPermissionRequested(context)
        if (granted) syncNativePushToken(context)
    }

    LaunchedEffect(userId) {
        if (userId.isNullOrBlank()) return@LaunchedEffect
        val hasPermission = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        when {
            hasPermission -> syncNativePushToken(context)
            !PushTokenStore.permissionWasRequested(context) -> {
                PushTokenStore.markPermissionRequested(context)
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

fun syncNativePushToken(
    context: Context,
    force: Boolean = false,
) {
    val appContext = context.applicationContext
    if (FirebaseApp.getApps(appContext).isEmpty()) return
    if (!force && !PushTokenStore.canRetryFirebaseToken(appContext)) return

    runCatching {
        FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
            if (!task.isSuccessful) {
                PushTokenStore.markFirebaseTokenFailure(appContext)
                Log.w(
                    "AfiliShopPush",
                    "FCM token indisponível neste aparelho; o app continuará sem push por enquanto.",
                    task.exception,
                )
                return@addOnCompleteListener
            }

            val token = task.result?.takeIf(String::isNotBlank)
                ?: return@addOnCompleteListener
            PushTokenStore.clearFirebaseTokenFailure(appContext)
            PushTokenStore.savePending(appContext, token)
            PushTokenSyncWorker.enqueue(appContext, token)
        }
    }.onFailure { error ->
        PushTokenStore.markFirebaseTokenFailure(appContext)
        Log.w(
            "AfiliShopPush",
            "Não foi possível solicitar token FCM; o app continuará funcionando normalmente.",
            error,
        )
    }
}
