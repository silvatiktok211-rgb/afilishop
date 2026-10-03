package com.afilishop.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.afilishop.app.data.CommunityMessage
import com.afilishop.app.data.CommunityRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun MessageInteractions(message: CommunityMessage, own: Boolean, repository: CommunityRepository, onUpdate: (CommunityMessage) -> Unit) {
    val scope = rememberCoroutineScope()
    var editing by remember(message.id) { mutableStateOf(false) }
    var text by remember(message.id, message.content) { mutableStateOf(message.content.orEmpty()) }
    var pending by remember(message.id) { mutableStateOf(false) }
    var error by remember(message.id) { mutableStateOf<String?>(null) }
    val latestMessage by rememberUpdatedState(message)
    val serverId = !message.id.startsWith("local-")
    Row {
        TextButton(enabled = !pending && serverId, onClick = {
            pending = true
            error = null
            val target = !message.liked
            onUpdate(message.copy(liked = target, likesCount = (message.likesCount + if (target) 1 else -1).coerceAtLeast(0)))
            scope.launch {
                try {
                    val result = repository.setMessageLike(message.id, target)
                    onUpdate(latestMessage.copy(liked = result.liked, likesCount = result.likesCount))
                } catch (cancelled: CancellationException) { throw cancelled
                } catch (_: Exception) {
                    onUpdate(latestMessage.copy(liked = message.liked, likesCount = message.likesCount))
                    error = "Não foi possível salvar a curtida."
                } finally { pending = false }
            }
        }, contentPadding = PaddingValues(horizontal = 4.dp)) { Text("${if (message.liked) "♥" else "♡"} ${message.likesCount}") }
        if (own && !message.content.isNullOrBlank()) TextButton(enabled = !pending && serverId, onClick = { editing = true }) { Text("Editar") }
        if (message.editedAt != null) Text("Editado", style = MaterialTheme.typography.labelSmall)
    }
    error?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
    if (editing) AlertDialog(
        onDismissRequest = { if (!pending) editing = false }, title = { Text("Editar mensagem") },
        text = { Column {
            OutlinedTextField(value = text, onValueChange = { text = it.take(4000) })
            error?.let { Text(it) }
        } },
        confirmButton = { TextButton(enabled = !pending && text.isNotBlank(), onClick = {
            pending = true
            error = null
            scope.launch {
                try {
                    check(repository.editMessage(message.id, text))
                    onUpdate(latestMessage.copy(content = text.trim(), editedAt = java.time.Instant.now().toString()))
                    editing = false
                } catch (cancelled: CancellationException) { throw cancelled
                } catch (_: Exception) { error = "Não foi possível salvar a alteração."
                } finally { pending = false }
            }
        }) { Text("Salvar") } },
        dismissButton = { TextButton(enabled = !pending, onClick = { editing = false }) { Text("Cancelar") } },
    )
}
