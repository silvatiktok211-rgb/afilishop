package com.afilishop.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.afilishop.app.ui.AfiliShopViewModel
import com.afilishop.app.ui.components.PushRegistrationCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(viewModel: AfiliShopViewModel, padding: PaddingValues, onLogin: () -> Unit, onProfile: () -> Unit, onNotifications: () -> Unit, onCommunity: () -> Unit, onLives: () -> Unit, onAdmin: () -> Unit, onFavorites: () -> Unit, onPoints: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.user?.id) { if (state.user != null) viewModel.loadAccountData() }
    Scaffold(modifier = Modifier.padding(padding), topBar = { TopAppBar(title = { Text("Conta") }) }) { inner ->
        Column(Modifier.fillMaxSize().padding(inner).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state.user == null) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp)) {
                        Text("Tenha uma experiência personalizada", style = MaterialTheme.typography.titleLarge)
                        Text("Salve favoritos, siga criadores e acompanhe seus pontos.", modifier = Modifier.padding(top = 6.dp))
                        Button(onClick = onLogin, modifier = Modifier.padding(top = 14.dp)) { Text("Entrar ou cadastrar") }
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Icon(Icons.Default.AccountCircle, null, modifier = Modifier.padding(end = 12.dp))
                    Column {
                        Text(state.user?.email ?: "Usuário AfiliShop", style = MaterialTheme.typography.titleLarge)
                        Text("Conta ativa", color = MaterialTheme.colorScheme.tertiary)
                    }
                }
                OutlinedButton(onClick = onProfile, modifier = Modifier.fillMaxWidth()) { Text("Ver meu perfil") }
                PushRegistrationCard(viewModel)
                Text("Preferências de comunicação", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 10.dp, start = 4.dp))
                ListItem(headlineContent = { Text("Notificações push") }, supportingContent = { Text("Alertas de novidades, mensagens e conta") }, trailingContent = { Switch(checked = state.notificationPreferences.pushEnabled, onCheckedChange = { viewModel.updateNotificationPreferences(it, state.notificationPreferences.emailEnabled) }) })
                ListItem(headlineContent = { Text("E-mails") }, supportingContent = { Text("Receber comunicados e atualizações") }, trailingContent = { Switch(checked = state.notificationPreferences.emailEnabled, onCheckedChange = { viewModel.updateNotificationPreferences(state.notificationPreferences.pushEnabled, it) }) })
            }
            Card(modifier = Modifier.fillMaxWidth()) {
                Column {
                    ListItem(headlineContent = { Text("Favoritos") }, leadingContent = { Icon(Icons.Default.FavoriteBorder, null) }, modifier = Modifier.fillMaxWidth().clickable(onClick = onFavorites))
                    ListItem(headlineContent = { Text("Pontos e ranking") }, leadingContent = { Icon(Icons.Default.FavoriteBorder, null) }, modifier = Modifier.fillMaxWidth().clickable(onClick = onPoints))
                    ListItem(headlineContent = { Text("Notificações") }, leadingContent = { Icon(Icons.Default.NotificationsNone, null) }, modifier = Modifier.fillMaxWidth().clickable(onClick = onNotifications))
                    ListItem(headlineContent = { Text("Comunidade e mensagens") }, leadingContent = { Icon(Icons.Default.ChatBubbleOutline, null) }, modifier = Modifier.fillMaxWidth().clickable(onClick = onCommunity))
                    ListItem(headlineContent = { Text("Lives") }, leadingContent = { Icon(Icons.Default.LiveTv, null) }, modifier = Modifier.fillMaxWidth().clickable(onClick = onLives))
                    ListItem(headlineContent = { Text("Configurações") }, leadingContent = { Icon(Icons.Default.Settings, null) }, modifier = Modifier.fillMaxWidth())
                    if (state.isAdmin) ListItem(headlineContent = { Text("Painel administrativo") }, leadingContent = { Icon(Icons.Default.Settings, null) }, modifier = Modifier.fillMaxWidth().clickable(onClick = onAdmin))
                }
            }
            if (state.user != null) OutlinedButton(onClick = viewModel::signOut, modifier = Modifier.fillMaxWidth()) { Text("Sair") }
        }
    }
}
