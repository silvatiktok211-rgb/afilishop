package com.afilishop.app.ui.screens

import android.app.Activity
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.android.billingclient.api.BillingClient
import com.afilishop.app.data.SponsoredBillingManager
import com.afilishop.app.model.SponsoredPlan
import com.afilishop.app.model.SponsoredProduct
import com.afilishop.app.ui.AfiliShopViewModel
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SponsoredGold = androidx.compose.ui.graphics.Color(0xFFFFB52E)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SponsoredAdvertiseScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onBack: () -> Unit,
    onUpgrade: () -> Unit,
    onMyAds: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context as? Activity
    var selectedProduct by remember { mutableStateOf<SponsoredProduct?>(null) }
    var selectedPlan by remember { mutableStateOf<SponsoredPlan?>(null) }
    var startNow by remember { mutableStateOf(true) }
    var scheduledAt by remember { mutableStateOf(Instant.now()) }
    var helpVisible by remember { mutableStateOf(false) }
    var availableProducts by remember { mutableStateOf(emptySet<String>()) }

    val billing = remember {
        SponsoredBillingManager(
            context = context,
            onVerifiedPurchaseRequired = { campaignId, productId, token ->
                viewModel.activateSponsoredPurchase(campaignId, productId, token) { result ->
                    if (result.isSuccess) billingClearPending(context, campaignId)
                }
            },
            onPendingPurchase = {
                // O estado permanece aguardando pagamento; o token concluído será
                // recuperado no próximo onResume/conexão do BillingClient.
            },
        )
    }

    LaunchedEffect(state.user?.id, state.effectiveTier) {
        if (state.user != null && state.effectiveTier >= 1) viewModel.loadSponsoredAdvertiser()
    }
    LaunchedEffect(state.sponsoredOwnProducts) {
        if (selectedProduct == null) selectedProduct = state.sponsoredOwnProducts.firstOrNull()
    }
    LaunchedEffect(state.sponsoredPlans) {
        if (selectedPlan == null) {
            selectedPlan = state.sponsoredPlans.firstOrNull { it.code == "24h" }
                ?: state.sponsoredPlans.firstOrNull()
        }
        billing.queryProducts(state.sponsoredPlans.map(SponsoredPlan::googlePlaySku)) { details ->
            availableProducts = details.map { it.productId }.toSet()
        }
    }
    DisposableEffect(billing) { onDispose { billing.close() } }

    if (helpVisible) {
        AlertDialog(
            onDismissRequest = { helpVisible = false },
            title = { Text("Como funciona o Destaque") },
            text = {
                Text(
                    "Depois da confirmação segura do pagamento, seu produto entra na rotação da vitrine VIP pelo período contratado. O destaque aumenta a visibilidade, mas não garante vendas.",
                )
            },
            confirmButton = {
                TextButton(onClick = { helpVisible = false }) { Text("Entendi") }
            },
        )
    }

    Scaffold(
        modifier = Modifier.padding(padding),
        topBar = {
            TopAppBar(
                title = { Text("Anunciar no Destaque", fontWeight = FontWeight.Black) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Voltar") }
                },
                actions = {
                    IconButton(onClick = { helpVisible = true }) {
                        Icon(Icons.Default.HelpOutline, "Ajuda")
                    }
                },
            )
        },
    ) { inner ->
        if (state.effectiveTier < 1) {
            Column(
                Modifier.fillMaxSize().padding(inner).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Default.Campaign, null, tint = SponsoredGold, modifier = Modifier.size(56.dp))
                Text("Recurso exclusivo para afiliados VIP", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Assine um plano VIP para anunciar um produto da sua conta.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
                Button(onClick = onUpgrade, modifier = Modifier.fillMaxWidth()) { Text("Conhecer planos VIP") }
            }
            return@Scaffold
        }

        LazyColumn(
            Modifier.fillMaxSize().padding(inner).padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            contentPadding = PaddingValues(top = 10.dp, bottom = 36.dp),
        ) {
            item {
                Surface(
                    color = SponsoredGold.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, SponsoredGold),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Campaign, null, tint = SponsoredGold, modifier = Modifier.size(40.dp))
                        Column(Modifier.padding(start = 14.dp)) {
                            Text("Destaque patrocinado", fontWeight = FontWeight.Black, color = SponsoredGold)
                            Text("Seu produto aparecerá na rotação da vitrine VIP.")
                        }
                    }
                }
            }

            item {
                Text("1. Escolha o produto", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
                when {
                    state.isSponsoredLoading && state.sponsoredOwnProducts.isEmpty() -> {
                        Row(
                            Modifier.padding(top = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                            Text("Carregando os produtos da sua conta…")
                        }
                    }
                    state.sponsoredOwnProducts.isEmpty() -> {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                        ) {
                            Column(Modifier.padding(14.dp)) {
                                Text(
                                    state.sponsoredMessage
                                        ?: "Não foi possível localizar seus produtos ativos neste momento.",
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                                OutlinedButton(
                                    onClick = viewModel::loadSponsoredAdvertiser,
                                    modifier = Modifier.padding(top = 8.dp),
                                ) { Text("Tentar novamente") }
                            }
                        }
                    }
                    else -> Text(
                        if (state.sponsoredOwnProducts.size == 1) {
                            "1 produto disponível"
                        } else {
                            "${state.sponsoredOwnProducts.size} produtos disponíveis"
                        },
                        color = SponsoredGold,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 7.dp),
                    )
                }
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(state.sponsoredOwnProducts, key = { "${it.source}:${it.id}" }) { product ->
                        ProductChoice(
                            product = product,
                            selected = selectedProduct?.id == product.id && selectedProduct?.source == product.source,
                            onClick = { selectedProduct = product },
                        )
                    }
                }
            }

            item {
                Text("2. Escolha o período", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(state.sponsoredPlans.filter(SponsoredPlan::isActive), key = SponsoredPlan::id) { plan ->
                        PlanChoice(plan, selectedPlan?.id == plan.id) { selectedPlan = plan }
                    }
                }
            }

            item {
                Text("3. Início da campanha", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilterChip(
                        selected = startNow,
                        onClick = { startNow = true; scheduledAt = Instant.now() },
                        label = { Text("Começar agora") },
                    )
                    FilterChip(
                        selected = !startNow,
                        onClick = { startNow = false },
                        label = { Text("Agendar") },
                    )
                }
                if (!startNow) {
                    OutlinedButton(
                        onClick = {
                            pickSponsoredDateTime(context, scheduledAt) { picked -> scheduledAt = picked }
                        },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    ) {
                        Icon(Icons.Default.CalendarMonth, null)
                        Text(
                            formatSponsoredDate(scheduledAt),
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }

            selectedPlan?.let { plan ->
                item {
                    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SummaryLine("Plano selecionado", plan.name)
                            SummaryLine("Duração", formatDuration(plan.durationMinutes))
                            SummaryLine("Total", formatBrl(plan.priceBrl), emphasize = true)
                        }
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        "Seu produto participará da rotação do espaço patrocinado. A contratação não garante vendas.",
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            state.sponsoredMessage?.let { message ->
                item { Text(message, color = MaterialTheme.colorScheme.primary) }
            }

            item {
                val plan = selectedPlan
                val product = selectedProduct
                val productPublished = plan != null && plan.googlePlaySku in availableProducts
                Button(
                    onClick = {
                        if (plan == null || product == null || activity == null) return@Button
                        val requestedStart = if (startNow) Instant.now() else scheduledAt
                        viewModel.createSponsoredCheckout(product, plan, requestedStart.toString()) { result ->
                            result.onSuccess { response ->
                                val campaign = response.checkoutCampaign ?: return@onSuccess
                                val paymentProductId = response.paymentProductId ?: return@onSuccess
                                billing.launch(activity, campaign.id, state.user?.id.orEmpty(), paymentProductId)
                            }
                        }
                    },
                    enabled = product != null && plan != null && activity != null && productPublished && !state.isSponsoredLoading,
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                ) {
                    if (state.isSponsoredLoading) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Continuar para pagamento", fontWeight = FontWeight.Black)
                    }
                }
                if (plan != null && !productPublished) {
                    Text(
                        "O produto ${plan.googlePlaySku} ainda precisa ser publicado no Google Play Console.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                TextButton(onClick = onMyAds, modifier = Modifier.fillMaxWidth()) { Text("Ver meus anúncios") }
            }
        }
    }
}

@Composable
private fun ProductChoice(product: SponsoredProduct, selected: Boolean, onClick: () -> Unit) {
    Card(
        modifier = Modifier.width(260.dp).clickable(onClick = onClick),
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) SponsoredGold else MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(18.dp),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = product.imageUrl,
                contentDescription = product.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(82.dp),
            )
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(product.title, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(formatBrl(product.price), color = SponsoredGold, fontWeight = FontWeight.Black)
                Text(if (selected) "Selecionado" else "Trocar produto", style = MaterialTheme.typography.labelMedium)
            }
            if (selected) Icon(Icons.Default.CheckCircle, null, tint = SponsoredGold)
        }
    }
}

