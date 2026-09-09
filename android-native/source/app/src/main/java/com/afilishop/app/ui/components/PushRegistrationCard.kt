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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.afilishop.app.notifications.PushTokenStore
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.delay

@Composable
fun PushRegistrationCard() {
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

    val active = registered && permissionGranted
    val title = when {
        active -> "Notificações ativas"
        !firebaseReady -> "Push aguardando configuração"
        !permissionGranted -> "Ative as notificações"
        else -> "Receba novidades no aparelho"
    }
    val description = when {
        active -> "Este aparelho recebe os avisos da sua conta."
        !firebaseReady -> "A configuração Firebase Android ainda não entrou nesta versão."
        !permissionGranted -> "Permita avisos para receber mensagens, ofertas e atualizações com o app fechado."
        else -> "Conecte este aparelho para receber os avisos da AfiliShop."
    }
    val icon = when {
        active -> Icons.Default.CheckCircle
        !permissionGranted -> Icons.Default.NotificationsOff
        else -> Icons.Default.NotificationsActive
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(if (active) 16.dp else 20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (active) {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f)
            } else {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.46f)
            },
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (active) 12.dp else 15.dp,
                vertical = if (active) 10.dp else 14.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(if (active) 36.dp else 42.dp)
                    .background(
                        if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                        else MaterialTheme.colorScheme.primary,
                        CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (active) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(if (active) 20.dp else 23.dp),
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = if (active) MaterialTheme.typography.bodyMedium
                    else MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (active) 1 else 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
                if (!active) {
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
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text(if (activating) "Ativando…" else "Ativar neste aparelho")
                        }
                    } else {
                        OutlinedButton(
                            onClick = {},
                            enabled = false,
                            modifier = Modifier.padding(top = 10.dp),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("Indisponível nesta versão")
                        }
                    }
                }
            }
        }
    }
}
