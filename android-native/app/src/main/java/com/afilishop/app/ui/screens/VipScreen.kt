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
import com.afilishop.app.model.SubscriptionPlan
import com.afilishop.app.ui.AfiliShopViewModel
import java.text.NumberFormat
import java.util.Locale

private const val FALLBACK_SKU = "professional_monthly"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VipScreen(viewModel: AfiliShopViewModel, padding: PaddingValues, onLogin: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context as? Activity
    var availableSkus by remember { mutableStateOf(emptySet<String>()) }
    val manager = remember { PlayBillingManager(context) { sku, token, acknowledge -> viewModel.activatePlayBilling(sku, token, acknowledge) } }
    LaunchedEffect(Unit) { viewModel.loadPlans() }
    LaunchedEffect(manager, state.plans) { manager.querySubscriptions(state.plans.map { it.code }.ifEmpty { listOf(FALLBACK_SKU) }) { details -> availableSkus = details.map { it.productId }.toSet() } }
    DisposableEffect(manager) { onDispose { manager.close() } }
    val plans = state.plans
    val formatter = NumberFormat.getCurrencyInstance(Locale("pt", "BR"))
    Scaffold(modifier = Modifier.padding(padding), topBar = { TopAppBar(title = { Text("Área VIP") }) }) { inner ->
        LazyColumn(Modifier.fillMaxSize().padding(inner).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(vertical = 16.dp)) {
            item { Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), modifier = Modifier.fillMaxWidth()) { Column(Modifier.padding(20.dp)) { Icon(Icons.Default.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary); Text("AfiliShop VIP", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 8.dp)); Text("Ferramentas premium para encontrar, publicar e acompanhar as melhores ofertas.", modifier = Modifier.padding(top = 6.dp)) } } }
            item { Text("Benefícios incluídos", style = MaterialTheme.typography.titleLarge) }
            items(listOf("Busca inteligente no Mercado Livre", "Publicações e vídeos premium", "Métricas de cliques e conversão", "Suporte e benefícios exclusivos")) { benefit -> RowBenefit(benefit) }
            if (plans.isEmpty()) item { Text("Nenhum plano ativo foi retornado pelo backend.") }
            items(plans, key = { it.id }) { plan -> PlanCard(plan, state.user != null, activity, availableSkus.contains(plan.code), manager, onLogin, state.billingMessage) }
        }
    }
}

@Composable
private fun PlanCard(plan: SubscriptionPlan, loggedIn: Boolean, activity: Activity?, available: Boolean, manager: PlayBillingManager, onLogin: () -> Unit, billingMessage: String?) {
    val formatter = NumberFormat.getCurrencyInstance(Locale("pt", "BR"))
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp)) {
            Text(plan.name, style = MaterialTheme.typography.titleLarge)
            Text(formatter.format(plan.priceBrl), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
            Text("${plan.slots} slots${plan.durationDays?.let { " • $it dias" } ?: ""}", style = MaterialTheme.typography.labelMedium)
            Button(onClick = { if (!loggedIn) onLogin() else if (activity != null && available) manager.launchSubscription(activity, plan.code) }, enabled = !loggedIn || available, modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) { Text(if (!loggedIn) "Entrar para assinar" else if (available) "Assinar com Google Play" else "SKU indisponível") }
            billingMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 10.dp)) }
        }
    }
}

@Composable
private fun RowBenefit(text: String) { Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) { Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary); Text(text, modifier = Modifier.padding(start = 10.dp)) } }
