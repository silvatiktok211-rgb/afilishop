package com.afilishop.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.afilishop.app.BuildConfig
import com.afilishop.app.R
import com.afilishop.app.model.Category
import com.afilishop.app.ui.AfiliShopViewModel
import com.afilishop.app.ui.components.ProductCard

private val CATEGORY_ARTWORK_BY_SLUG = mapOf(
    "automotivo" to "/categories/automotivo.webp",
    "bebes" to "/categories/bebes-infantil.webp",
    "beleza-e-cuidados" to "/categories/beleza-cuidados.webp",
    "brinquedos" to "/categories/brinquedos.webp",
    "calcados" to "/categories/moda.webp",
    "casa-e-cozinha" to "/categories/casa-cozinha.webp",
    "casa-e-decoracao" to "/categories/casa-decoracao.webp",
    "eletronicos" to "/categories/eletronicos.webp",
    "esportes" to "/categories/esportes.webp",
    "ferramentas" to "/categories/ferramentas.webp",
    "games" to "/categories/games.webp",
    "informatica" to "/categories/informatica.webp",
    "livros" to "/categories/livros.webp",
    "malas-e-bolsas" to "/categories/moda.webp",
    "material-escolar" to "/categories/material-escolar.webp",
    "moda-bebes-e-infantil" to "/categories/bebes-infantil.webp",
    "moda-feminina" to "/categories/moda.webp",
    "moda-masculina" to "/categories/moda.webp",
    "ofertas-do-dia" to "/categories/promocoes-ofertas.webp",
    "outros" to "/categories/outros.webp",
    "perfumaria" to "/categories/beleza-cuidados.webp",
    "pet-shop" to "/categories/pet-shop.webp",
    "promocoes" to "/categories/promocoes-ofertas.webp",
    "saude" to "/categories/saude.webp",
    "smartphones" to "/categories/smartphones.webp",
    "video-gamer" to "/categories/games.webp",
)

@Composable
fun HomeScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onProduct: (String) -> Unit,
    onSearch: () -> Unit,
    onNotifications: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val screenWidth = LocalConfiguration.current.screenWidthDp
    val gridColumns = if (screenWidth >= 390) 3 else 2

    Scaffold(
        modifier = Modifier.padding(padding),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            HomeHeader(
                onSearch = onSearch,
                onNotifications = onNotifications,
            )
        },
    ) { inner ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(gridColumns),
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            contentPadding = PaddingValues(
                top = inner.calculateTopPadding() + 12.dp,
                bottom = 24.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                val firstBanner = state.home.banners.firstOrNull()
                PremiumHero(
                    imageUrl = firstBanner?.mediaUrl,
                    title = firstBanner?.title ?: "Afiliados Premium",
                    subtitle = firstBanner?.subtitle
                        ?: "Descubra os melhores produtos publicados pelos nossos criadores verificados.",
                )
            }

            if (state.home.categories.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.padding(top = 8.dp)) {
                        Text(
                            "Categorias",
                            fontSize = 18.sp,
                            lineHeight = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Spacer(Modifier.height(10.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                CategoryTile(
                                    name = "Todas",
                                    imageUrl = null,
                                    fallback = "A",
                                    onClick = viewModel::clearCategoryFilter,
                                )
                            }
                            items(state.home.categories.take(12), key = { it.id }) { category ->
                                CategoryTile(
                                    name = category.name,
                                    imageUrl = categoryArtworkUrl(category),
                                    fallback = category.icon ?: category.name.take(1),
                                    onClick = { viewModel.filterCategory(category.id) },
                                )
                            }
                        }
                    }
                }
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.padding(top = 6.dp, bottom = 2.dp)) {
                    Text(
                        "Ofertas para você",
                        fontSize = 18.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        "Produtos publicados pelos criadores da AfiliShop",
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            items(state.home.products, key = { it.id }) { product ->
                ProductCard(
                    product = product,
                    compact = true,
                    onClick = { onProduct(product.id) },
                    favorite = product.id in state.favoriteIds,
                    onFavorite = if (state.user != null) {
                        { viewModel.toggleFavorite(product.id) }
                    } else null,
                    onBuy = {
                        val href = product.originalAffiliateUrl ?: product.affiliateUrl
                        if (href.isNullOrBlank()) {
                            onProduct(product.id)
                        } else {
                            viewModel.recordProductClick(product.id)
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(href)))
                            }.onFailure {
                                onProduct(product.id)
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun HomeHeader(
    onSearch: () -> Unit,
    onNotifications: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
        shadowElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Image(
                painter = painterResource(R.mipmap.ic_launcher),
                contentDescription = "AfiliShop",
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape),
            )

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clickable(onClick = onSearch),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondary,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Buscar produtos, categorias ou usuários...",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }

            IconButton(
                onClick = onNotifications,
                modifier = Modifier.size(38.dp),
            ) {
                Icon(
                    Icons.Default.Notifications,
                    contentDescription = "Notificações",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(21.dp),
                )
            }
        }
    }
}

@Composable
private fun CategoryTile(
    name: String,
    imageUrl: String?,
    fallback: String,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.size(width = 68.dp, height = 88.dp),
    ) {
        Card(
            onClick = onClick,
            modifier = Modifier.size(58.dp),
            shape = CircleShape,
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(5.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (!imageUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = imageUrl,
                        contentDescription = name,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (name == "Todas") {
                            Icon(
                                Icons.Default.LocalOffer,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp),
                            )
                        } else {
                            Text(
                                fallback.take(2),
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp,
                            )
                        }
                    }
                }
            }
        }
        Text(
            text = name,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 5.dp),
        )
    }
}

private fun categoryArtworkUrl(category: Category): String? {
    val configured = category.slug?.let { CATEGORY_ARTWORK_BY_SLUG[it] }
    val raw = configured ?: category.icon ?: return null
    return when {
        raw.startsWith("http://") || raw.startsWith("https://") -> raw
        raw.startsWith("/") -> BuildConfig.API_BASE_URL.trimEnd('/') + raw
        else -> null
    }
}

@Composable
private fun PremiumHero(
    imageUrl: String?,
    title: String,
    subtitle: String?,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
    ) {
        Box(Modifier.fillMaxSize()) {
            if (!imageUrl.isNullOrBlank()) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    Color(0xFFFF7A1A),
                                    Color(0xFFFF6A00),
                                    Color(0xFFFF9A3D),
                                ),
                            ),
                        ),
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.24f),
                                Color.Black.copy(alpha = 0.78f),
                            ),
                        ),
                    ),
            )

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(18.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.16f),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    ) {
                        Icon(
                            Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = Color(0xFFFDE68A),
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            "VITRINE DOS AFILIADOS",
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.6.sp,
                            modifier = Modifier.padding(start = 5.dp),
                        )
                    }
                }

                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 24.sp,
                    lineHeight = 25.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 8.dp),
                )

                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = Color.White.copy(alpha = 0.90f),
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 5.dp),
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = Color.White,
                    modifier = Modifier.padding(top = 10.dp),
                ) {
                    Text(
                        "Ver mais",
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 15.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}
