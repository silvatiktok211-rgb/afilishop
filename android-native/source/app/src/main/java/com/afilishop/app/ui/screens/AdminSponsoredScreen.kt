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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.afilishop.app.model.SponsoredCampaign
import com.afilishop.app.model.SponsoredRequest
import com.afilishop.app.ui.AfiliShopViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminSponsoredScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var maxActive by remember { mutableStateOf(state.sponsoredSettings.maxActive.toString()) }
    var rotationSeconds by remember { mutableStateOf(state.sponsoredSettings.rotationSeconds.toString()) }
    val planPrices = remember { mutableStateMapOf<String, String>() }

    LaunchedEffect(state.isAdmin) { if (state.isAdmin) viewModel.loadSponsoredAdmin() }
    LaunchedEffect(state.sponsoredSettings) {
        maxActive = state.sponsoredSettings.maxActive.toString()
        rotationSeconds = state.sponsoredSettings.rotationSeconds.toString()
    }
    LaunchedEffect(state.sponsoredPlans) {
        state.sponsoredPlans.forEach { plan -> planPrices.putIfAbsent(plan.id, plan.priceBrl.toString()) }
    }

    Scaffold(
        modifier = Modifier.padding(padding),
        topBar = {
            TopAppBar(
                title = { Text("Anúncios patrocinados", fontWeight = FontWeight.Black) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Voltar") } },
            )
        },
    ) { inner ->
        if (!state.isAdmin) {
            Text("Acesso restrito à administração.", Modifier.padding(inner).padding(24.dp))
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(inner).padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp),
        ) {
            item {
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Campaign, null, tint = MaterialTheme.colorScheme.primary)
                            Text("Configuração da vitrine", fontWeight = FontWeight.Black, modifier = Modifier.padding(start = 8.dp))
                        }
                        OutlinedTextField(
                            value = maxActive,
                            onValueChange = { maxActive = it.filter(Char::isDigit) },
                            label = { Text("Máximo simultâneo") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = rotationSeconds,
                            onValueChange = { rotationSeconds = it.filter(Char::isDigit) },
                            label = { Text("Intervalo da rotação (segundos)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Button(
                            onClick = {
                                viewModel.adminSponsoredAction(
                                    SponsoredRequest(
                                        action = "admin",
                                        adminAction = "update_settings",
                                        maxActive = maxActive.toIntOrNull(),
                                        rotationSeconds = rotationSeconds.toIntOrNull(),
                                    ),
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Salvar configuração") }
                    }
                }
            }

            item { Text("Preços dos planos", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black) }
            items(state.sponsoredPlans, key = { "plan-${it.id}" }) { plan ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(plan.name, fontWeight = FontWeight.Bold)
                            Text("${plan.durationMinutes} minutos • ${plan.googlePlaySku}", style = MaterialTheme.typography.bodySmall)
                        }
                        OutlinedTextField(
                            value = planPrices[plan.id].orEmpty(),
                            onValueChange = { planPrices[plan.id] = it.replace(',', '.') },
                            label = { Text("R$") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.size(width = 108.dp, height = 60.dp),
                        )
                        IconButton(onClick = {
                            viewModel.adminSponsoredAction(
                                SponsoredRequest(
                                    action = "admin",
                                    adminAction = "update_plan",
                                    planCode = plan.code,
                                    priceBrl = planPrices[plan.id]?.toDoubleOrNull(),
                                ),
                            )
                        }) { Text("✓", fontWeight = FontWeight.Black) }
                    }
                }
            }

            item {
                Text("Campanhas", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
                Text(
                    "${state.sponsoredAdminCampaigns.count { it.status == "active" }} ativas • ${state.sponsoredAdminCampaigns.size} no total",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(state.sponsoredAdminCampaigns, key = SponsoredCampaign::id) { campaign ->
                AdminCampaignCard(campaign, viewModel::adminSponsoredAction)
            }
            state.sponsoredMessage?.let { message -> item { Text(message, color = MaterialTheme.colorScheme.primary) } }
        }
    }
}

@Composable
private fun AdminCampaignCard(campaign: SponsoredCampaign, action: (SponsoredRequest) -> Unit) {
    fun perform(name: String, reason: String? = null, extendMinutes: Int? = null) {
        action(
            SponsoredRequest(
                action = "admin",
                adminAction = name,
                campaignId = campaign.id,
                reason = reason,
                extendMinutes = extendMinutes,
            ),
        )
    }
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    model = campaign.product?.imageUrl,
                    contentDescription = campaign.product?.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(64.dp),
                )
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(campaign.product?.title ?: "Produto removido", fontWeight = FontWeight.Black, maxLines = 2)
                    Text("Anunciante: ${campaign.product?.sellerName ?: campaign.advertiserId}")
                    Text("${campaign.status} • pagamento ${campaign.paymentStatus}")
                }
            }
            Text("${campaign.impressions} impressões • ${campaign.clicks} cliques")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (campaign.paymentStatus == "paid" && campaign.status in setOf("paused", "rejected")) {
                    OutlinedButton(onClick = { perform("approve") }, modifier = Modifier.weight(1f)) { Text("Aprovar") }
                }
                if (campaign.status == "active" || campaign.status == "scheduled") {
                    OutlinedButton(onClick = { perform("pause") }, modifier = Modifier.weight(1f)) { Text("Pausar") }
                }
                if (campaign.status !in setOf("completed", "cancelled", "rejected")) {
                    OutlinedButton(onClick = { perform("reject", "Produto inadequado") }, modifier = Modifier.weight(1f)) { Text("Rejeitar") }
                }
            }
            OutlinedButton(
                onClick = { perform("block_product", "Produto bloqueado pela administração") },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Bloquear produto da vitrine") }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (campaign.status !in setOf("completed", "cancelled")) {
                    OutlinedButton(onClick = { perform("extend", extendMinutes = 24 * 60) }, modifier = Modifier.weight(1f)) { Text("+1 dia") }
                    OutlinedButton(onClick = { perform("cancel") }, modifier = Modifier.weight(1f)) { Text("Cancelar") }
                }
                if (campaign.paymentStatus == "paid") {
                    OutlinedButton(onClick = { perform("refund", "Reembolso liberado pela administração") }, modifier = Modifier.weight(1f)) { Text("Reembolso") }
                }
            }
        }
    }
}
