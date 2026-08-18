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
import androidx.compose.material3.OutlinedButton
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
import com.afilishop.app.ui.AfiliShopViewModel

private const val PROFESSIONAL_SKU = "professional_monthly"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VipScreen(viewModel: AfiliShopViewModel, padding: PaddingValues, onLogin: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context as? Activity
    var billingReady by remember { mutableStateOf(false) }
    val manager = remember {
        PlayBillingManager(context) { sku, token, acknowledge -> viewModel.activatePlayBilling(sku, token, acknowledge) }
    }
    LaunchedEffect(manager) {
        manager.querySubscriptions(listOf(PROFESSIONAL_SKU)) { details -> billingReady = details.isNotEmpty() }
    }
    DisposableEffect(manager) { onDispose { manager.close() } }

    Scaffold(modifier = Modifier.padding(padding), topBar = { TopAppBar(title = { Text("Área VIP") }) }) { inner ->
        LazyColumn(Modifier.fillMaxSize().padding(inner).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(vertical = 16.dp)) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp)) {
                        Icon(Icons.Default.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary)
                        Text("AfiliShop VIP", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 8.dp))
                        Text("Ferramentas premium para encontrar, publicar e acompanhar as melhores ofertas.", modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
            item { Text("Benefícios incluídos", style = MaterialTheme.typography.titleLarge) }
            items(listOf("Busca inteligente no Mercado Livre", "Publicações e vídeos premium", "Métricas de cliques e conversão", "Suporte e benefícios exclusivos")) { benefit -> RowBenefit(benefit) }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp)) {
                        Text("VIP Mensal", style = MaterialTheme.typography.titleLarge)
                        Text("Plano Profissional", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
                        Button(
                            onClick = {
                                if (state.user == null) onLogin()
                                else if (activity != null && billingReady) manager.launchSubscription(activity, PROFESSIONAL_SKU)
                            },
                            enabled = state.user == null || billingReady,
                            modifier = Modifier.fillMaxWidth().padding(top = 14.dp)
                        ) { Text(if (state.user == null) "Entrar para assinar" else if (billingReady) "Assinar com Google Play" else "Carregando planos…") }
                        state.billingMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 10.dp)) }
                        OutlinedButton(onClick = {}, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Ver todos os planos") }
                    }
                }
            }
        }
    }
}

@Composable
private fun RowBenefit(text: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
        Text(text, modifier = Modifier.padding(start = 10.dp))
    }
}
