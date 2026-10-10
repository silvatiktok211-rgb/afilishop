package com.afilishop.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import com.afilishop.app.ui.components.AfiliCard as Card
import androidx.compose.material3.MaterialTheme
import com.afilishop.app.ui.components.AfiliTextField as OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.afilishop.app.data.SocialSafetyViolation
import com.afilishop.app.data.backendFailureMessage
import com.afilishop.app.ui.AfiliShopViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Restricted review inside the existing administrative moderation section. */
@Composable
internal fun SocialSafetyReview(viewModel: AfiliShopViewModel, viewerId: String?) {
    val scope = rememberCoroutineScope()
    var events by remember(viewerId) { mutableStateOf(emptyList<SocialSafetyViolation>()) }
    var error by remember(viewerId) { mutableStateOf<String?>(null) }
    var busy by remember(viewerId) { mutableStateOf(false) }
    var selected by remember(viewerId) { mutableStateOf<SocialSafetyViolation?>(null) }
    var decision by remember { mutableStateOf("uphold") }
    var note by remember { mutableStateOf("") }
    suspend fun reload() {
        busy = true
        try { events = viewModel.socialSafetyViolations(); error = null }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) { error = backendFailureMessage(failure, "revisão de segurança") }
        finally { busy = false }
    }
    LaunchedEffect(viewerId) { if (viewerId != null) reload() }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Segurança de comentários e mensagens", style = MaterialTheme.typography.titleMedium)
            Text("Casos graves aguardam revisão. As evidências são restritas à administração.")
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            TextButton(enabled = !busy, onClick = { scope.launch { reload() } }) {
                Text(if (busy) "Carregando…" else "Atualizar casos")
            }
            if (!busy && error == null && events.isEmpty()) Text("Nenhum caso grave registrado.")
            events.forEach { event ->
                TextButton(onClick = { selected = event; decision = "uphold"; note = "" }) {
                    Text("${if (event.kind == "message") "Conversa" else "Comentário"} · ${event.createdAt}\n" +
                        if (event.reviewDecision == null) "Aguardando revisão" else "Revisado: ${event.reviewDecision}")
                }
            }
        }
    }
    selected?.let { event ->
        AlertDialog(
            onDismissRequest = { if (!busy) selected = null },
            title = { Text("Revisar caso de segurança") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Regra: ${event.reason}\nRemetente: ${event.actorId}\nConta atribuída: ${event.penalizedUserId ?: "Nenhuma"}")
                    Text("Texto bloqueado: ${event.content}")
                    Text("Contexto: ${event.context}")
                    Text("Regras: ${event.ruleIds.joinToString()}\nRestrição até: ${event.blockedUntil ?: "Sem prazo"}")
                    Row {
                        listOf("uphold" to "Manter", "release" to "Liberar", "ban" to "Banir").forEach { (value, label) ->
                            TextButton(enabled = !busy && (value != "ban" || event.penalizedUserId != null),
                                onClick = { decision = value }) { Text(if (decision == value) "✓ $label" else label) }
                        }
                    }
                    if (decision == "ban") Text("Banimento da conta atribuída, após revisão humana.")
                    OutlinedTextField(value = note, onValueChange = { note = it.take(1000) },
                        enabled = !busy, label = { Text("Justificativa interna (obrigatória)") })
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(enabled = !busy && note.trim().length >= 5, onClick = {
                    scope.launch {
                        busy = true
                        try {
                            check(viewModel.reviewSocialSafety(event.id, decision, note.trim()))
                            selected = null
                            reload()
                        } catch (cancelled: CancellationException) { throw cancelled }
                        catch (failure: Exception) { error = backendFailureMessage(failure, "revisão de segurança") }
                        finally { busy = false }
                    }
                }) { Text("Confirmar decisão") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { selected = null }) { Text("Cancelar") } },
        )
    }
}

