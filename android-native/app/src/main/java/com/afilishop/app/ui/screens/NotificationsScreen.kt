package com.afilishop.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.afilishop.app.ui.AfiliShopViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(viewModel: AfiliShopViewModel, padding: PaddingValues, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.user?.id) { if (state.user != null) viewModel.loadAccountData() }
    Scaffold(modifier = Modifier.padding(padding), topBar = {
        TopAppBar(title = { Text("Notificações") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Voltar") } })
    }) { inner ->
        if (state.notifications.isEmpty()) {
            Text("Você ainda não tem notificações.", Modifier.padding(inner).padding(20.dp))
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(inner), verticalArrangement = Arrangement.spacedBy(2.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
                items(state.notifications, key = { it.id }) { notification ->
                    if (!notification.isRead) LaunchedEffect(notification.id) { viewModel.markNotificationRead(notification.id) }
                    ListItem(
                        headlineContent = { Text(notification.title, color = if (notification.isRead) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary) },
                        supportingContent = { notification.body?.let { Text(it) } },
                        leadingContent = { Icon(Icons.Default.NotificationsNone, null, tint = MaterialTheme.colorScheme.primary) },
                        trailingContent = { if (!notification.isRead) Text("Nova", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary) },
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }
            }
        }
    }
}
