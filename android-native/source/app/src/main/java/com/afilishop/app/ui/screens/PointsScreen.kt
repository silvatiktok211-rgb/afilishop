package com.afilishop.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Stars
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.afilishop.app.ui.AfiliShopViewModel
import com.afilishop.app.ui.components.AfiliCard
import java.text.NumberFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PointsScreen(viewModel: AfiliShopViewModel, padding: PaddingValues, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val number = remember { NumberFormat.getIntegerInstance(Locale("pt", "BR")) }
    LaunchedEffect(state.user?.id) { viewModel.loadPoints() }
    Scaffold(modifier = Modifier.padding(padding), topBar = {
        TopAppBar(title = { Text("Pontos") }, navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar") }
        })
    }) { inner ->
        LazyColumn(
            Modifier.fillMaxSize().padding(inner), verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(16.dp),
        ) {
            item(key = "balance") {
                AfiliCard(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                            Icon(Icons.Outlined.Stars, null, Modifier.padding(18.dp).size(36.dp), tint = MaterialTheme.colorScheme.primary)
                        }
                        Text("Seu saldo", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(number.format(state.points?.balance ?: 0), style = MaterialTheme.typography.displaySmall)
                        Text("pontos", color = MaterialTheme.colorScheme.primary)
                        Text("Acompanhe as atividades que movimentaram seu saldo.", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
            item(key = "history-title") { Text("Histórico", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 8.dp)) }
            if (state.pointTransactions.isEmpty()) item { Text("Nenhuma transação encontrada.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(state.pointTransactions, key = { it.id }) { tx ->
                AfiliCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(if (tx.delta >= 0) Icons.Outlined.Add else Icons.Outlined.Remove, null,
                            tint = if (tx.delta >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(tx.reason, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text("${if (tx.delta > 0) "+" else ""}${number.format(tx.delta)}", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }
}
