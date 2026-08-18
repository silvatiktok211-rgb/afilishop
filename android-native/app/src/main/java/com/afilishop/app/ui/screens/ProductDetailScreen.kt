package com.afilishop.app.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import com.afilishop.app.ui.AfiliShopViewModel
import com.afilishop.app.util.MercadoLivreLinkParser
import java.text.NumberFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductDetailScreen(viewModel: AfiliShopViewModel, id: String, padding: PaddingValues, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val product = state.selectedProduct
    val context = LocalContext.current
    var comment by remember { mutableStateOf("") }
    LaunchedEffect(id) {
        viewModel.selectProduct(id)
        viewModel.loadProductExtras(id)
        viewModel.loadFavorites()
    }
    BackHandler { onBack() }
    Scaffold(modifier = Modifier.padding(padding), topBar = {
        TopAppBar(title = { Text("Produto") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Voltar") } }, actions = {
            IconButton(onClick = { viewModel.toggleFavorite(id) }, enabled = state.user != null) { Icon(if (state.favoriteIds.contains(id)) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Favorito") }
        })
    }) { inner ->
        if (product == null) {
            Text("Carregando produto…", Modifier.padding(inner).padding(20.dp))
            return@Scaffold
        }
        val formatter = NumberFormat.getCurrencyInstance(Locale("pt", "BR"))
        val link = product.affiliateUrl ?: product.originalAffiliateUrl
        Column(Modifier.padding(inner).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 8.dp)) {
            AsyncImage(model = product.imageUrl ?: product.images.firstOrNull(), contentDescription = product.title, modifier = Modifier.fillMaxWidth().height(280.dp), contentScale = ContentScale.Crop)
            Spacer(Modifier.height(16.dp))
            Text(product.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(product.price?.let(formatter::format) ?: "Consultar preço", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                product.discountPercentage?.let { Text("-${it.toInt()}%", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold) }
            }
            product.oldPrice?.let { Text(formatter.format(it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (product.freeShipping) Text("Frete grátis", color = MaterialTheme.colorScheme.tertiary, modifier = Modifier.padding(top = 8.dp))
            Spacer(Modifier.height(18.dp))
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp)) {
                    Text("Sobre este produto", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    Text(product.description ?: "Produto selecionado pelos criadores AfiliShop. Consulte todos os detalhes e condições no anúncio.")
                }
            }
            if (state.productOffers.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Text("Ofertas e lojas", style = MaterialTheme.typography.titleLarge)
                state.productOffers.forEach { offer -> ListItem(headlineContent = { Text(offer.store ?: "Oferta") }, supportingContent = { Text(offer.price?.let(formatter::format) ?: offer.url) }) }
            }
            if (state.priceHistory.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text("Histórico recente: ${state.priceHistory.take(5).joinToString { formatter.format(it.price) }}", style = MaterialTheme.typography.labelMedium)
            }
            Spacer(Modifier.height(16.dp))
            link?.let { affiliateLink ->
                val resolved = MercadoLivreLinkParser.resolve(affiliateLink)
                Button(onClick = { viewModel.recordProductClick(id); context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(affiliateLink))) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.OpenInNew, null)
                    Text(if (resolved.isMercadoLivre) "Ver oferta no Mercado Livre" else "Ver oferta", Modifier.padding(start = 8.dp))
                }
                if (resolved.isMercadoLivre && resolved.candidates.isNotEmpty()) Text("Link reconhecido: ${resolved.candidates.first().reason}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                IconButton(onClick = { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, affiliateLink) }, "Compartilhar oferta")) }) { Icon(Icons.Default.Share, "Compartilhar") }
            }
            Spacer(Modifier.height(16.dp))
            Text("Comentários", style = MaterialTheme.typography.titleLarge)
            state.productComments.forEach { item -> ListItem(headlineContent = { Text(item.profile?.displayName ?: "Usuário") }, supportingContent = { Text(item.content) }) }
            if (state.user != null) {
                OutlinedTextField(value = comment, onValueChange = { comment = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Escreva um comentário") }, maxLines = 3)
                Button(onClick = { viewModel.addProductComment(id, comment.trim()); comment = "" }, enabled = comment.isNotBlank(), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Comentar") }
            }
        }
    }
}
