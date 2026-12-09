package com.afilishop.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.*
import com.afilishop.app.ui.components.AfiliTextField as OutlinedTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.afilishop.app.data.backendFailureMessage
import com.afilishop.app.data.CommunityMessage
import com.afilishop.app.data.CommunityRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageInteractions(
    message: CommunityMessage,
    own: Boolean,
    repository: CommunityRepository,
    onUpdate: (CommunityMessage) -> Unit,
    onDeleted: (String) -> Unit,
    allowEdit: Boolean = true,
    onOpen: (() -> Unit)? = null,
    content: @Composable (Modifier) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var menuExpanded by remember(message.id) { mutableStateOf(false) }
    var editing by remember(message.id) { mutableStateOf(false) }
    var confirmDelete by remember(message.id) { mutableStateOf(false) }
    var text by remember(message.id, message.content) { mutableStateOf(message.content.orEmpty()) }
    var pending by remember(message.id) { mutableStateOf(false) }
    var error by remember(message.id) { mutableStateOf<String?>(null) }
    val latestMessage by rememberUpdatedState(message)
    val serverId = !message.id.startsWith("local-")
    val toggleLike: () -> Unit = {
        if (!pending && serverId) {
            val original = message
            val target = !message.liked
            pending = true
            error = null
            menuExpanded = false
            onUpdate(message.copy(liked = target, likesCount = (message.likesCount + if (target) 1 else -1).coerceAtLeast(0)))
            scope.launch {
                try {
                    val result = repository.setMessageLike(original.id, target)
                    onUpdate(latestMessage.copy(liked = result.liked, likesCount = result.likesCount))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    onUpdate(latestMessage.copy(liked = original.liked, likesCount = original.likesCount))
                    error = "Não foi possível salvar a curtida."
                } finally {
                    pending = false
                }
            }
        }
    }
    Box {
        content(Modifier.combinedClickable(
            enabled = serverId,
            onClickLabel = if (onOpen != null) "Abrir vídeo no feed" else "Opções da mensagem",
            onLongClickLabel = "Opções da mensagem",
            onClick = { if (onOpen != null) onOpen() else menuExpanded = true },
            onLongClick = { menuExpanded = true },
        ))
        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
            DropdownMenuItem(
                text = { Text(if (message.liked) "Remover curtida" else "Curtir") },
                leadingIcon = {
                    Icon(if (message.liked) Icons.Default.Favorite else Icons.Default.FavoriteBorder, null)
                },
                enabled = !pending && serverId,
                onClick = toggleLike,
            )
            if (allowEdit && own && !message.content.isNullOrBlank()) {
                DropdownMenuItem(
                    text = { Text("Editar mensagem") },
                    leadingIcon = { Icon(Icons.Default.Edit, null) },
                    enabled = !pending && serverId,
                    onClick = { menuExpanded = false; editing = true },
                )
            }
            if (own) {
                DropdownMenuItem(
                    text = { Text("Excluir mensagem") },
                    leadingIcon = { Icon(Icons.Default.Delete, null) },
                    enabled = !pending && serverId,
                    onClick = {
                        menuExpanded = false
                        confirmDelete = true
                    },
                )
            }
        }
    }
    if (message.likesCount > 0) {
        Surface(
            modifier = Modifier.padding(top = 2.dp).clickable(enabled = !pending && serverId, onClick = toggleLike),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Favorite, "Curtidas da mensagem",
                    tint = Color(0xFFED3548), modifier = Modifier.size(14.dp))
                Text(message.likesCount.toString(), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall) }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { if (!pending) confirmDelete = false },
        title = { Text("Excluir mensagem?") },
        text = {
            Text(
                "A mensagem deixará de aparecer na conversa. Dados necessários para segurança e moderação podem ser preservados de forma restrita.",
            )
        },
        confirmButton = {
            TextButton(
                enabled = !pending,
                onClick = {
                    pending = true
                    error = null
                    scope.launch {
                        try {
                            if (repository.deleteOwnMessage(message.id)) {
                                confirmDelete = false
                                onDeleted(message.id)
                            } else {
                                error = "Não foi possível excluir a mensagem agora."
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (failure: Exception) {
                            error = backendFailureMessage(failure, "mensagem")
                        } finally {
                            pending = false
                        }
                    }
                },
            ) { Text("Excluir") }
        },
        dismissButton = {
            TextButton(
                enabled = !pending,
                onClick = { confirmDelete = false },
            ) { Text("Cancelar") }
        },
    )

    if (editing) AlertDialog(
        onDismissRequest = { if (!pending) editing = false },
        title = { Text("Editar mensagem") },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(4000) },
                    textStyle = MaterialTheme.typography.bodyLarge,
                )
                error?.let { Text(it) }
            }
        },
        confirmButton = {
            TextButton(enabled = !pending && text.isNotBlank(), onClick = {
                pending = true
                error = null
                scope.launch {
                    try {
                        check(repository.editMessage(message.id, text))
                        onUpdate(latestMessage.copy(content = text.trim(), editedAt = java.time.Instant.now().toString()))
                        editing = false
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        error = "Não foi possível salvar a alteração."
                    } finally {
                        pending = false
                    }
                }
            }) { Text("Salvar") }
        },
        dismissButton = {
            TextButton(enabled = !pending, onClick = { editing = false }) { Text("Cancelar") }
        },
    )
}

