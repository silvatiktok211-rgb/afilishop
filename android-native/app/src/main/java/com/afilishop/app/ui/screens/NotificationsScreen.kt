package com.afilishop.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.afilishop.app.data.NativeNotification
import com.afilishop.app.data.NotificationRepository
import com.afilishop.app.ui.AfiliShopViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(viewModel: AfiliShopViewModel, padding: PaddingValues, onBack: () -> Unit) {
    val context = LocalContext.current
    val repository = remember { NotificationRepository(context) }
    val scope = rememberCoroutineScope()
    var notifications by remember { mutableStateOf<List<NativeNotification>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        notifications = repository.load()
        loading = false
    }
    DisposableEffect(repository) { onDispose { repository.close() } }

    Scaffold(
        modifier = Modifier.padding(padding),
        topBar = {
            TopAppBar(
                title = { Text("Notificações") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Voltar") }
                },
            )
        },
    ) { inner ->
        when {
            loading -> CircularProgressIndicator(Modifier.padding(inner).padding(24.dp))
            notifications.isEmpty() -> Text(
                "Você ainda não tem notificações.",
                Modifier.padding(inner).padding(20.dp),
            )
            else -> LazyColumn(
                Modifier.fillMaxSize().padding(inner),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                contentPadding = PaddingValues(vertical = 8.dp),
            ) {
                items(notifications, key = { it.id }) { notification ->
                    ListItem(
                        headlineContent = {
                            Text(
                                notification.title,
                                color = if (notification.isRead) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            )
                        },
                        supportingContent = { notification.body?.let { Text(it) } },
                        leadingContent = {
                            Icon(
                                Icons.Default.NotificationsNone,
                                null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        },
                        trailingContent = {
                            if (!notification.isRead) {
                                Text(
                                    "Nova",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        },
                        modifier = Modifier
                            .padding(horizontal = 8.dp)
                            .clickable {
                                if (!notification.isRead) {
                                    scope.launch {
                                        if (repository.markRead(notification.id)) {
                                            notifications = notifications.map {
                                                if (it.id == notification.id) {
                                                    it.copy(readAt = java.time.Instant.now().toString())
                                                } else it
                                            }
                                        }
                                    }
                                }
                            },
                    )
                }
            }
        }
    }
}
