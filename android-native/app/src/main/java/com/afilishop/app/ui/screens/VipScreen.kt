package com.afilishop.app.ui.screens

import android.app.Activity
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.afilishop.app.data.PlayBillingManager
import com.afilishop.app.data.VipStatusRepository
import com.afilishop.app.data.VipStatusSnapshot
import com.afilishop.app.model.SubscriptionPlan
import com.afilishop.app.ui.AfiliShopViewModel
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.max

private const val FALLBACK_SKU = "professional_monthly"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VipScreen(viewModel: AfiliShopViewModel, padding: PaddingValues, onLogin: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context as? Activity
    var availableSkus by remember { mutableStateOf(emptySet<String>()) }
    var vipStatus by remember { mutableStateOf(VipStatusSnapshot()) }
    val statusRepository = remember { VipStatusRepository(context) }
    val manager = remember {
        PlayBillingManager(context) { sku, token, acknowledge ->
            viewModel.activatePlayBilling(sku, token, acknowledge)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.loadPlans()
        if (state.user != null) viewModel.loadAccountData()
    }
    LaunchedEffect(state.user?.id) {
        vipStatus = if (state.user != null) statusRepository.load() else VipStatusSnapshot()
    }
    LaunchedEffect(manager, state.plans) {
        manager.querySubscriptions(
            state.plans.filter { it.priceBrl > 0 }.map { it.code }.ifEmpty { listOf(FALLBACK_SKU) },
        ) { details -> availableSkus = details.map { it.productId }.toSet() }
    }
    DisposableEffect(manager, statusRepository) {
        onDispose {
            manager.close()
            statusRepository.close()
        }
    }

    val plans = state.plans
    val subscription = state.subscription
    val baseLimit = subscription?.slotsTotal ?: plans.firstOrNull { it.tier == (subscription?.tier ?: 0) }?.slots ?: 0
    val normalRemaining = max(baseLimit - vipStatus.usedToday, 0)
    val totalRemaining = normalRemaining + vipStatus.extraCredits

    Scaffold(
        modifier = Modifier.padding(padding),
        topBar = { TopAppBar(title = { Text("Área VIP") }) },
    ) { inner ->
        LazyColumn(
            Modifier.fillMaxSize().padding(inner).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(vertical = 16.dp),
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(20.dp)) {
                        Icon(Icons.Default.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            "AfiliShop VIP",
                            style = MaterialTheme.typography.headlineSmall,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        Text(
                            "IA especializada em produtos do Mercado Livre, ranking de ofertas e ferramentas para afiliados.",
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }

            if (state.user != null) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row {
                                Icon(Icons.Default.Search, null, tint = MaterialTheme.colorScheme.primary)
                                Text(
                                    "Seu uso de IA hoje",
                                    style = MaterialTheme.typography.titleLarge,
                                    modifier = Modifier.padding(start = 10.dp),
                                )
                            }
                            Text("${vipStatus.usedToday} buscas usadas hoje")
                            Text("$normalRemaining buscas do plano disponíveis")
                            Text("${vipStatus.extraCredits} buscas extras em saldo")
                            Text(
                                "$totalRemaining buscas disponíveis agora",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            if (vipStatus.totalExtraPurchased > 0) {
                                Text(
                                    "Total de buscas extras adquiridas: ${vipStatus.totalExtraPurchased}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            item { Text("Benefícios incluídos", style = MaterialTheme.typography.titleLarge) }
            items(
                listOf(
                    "Busca inteligente no Mercado Livre",
                    "Cada slot do plano vale 1 busca de IA por dia",
                    "Filtro de relevância para evitar acessórios fora do pedido",
                    "Produtos, vídeos e métricas para afiliados",
                    "Créditos extras só são consumidos após o limite diário",
                ),
            ) { benefit -> RowBenefit(benefit) }

            if (plans.isEmpty()) {
                item { Text("Nenhum plano ativo foi retornado pelo backend.") }
            }
            items(plans, key = { it.id }) { plan ->
                val currentTier = subscription?.tier ?: 0
                val isCurrent = state.user != null && plan.tier == currentTier
                PlanCard(
                    plan = plan,
                    loggedIn = state.user != null,
                    isCurrent = isCurrent,
                    activity = activity,
                    available = availableSkus.contains(plan.code),
                    manager = manager,
                    onLogin = onLogin,
                    billingMessage = state.billingMessage,
                )
            }
        }
    }
}

@Composable
private fun PlanCard(
    plan: SubscriptionPlan,
    loggedIn: Boolean,
    isCurrent: Boolean,
    activity: Activity?,
    available: Boolean,
    manager: PlayBillingManager,
    onLogin: () -> Unit,
    billingMessage: String?,
) {
    val formatter = NumberFormat.getCurrencyInstance(Locale("pt", "BR"))
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp)) {
            Text(plan.name, style = MaterialTheme.typography.titleLarge)
            Text(
                if (plan.priceBrl <= 0) "Grátis" else formatter.format(plan.priceBrl),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp),
            )
            Text(
                "${plan.slots} produtos ativos • ${plan.slots} buscas de IA por dia${plan.durationDays?.let { " • $it dias" } ?: ""}",
                style = MaterialTheme.typography.labelMedium,
            )

            when {
                isCurrent -> Button(
                    onClick = {},
                    enabled = false,
                    modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                ) { Text("Plano atual") }

                plan.priceBrl <= 0 -> Button(
                    onClick = {},
                    enabled = false,
                    modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                ) { Text("Plano gratuito") }

                !loggedIn -> Button(
                    onClick = onLogin,
                    modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                ) { Text("Entrar para assinar") }

                else -> Button(
                    onClick = {
                        if (activity != null && available) manager.launchSubscription(activity, plan.code)
                    },
                    enabled = available,
                    modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                ) { Text(if (available) "Assinar com Google Play" else "SKU indisponível") }
            }

            billingMessage?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun RowBenefit(text: String) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
        Text(text, modifier = Modifier.padding(start = 10.dp))
    }
}
