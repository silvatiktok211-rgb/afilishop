package com.afilishop.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import com.afilishop.app.ui.components.AfiliTextField as OutlinedTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.afilishop.app.model.AdminUser
import com.afilishop.app.model.AdminHistoryEntry
import com.afilishop.app.ui.AfiliShopViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun AdminUserActions(user: AdminUser, viewModel: AfiliShopViewModel) {
    val scope = rememberCoroutineScope()
    var action by remember(user.id) { mutableStateOf<String?>(null) }
    var reason by remember(user.id) { mutableStateOf("") }
    var pending by remember(user.id) { mutableStateOf(false) }
    var error by remember(user.id) { mutableStateOf<String?>(null) }
    var history by remember(user.id) { mutableStateOf<List<AdminHistoryEntry>?>(null) }
    val actions = listOf(
        (if (user.isBanned) "unban" else "ban") to (if (user.isBanned) "Desbanir" else "Banir"),
        (if (user.postingPaused) "resume" else "pause") to (if (user.postingPaused) "Liberar publicações" else "Pausar publicações"),
        "hide_content" to "Desativar publicações",
    )
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Text(if (user.isBanned) "Conta banida" else if (user.postingPaused) "Publicações pausadas" else "Conta ativa")
        actions.forEach { (id, label) ->
            TextButton(enabled = !pending, onClick = { action = id; reason = ""; error = null }) { Text(label) }
        }
        TextButton(enabled = !pending, onClick = {
            pending = true
            error = null
            scope.launch {
                try { history = viewModel.adminUserHistory(user.id)
                } catch (cancelled: CancellationException) { throw cancelled
                } catch (_: Exception) { error = "Não foi possível carregar o histórico."
                } finally { pending = false }
            }
        }) { Text(if (pending) "Carregando…" else "Ver histórico") }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
    action?.let { chosen ->
        AlertDialog(onDismissRequest = { if (!pending) action = null },
            title = { Text(actions.firstOrNull { it.first == chosen }?.second ?: "Moderar conta") },
            text = { Column {
                Text(user.displayName ?: user.id)
                OutlinedTextField(value = reason, onValueChange = { reason = it.take(500) }, label = { Text("Motivo") })
                error?.let { Text(it) }
            } },
            confirmButton = { TextButton(enabled = !pending, onClick = {
                pending = true
                scope.launch {
                    try { check(viewModel.moderateUser(user.id, chosen, reason)); action = null
                    } catch (cancelled: CancellationException) { throw cancelled
                    } catch (_: Exception) { error = "A ação não foi concluída. Verifique a conexão e suas permissões."
                    } finally { pending = false }
                }
            }) { Text(if (pending) "Salvando…" else "Confirmar") } },
            dismissButton = { TextButton(enabled = !pending, onClick = { action = null }) { Text("Cancelar") } },
        )
    }
    history?.let { entries ->
        AlertDialog(onDismissRequest = { history = null }, title = { Text("Histórico · últimos 100 eventos") },
            text = {
                LazyColumn(Modifier.heightIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (entries.isEmpty()) item { Text("Nenhum evento registrado.") }
                    items(entries, key = { it.kind + it.id }) { entry ->
                        Column {
                            Text(entry.kind, style = MaterialTheme.typography.labelLarge)
                            Text(entry.detail)
                            Text(entry.createdAt.orEmpty(), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }, confirmButton = { TextButton(onClick = { history = null }) { Text("Fechar") } },
        )
    }
}

