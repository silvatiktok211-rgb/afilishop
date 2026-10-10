package com.afilishop.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.afilishop.app.ui.AfiliShopViewModel
import com.afilishop.app.ui.components.ProductCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoreScreen(viewModel: AfiliShopViewModel, slug: String, padding: PaddingValues, onBack: () -> Unit, onProduct: (String) -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(slug) { viewModel.loadStore(slug) }
    val store = state.store
    Scaffold(
        modifier = Modifier.padding(padding),
        topBar = { TopAppBar(title = { Text(store?.name ?: "Loja") }, navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar") }
        }) },
    ) { inner ->
        // Banner and catalog share one scroll container, including at large font scales.
        LazyVerticalGrid(
            columns = GridCells.Adaptive(156.dp), modifier = Modifier.fillMaxSize().padding(inner),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (store == null) {
                item(span = { GridItemSpan(maxLineSpan) }) { Text("Carregando loja…") }
            } else {
                item(key = "store-header", span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (!store.bannerUrl.isNullOrBlank()) AsyncImage(
                            model = store.bannerUrl, contentDescription = "Capa de ${store.name}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 7f).clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer),
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                                Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                                    if (store.logoUrl.isNullOrBlank()) Icon(Icons.Outlined.Storefront, null, tint = MaterialTheme.colorScheme.primary)
                                    else AsyncImage(store.logoUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                }
                            }
                            Text(store.name, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                            if (store.isVerified) Icon(Icons.Default.Verified, "Loja verificada", tint = MaterialTheme.colorScheme.primary)
                        }
                        if (!store.description.isNullOrBlank()) Text(store.description, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (store.ratingCount > 0) Text(
                            "${store.ratingAvg} · ${store.ratingCount} avaliações", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text("Produtos", style = MaterialTheme.typography.titleMedium)
                    }
                }
                if (state.storeProducts.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                    Text("Esta loja ainda não tem produtos disponíveis.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                items(state.storeProducts, key = { it.id }) { product -> ProductCard(product, onClick = { onProduct(product.id) }) }
            }
        }
    }
}
