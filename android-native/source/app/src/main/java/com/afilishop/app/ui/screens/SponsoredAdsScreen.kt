package com.afilishop.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.afilishop.app.model.SponsoredCampaign
import com.afilishop.app.ui.AfiliShopViewModel
import java.text.NumberFormat
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SponsoredAdsScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onBack: () -> Unit,
    onAdvertise: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.user?.id) { if (state.user != null) viewModel.loadSponsoredAdvertiser() }

    Scaffold(
        modifier = Modifier.padding(padding),
        topBar = {
            TopAppBar(
                title = { Text("Meus anúncios", fontWeight = FontWeight.Black) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Voltar") } },
            )
        },
    ) { inner ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(inner).padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp),
        ) {
            item {
                OutlinedButton(onClick = onAdvertise, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Campaign, null)
                    Text("Criar novo anúncio", modifier = Modifier.padding(start = 8.dp))
                }
            }
            if (state.sponsoredCampaigns.isEmpty()) {
                item {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(Icons.Default.Campaign, null, modifier = Modifier.size(52.dp), tint = MaterialTheme.colorScheme.primary)
                        Text("Você ainda não contratou um destaque.", modifier = Modifier.padding(top = 12.dp))
                    }
                }
            }
            items(state.sponsoredCampaigns, key = SponsoredCampaign::id) { campaign ->
                CampaignMetricsCard(campaign)
            }
            state.sponsoredMessage?.let { message -> item { Text(message, color = MaterialTheme.colorScheme.primary) } }
        }
    }
}

@Composable
private fun CampaignMetricsCard(campaign: SponsoredCampaign) {
    val ctr = if (campaign.impressions > 0) campaign.clicks * 100.0 / campaign.impressions else 0.0
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    model = campaign.product?.imageUrl,
                    contentDescription = campaign.product?.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(72.dp),
                )
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(campaign.product?.title ?: "Produto removido", fontWeight = FontWeight.Black, maxLines = 2)
                    Text("${campaign.planName} • ${formatCampaignMoney(campaign.amountBrl)}")
                }
                AssistChip(onClick = {}, label = { Text(statusLabel(campaign.status)) })
            }
            Text("Tempo restante: ${timeRemaining(campaign)}", fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Metric("Impressões", campaign.impressions.toString())
                Metric("Cliques", campaign.clicks.toString())
                Metric("CTR", String.format(Locale("pt", "BR"), "%.2f%%", ctr))
            }
            Text("Início: ${formatCampaignDate(campaign.startsAt ?: campaign.scheduledAt)}")
            Text("Encerramento: ${formatCampaignDate(campaign.endsAt)}")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.ReceiptLong, null, modifier = Modifier.size(18.dp))
                Text(
                    "Pagamento: ${paymentLabel(campaign.paymentStatus)}${campaign.paymentReference?.let { " • $it" }.orEmpty()}",
                    modifier = Modifier.padding(start = 6.dp),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun Metric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun statusLabel(value: String) = when (value) {
    "draft" -> "Rascunho"
    "pending_payment" -> "Aguardando pagamento"
    "scheduled" -> "Agendada"
    "active" -> "Ativa"
    "paused" -> "Pausada"
    "completed" -> "Concluída"
    "cancelled" -> "Cancelada"
    "rejected" -> "Rejeitada"
    else -> value
}

private fun paymentLabel(value: String) = when (value) {
    "pending" -> "Aguardando pagamento"
    "paid" -> "Confirmado"
    "declined" -> "Recusado"
    "refunded" -> "Reembolsado"
    "refund_requested" -> "Reembolso solicitado"
    else -> value
}

private fun timeRemaining(campaign: SponsoredCampaign): String {
    val endValue = campaign.endsAt ?: return "aguardando ativação"
    val end = runCatching { Instant.parse(endValue) }.getOrNull() ?: return "aguardando ativação"
    val duration = Duration.between(Instant.now(), end)
    if (duration.isNegative || duration.isZero) return "encerrado"
    val hours = duration.toHours()
    val minutes = duration.minusHours(hours).toMinutes()
    return if (hours >= 24) "${hours / 24}d ${hours % 24}h" else "${hours}h ${minutes}min"
}

private fun formatCampaignDate(value: String?): String = value?.let {
    runCatching {
        DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
            .withZone(ZoneId.systemDefault())
            .format(Instant.parse(it))
    }.getOrDefault(it)
} ?: "—"

private fun formatCampaignMoney(value: Double): String =
    NumberFormat.getCurrencyInstance(Locale("pt", "BR")).format(value)
