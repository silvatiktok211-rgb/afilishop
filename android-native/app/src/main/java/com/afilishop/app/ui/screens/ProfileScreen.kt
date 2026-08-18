package com.afilishop.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.afilishop.app.ui.AfiliShopViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(viewModel: AfiliShopViewModel, padding: PaddingValues, onUpload: () -> Unit, publicUserId: String? = null) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isOwn = publicUserId == null || publicUserId == state.user?.id
    var displayName by remember(state.profile?.displayName) { mutableStateOf(state.profile?.displayName.orEmpty()) }
    var bio by remember(state.profile?.bio) { mutableStateOf(state.profile?.bio.orEmpty()) }
    LaunchedEffect(publicUserId, state.user?.id) { if (isOwn) viewModel.loadAccountData() else publicUserId?.let(viewModel::loadPublicProfile) }
    Scaffold(modifier = Modifier.padding(padding), topBar = { TopAppBar(title = { Text(if (isOwn) "Meu perfil" else "Perfil") }) }) { inner ->
        Column(Modifier.fillMaxSize().padding(inner).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AccountCircle, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(end = 14.dp))
                Column { Text(displayName.ifBlank { state.profile?.displayName ?: state.user?.email ?: "Criador AfiliShop" }, style = MaterialTheme.typography.headlineSmall); Text(state.profile?.bio ?: state.user?.email.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                ProfileMetric("Seguidores", (state.profile?.followersCount ?: 0).toString())
                ProfileMetric("Seguindo", (state.profile?.followingCount ?: 0).toString())
                ProfileMetric("Publicações", state.videos.count { it.userId == (publicUserId ?: state.user?.id) }.toString())
            }
            if (!isOwn && state.user != null && publicUserId != null) Button(onClick = { viewModel.toggleFollow(publicUserId) }, modifier = Modifier.fillMaxWidth()) { Text(if (state.isFollowingPublicProfile) "Deixar de seguir" else "Seguir perfil") }
            if (isOwn) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Editar perfil", style = MaterialTheme.typography.titleLarge)
                        OutlinedTextField(value = displayName, onValueChange = { displayName = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Nome exibido") }, singleLine = true)
                        OutlinedTextField(value = bio, onValueChange = { bio = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Biografia") }, maxLines = 4)
                        Button(onClick = { viewModel.updateProfile(displayName.trim(), bio.trim()) }, modifier = Modifier.fillMaxWidth()) { Text("Salvar perfil") }
                        state.accountMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                    }
                }
                OutlinedButton(onClick = onUpload, modifier = Modifier.fillMaxWidth()) { Text("Publicar vídeo") }
            }
        }
    }
}

@Composable
private fun ProfileMetric(label: String, value: String) { Column(horizontalAlignment = Alignment.CenterHorizontally) { Text(value, style = MaterialTheme.typography.titleLarge); Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
