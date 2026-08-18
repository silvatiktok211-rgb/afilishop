package com.afilishop.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.afilishop.app.ui.AfiliShopViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VipScreen(viewModel: AfiliShopViewModel, padding: PaddingValues, onLogin: () -> Unit) {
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
            item { Text("Escolha seu plano", style = MaterialTheme.typography.titleLarge) }
            items(listOf("Busca inteligente no Mercado Livre", "Publicações e vídeos premium", "Métricas de cliques e conversão", "Suporte e benefícios exclusivos")) { benefit ->
                RowBenefit(benefit)
            }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp)) {
                        Text("VIP Mensal", style = MaterialTheme.typography.titleLarge)
                        Text("A partir de R$ 19,90/mês", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
                        Button(onClick = onLogin, modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) { Text("Começar agora") }
                        OutlinedButton(onClick = {}, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Ver todos os planos") }
                    }
                }
            }
        }
    }
}

@Composable
private fun RowBenefit(text: String) {
    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
        Text(text, modifier = Modifier.padding(start = 10.dp))
    }
}
