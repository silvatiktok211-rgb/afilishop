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
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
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
fun CommunityScreen(viewModel: AfiliShopViewModel, padding: PaddingValues, onBack: () -> Unit, onConversation: (String) -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.user?.id) { if (state.user != null) viewModel.loadAccountData() }
    Scaffold(modifier = Modifier.padding(padding), topBar = {
        TopAppBar(title = { Text("Comunidade") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Voltar") } })
    }) { inner ->
        if (state.conversations.isEmpty()) {
            Text("Você ainda não tem conversas.", Modifier.padding(inner).padding(20.dp))
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(inner), verticalArrangement = Arrangement.spacedBy(2.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
                items(state.conversations, key = { it.id }) { conversation ->
                    ListItem(
                        headlineContent = { Text(conversation.otherProfile?.displayName ?: "Conversa AfiliShop") },
                        supportingContent = { Text(conversation.lastMessagePreview ?: "Toque para abrir a conversa") },
                        leadingContent = { Icon(Icons.Default.ChatBubbleOutline, null) },
                        modifier = Modifier.clickable { onConversation(conversation.id) }.padding(horizontal = 8.dp)
                    )
                }
            }
        }
    }
}
