package com.afilishop.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.FavoriteBorder
import com.afilishop.app.ui.components.AfiliCard as Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.afilishop.app.data.FavoriteProductsRepository
import com.afilishop.app.data.backendFailureMessage
import kotlinx.coroutines.CancellationException
import com.afilishop.app.model.Product
import com.afilishop.app.model.SocialVideo
import com.afilishop.app.ui.AfiliShopViewModel
import com.afilishop.app.ui.components.ProductCard

private const val PRODUCTS_TAB = 0
private const val VIDEOS_TAB = 1

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onBack: () -> Unit,
    onProduct: (String) -> Unit,
    onVideo: (String, String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val repository = remember(viewModel) { FavoriteProductsRepository(viewModel::loadFavoriteProducts) }
    val userId = state.user?.id
    val cachedProducts = remember(userId) { FavoriteProductsRepository.cached(userId) }
    var products by remember(userId) { mutableStateOf(cachedProducts) }
    var productsLoading by remember(userId) {
        mutableStateOf(cachedProducts.isEmpty() && userId != null)
    }
    var selectedTab by rememberSaveable { mutableIntStateOf(PRODUCTS_TAB) }
    var productsError by remember(userId) { mutableStateOf<String?>(null) }
    var retryProducts by remember { mutableIntStateOf(0) }

    LaunchedEffect(userId, retryProducts) {
        productsError = null
        if (userId != null) {
            val cached = FavoriteProductsRepository.cached(userId)
            if (cached.isNotEmpty()) {
                products = cached
                productsLoading = false
            } else {
                val localFavorites = state.home.products.filter { product ->
                    state.favoriteIds.contains(product.id)
                }
                if (localFavorites.isNotEmpty()) {
                    products = localFavorites
                    productsLoading = false
                }
            }

            // Refresh in the background while cached/local content remains usable.
            viewModel.loadFavorites()
            viewModel.loadSavedVideos()
            try {
                products = repository.load(userId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                productsError = backendFailureMessage(error, "favoritos")
            }
        } else {
            products = emptyList()
        }
        productsLoading = false
    }

    val selectedCount = if (selectedTab == PRODUCTS_TAB) products.size else state.savedVideos.size
    val selectedLabel = when {
        selectedTab == PRODUCTS_TAB && selectedCount == 1 -> "produto salvo"
        selectedTab == PRODUCTS_TAB -> "produtos salvos"
        selectedCount == 1 -> "vídeo salvo"
        else -> "vídeos salvos"
    }
    val selectedLoading = if (selectedTab == PRODUCTS_TAB) {
        productsLoading
    } else {
        state.isSavedVideosLoading
    }

    Scaffold(
        modifier = Modifier.padding(padding),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Favoritos e salvos", fontWeight = FontWeight.Bold)
                        if (!selectedLoading && selectedCount > 0) {
                            Text(
                                "${selectedCount} ${selectedLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, "Voltar")
                    }
                },
            )
        },
    ) { inner ->
        Column(
            modifier = Modifier.fillMaxSize().padding(inner),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilterChip(
                    selected = selectedTab == PRODUCTS_TAB,
                    onClick = { selectedTab = PRODUCTS_TAB },
                    label = { Text("Produtos (${products.size})") },
                )
                FilterChip(
                    selected = selectedTab == VIDEOS_TAB,
                    onClick = { selectedTab = VIDEOS_TAB },
                    label = { Text("Vídeos (${state.savedVideos.size})") },
                )
            }

            if (selectedTab == VIDEOS_TAB && state.user != null) {
                val message = state.videoActionMessage ?: state.savedVideosError
                if (message != null) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        Text(message, color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = {
                            viewModel.clearVideoActionMessage()
                            viewModel.loadSavedVideos()
                        }) { Text("Tentar novamente") }
                    }
                }
            }

            if (selectedTab == PRODUCTS_TAB && productsError != null) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    Text(productsError.orEmpty(), color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { retryProducts++ }) { Text("Tentar novamente") }
                }
            }

            when {
                state.user == null -> FavoritesEmpty(
                    modifier = Modifier.fillMaxSize(),
                    icon = if (selectedTab == VIDEOS_TAB) Icons.Default.Bookmark else Icons.Default.FavoriteBorder,
                    title = "Entre para ver seus itens salvos",
                    subtitle = "Produtos e vídeos ficam vinculados à sua conta AfiliShop.",
                )

                selectedTab == PRODUCTS_TAB && products.isEmpty() && productsLoading -> FavoritesEmpty(
                    modifier = Modifier.fillMaxSize(),
                    icon = Icons.Default.FavoriteBorder,
                    title = "Atualizando seus favoritos…",
                    subtitle = "A tela continua disponível enquanto sincronizamos seus produtos.",
                )

                selectedTab == VIDEOS_TAB && state.savedVideos.isEmpty() && state.isSavedVideosLoading -> FavoritesEmpty(
                    modifier = Modifier.fillMaxSize(),
                    icon = Icons.Default.Bookmark,
                    title = "Atualizando seus vídeos salvos…",
                    subtitle = "Você pode continuar usando a tela enquanto a lista sincroniza.",
                )

                selectedTab == PRODUCTS_TAB && products.isEmpty() && productsError != null -> Unit

                selectedTab == PRODUCTS_TAB && products.isEmpty() -> FavoritesEmpty(
                    modifier = Modifier.fillMaxSize(),
                    icon = Icons.Default.FavoriteBorder,
                    title = "Nenhum produto favorito",
                    subtitle = "Toque no coração de um produto para encontrá-lo aqui depois.",
                )

                selectedTab == VIDEOS_TAB && state.savedVideos.isEmpty() && state.savedVideosError != null -> Unit

                selectedTab == VIDEOS_TAB && state.savedVideos.isEmpty() -> FavoritesEmpty(
                    modifier = Modifier.fillMaxSize(),
                    icon = Icons.Default.Bookmark,
                    title = "Nenhum vídeo salvo",
                    subtitle = "Toque no marcador de um vídeo para encontrá-lo aqui depois.",
                )

                selectedTab == PRODUCTS_TAB -> ProductFavoritesGrid(
                    products = products,
                    onProduct = onProduct,
                    onRemove = { product ->
                        viewModel.toggleFavorite(product.id)
                        products = products.filterNot { it.id == product.id }
                    },
                )

                else -> SavedVideosGrid(
                    videos = state.savedVideos,
                    onVideo = onVideo,
                    onRemove = { viewModel.toggleVideoSave(it) },
                )
            }
        }
    }
}

