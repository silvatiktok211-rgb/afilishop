package com.afilishop.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Star
import com.afilishop.app.ui.components.AfiliCard as Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.afilishop.app.model.PointTransaction
import com.afilishop.app.ui.AfiliShopViewModel
import kotlin.math.max

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatorWalletScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    // A carteira não pode considerar apenas o perfil como snapshot suficiente.
    // Sempre atualiza saldo, transações e assinatura ao entrar nesta rota.
    LaunchedEffect(state.user?.id) {
        if (state.user != null) {
            viewModel.loadAccountData()
            viewModel.loadPoints()
        }
    }

    val totalSlots = state.subscription?.slotsTotal ?: 0
    val usedSlots = state.subscription?.slotsUsed ?: 0
    val remainingSlots = max(totalSlots - usedSlots, 0)
    val plan = if (state.subscription?.status == "active") "VIP" else "Free"
    val transactions = state.pointTransactions
    val (totalEarned, totalSpent, promotionSpent) = remember(transactions) {
        Triple(
            transactions.filter { it.delta > 0 }.sumOf { it.delta },
            -transactions.filter { it.delta < 0 }.sumOf { it.delta },
            -transactions.filter { it.delta < 0 && it.reason == "video_promotion" }.sumOf { it.delta },
        )
    }

    Scaffold(
        modifier = Modifier.padding(padding),
        topBar = {
            TopAppBar(
                title = { Text("Carteira", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, "Voltar")
                    }
                },
            )
        },
    ) { inner ->
        LazyColumn(
            modifier = Modifier.fillMaxWidth().padding(inner),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                ) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.AccountBalanceWallet,
                                null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                "Resumo da carteira",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            WalletMetric("Moedas", (state.points?.balance ?: 0).toString(), Modifier.weight(1f))
                            WalletMetric("Slots", remainingSlots.toString(), Modifier.weight(1f))
                            WalletMetric("Plano", plan, Modifier.weight(1f))
                        }
                    }
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                    Column(
                        Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("Movimentação", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            WalletMetric("Ganhos", "+$totalEarned", Modifier.weight(1f))
                            WalletMetric("Gastos", "-$totalSpent", Modifier.weight(1f))
                            WalletMetric("Impulso", "-$promotionSpent", Modifier.weight(1f))
                        }
                    }
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                    Column(
                        Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Inventory2, null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                "Slots do plano",
                                modifier = Modifier.padding(start = 8.dp),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Text("Disponíveis: $remainingSlots")
                        Text("Utilizados: $usedSlots")
                        Text("Total do plano: $totalSlots")
                        state.subscription?.expiresAt?.takeIf { it.isNotBlank() }?.let {
                            Text(
                                "Validade: ${it.take(10)}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                    Column(
                        Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.RocketLaunch, null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                "Impulsionamento",
                                modifier = Modifier.padding(start = 8.dp),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Text(
                            "Abra um vídeo seu e toque em “Impulsione seu vídeo” ou use os três pontinhos > “Impulsionar vídeo”.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            "Quando uma campanha é criada, o gasto aparece aqui no histórico como impulsionamento.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }

            item {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                    Icon(Icons.Default.History, null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        "Histórico recente",
                        modifier = Modifier.padding(start = 8.dp),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            if (transactions.isEmpty()) {
                item {
                    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                        Text(
                            "Ainda não há movimentações de moedas nesta conta.",
                            modifier = Modifier.padding(18.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(transactions.take(12), key = PointTransaction::id) { transaction ->
                    WalletTransactionRow(transaction)
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Star, null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                "Como funcionam as moedas",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                        Text(
                            "Moedas e pontos usam o mesmo saldo protegido da conta. Ganhos e gastos aparecem no histórico acima.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            "Este saldo é usado nas funções do AfiliShop e não está disponível para saque.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WalletTransactionRow(transaction: PointTransaction) {
    val positive = transaction.delta >= 0
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        walletReasonLabel(transaction.reason),
                        fontWeight = FontWeight.SemiBold,
                    )
                    transaction.createdAt?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            it.take(10),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
                Text(
                    (if (positive) "+" else "") + transaction.delta.toString(),
                    fontWeight = FontWeight.Bold,
                    color = if (positive) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                )
            }
            if (!transaction.refId.isNullOrBlank()) {
                HorizontalDivider(Modifier.padding(top = 9.dp, bottom = 7.dp))
                Text(
                    "Referência: ${transaction.refId.take(8)}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

private fun walletReasonLabel(reason: String): String = when (reason) {
    "video_watch" -> "Recompensa por assistir vídeo"
    "video_promotion" -> "Impulsionamento de vídeo"
    "live_gift" -> "Presente em live"
    "store_visit" -> "Visita à loja"
    "purchase" -> "Compra"
    "ad_watched" -> "Anúncio assistido"
    else -> reason.replace('_', ' ').replaceFirstChar { it.uppercase() }
}

@Composable
private fun WalletMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
        Text(
            label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

