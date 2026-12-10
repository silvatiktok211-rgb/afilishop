package com.afilishop.app.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.afilishop.app.notifications.PushTokenStore
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.delay

@Composable
fun PushRegistrationCard(compact: Boolean = false) {
    val context = LocalContext.current
    var refreshKey by remember { mutableIntStateOf(0) }
    var activating by remember { mutableStateOf(false) }
    var registered by remember {
        mutableStateOf(
            !PushTokenStore.current(context).isNullOrBlank() ||
                !PushTokenStore.pending(context).isNullOrBlank(),
        )
    }
    val firebaseReady = FirebaseApp.getApps(context).isNotEmpty()
    val permissionGranted = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED

    fun registerToken() {
        if (!firebaseReady) return
        activating = true
        syncNativePushToken(context)
        refreshKey += 1
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        PushTokenStore.markPermissionRequested(context)
        if (granted || Build.VERSION.SDK_INT < 33) registerToken()
        else activating = false
    }

    LaunchedEffect(refreshKey) {
        if (refreshKey == 0) return@LaunchedEffect
        repeat(4) {
            delay(700)
            registered = !PushTokenStore.current(context).isNullOrBlank() ||
                !PushTokenStore.pending(context).isNullOrBlank()
            if (registered) {
                activating = false
                return@LaunchedEffect
            }
        }
        activating = false
    }

    val title = when {
        registered && permissionGranted -> "Notificações ativas"
        !firebaseReady -> "Push aguardando configuração"
        !permissionGranted -> "Ative as notificações"
        else -> "Receba novidades no aparelho"
    }
    val description = when {
        registered && permissionGranted ->
            "Este aparelho está conectado à sua conta AfiliShop."
        !firebaseReady ->
            "A configuração Firebase Android ainda não entrou nesta versão."
        !permissionGranted ->
            "Permita os avisos para receber mensagens, ofertas e atualizações mesmo com o app fechado."
        else ->
            "Conecte este aparelho para receber os avisos enviados pelo painel."
    }
    val icon = when {
        registered && permissionGranted -> Icons.Default.CheckCircle
        !permissionGranted -> Icons.Default.NotificationsOff
        else -> Icons.Default.NotificationsActive
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(if (compact) 16.dp else 22.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (registered && permissionGranted) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.58f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f)
            },
        ),
    ) {
        Row(
            modifier = Modifier.padding(if (compact) 12.dp else 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(if (compact) 34.dp else 44.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimary)
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (!(compact && registered && permissionGranted)) {
                    Text(
                        description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }
                if (!registered || !permissionGranted) {
                    val action: () -> Unit = {
                        if (Build.VERSION.SDK_INT >= 33 && !permissionGranted) {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            registerToken()
                        }
                    }
                    if (firebaseReady) {
                        Button(
                            onClick = action,
                            enabled = !activating,
                            modifier = Modifier.padding(top = 10.dp),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text(if (activating) "Ativando…" else "Ativar neste aparelho")
                        }
                    } else {
                        OutlinedButton(
                            onClick = {},
                            enabled = false,
                            modifier = Modifier.padding(top = 10.dp),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text("Indisponível nesta versão")
                        }
                    }
                }
            }
        }
    }
}