@Composable
private fun ProductFavoritesGrid(
    products: List<Product>,
    onProduct: (String) -> Unit,
    onRemove: (Product) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(165.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(products, key = { it.id }) { product ->
            ProductCard(
                product = product,
                onClick = { onProduct(product.id) },
                favorite = true,
                onFavorite = { onRemove(product) },
                onBuy = { onProduct(product.id) },
            )
        }
    }
}

@Composable
private fun SavedVideosGrid(
    videos: List<SocialVideo>,
    onVideo: (String, String) -> Unit,
    onRemove: (String) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(165.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(videos, key = { it.id }) { video ->
            Card(
                onClick = { video.userId?.let { onVideo(it, video.id) } },
            ) {
                Column {
                    AsyncImage(
                        model = video.thumbnailUrl ?: video.videoUrl,
                        contentDescription = "Abrir vídeo salvo",
                        modifier = Modifier.fillMaxWidth().height(210.dp),
                        contentScale = ContentScale.Crop,
                    )
                    Text(
                        video.caption?.takeIf(String::isNotBlank) ?: "Vídeo salvo",
                        modifier = Modifier.padding(start = 12.dp, top = 10.dp, end = 12.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${video.likesCount ?: 0} curtidas • ${video.savesCount ?: 0} salvos",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(
                        onClick = { onRemove(video.id) },
                        enabled = video.id.isNotBlank(),
                        modifier = Modifier.padding(horizontal = 4.dp),
                    ) {
                        Icon(Icons.Default.Bookmark, null)
                        Text("Remover dos salvos", modifier = Modifier.padding(start = 6.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun FavoritesEmpty(
    modifier: Modifier,
    icon: ImageVector,
    title: String,
    subtitle: String,
) {
    Box(modifier = modifier, contentAlignment = Alignment.TopCenter) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 28.dp, vertical = 64.dp),
        ) {
            Icon(
                icon,
                null,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
            )
            Text(title, fontWeight = FontWeight.Bold)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}