@Composable
private fun PlanChoice(plan: SponsoredPlan, selected: Boolean, onClick: () -> Unit) {
    Card(
        modifier = Modifier.width(132.dp).height(142.dp).clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) SponsoredGold else MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(
            Modifier.fillMaxSize().padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            plan.badge?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, color = SponsoredGold, fontWeight = FontWeight.Black)
                Spacer(Modifier.height(6.dp))
            }
            Text(plan.name, fontWeight = FontWeight.Bold)
            Text(formatBrl(plan.priceBrl), color = SponsoredGold, fontWeight = FontWeight.Black)
            if (selected) Icon(Icons.Default.CheckCircle, null, tint = SponsoredGold, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun SummaryLine(label: String, value: String, emphasize: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontWeight = if (emphasize) FontWeight.Black else FontWeight.Bold, color = if (emphasize) SponsoredGold else MaterialTheme.colorScheme.onSurface)
    }
}

private fun pickSponsoredDateTime(context: android.content.Context, current: Instant, onPicked: (Instant) -> Unit) {
    val zone = ZoneId.systemDefault()
    val value = ZonedDateTime.ofInstant(current, zone)
    DatePickerDialog(context, { _, year, month, day ->
        TimePickerDialog(context, { _, hour, minute ->
            onPicked(ZonedDateTime.of(year, month + 1, day, hour, minute, 0, 0, zone).toInstant())
        }, value.hour, value.minute, true).show()
    }, value.year, value.monthValue - 1, value.dayOfMonth).apply {
        datePicker.minDate = System.currentTimeMillis()
    }.show()
}

private fun formatSponsoredDate(value: Instant): String = DateTimeFormatter
    .ofPattern("dd/MM/yyyy 'às' HH:mm")
    .withZone(ZoneId.systemDefault())
    .format(value)

private fun formatDuration(minutes: Int): String = when {
    minutes % (24 * 60) == 0 -> "${minutes / (24 * 60)} dia${if (minutes > 24 * 60) "s" else ""}"
    minutes % 60 == 0 -> "${minutes / 60} horas"
    else -> "$minutes minutos"
}

private fun formatBrl(value: Double?): String = value?.let {
    NumberFormat.getCurrencyInstance(Locale("pt", "BR")).format(it)
} ?: "Consulte"

private fun billingClearPending(context: android.content.Context, campaignId: String) {
    context.applicationContext.getSharedPreferences("afilishop_sponsored_billing", android.content.Context.MODE_PRIVATE)
        .takeIf { it.getString("campaign_id", null) == campaignId }
        ?.edit()?.remove("campaign_id")?.remove("product_id")?.apply()
}
