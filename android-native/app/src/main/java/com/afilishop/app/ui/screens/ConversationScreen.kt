package com.afilishop.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import com.afilishop.app.ui.AfiliShopViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationScreen(viewModel: AfiliShopViewModel, conversationId: String, padding: PaddingValues, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var content by remember { mutableStateOf("") }
    LaunchedEffect(conversationId) {
        while (true) {
            viewModel.loadConversation(conversationId)
            delay(5_000)
        }
    }
    Scaffold(modifier = Modifier.padding(padding), topBar = {
        TopAppBar(title = { Text("Conversa") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Voltar") } })
    }) { inner ->
        Column(Modifier.fillMaxSize().padding(inner)) {
            LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp), reverseLayout = false, verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 14.dp)) {
                items(state.messages, key = { it.id }) { message ->
                    Column(Modifier.fillMaxWidth()) {
                        Text(message.content ?: "", modifier = Modifier.padding(10.dp))
                        Text(message.createdAt.orEmpty(), style = androidx.compose.material3.MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 10.dp))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(10.dp)) {
                OutlinedTextField(value = content, onValueChange = { content = it }, modifier = Modifier.weight(1f), placeholder = { Text("Escreva uma mensagem") }, maxLines = 4)
                IconButton(onClick = { if (content.isNotBlank()) { viewModel.sendMessage(conversationId, content.trim()); content = "" } }) { Icon(Icons.Default.Send, "Enviar") }
            }
        }
    }
}
