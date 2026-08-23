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
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.afilishop.app.BuildConfig
import com.afilishop.app.R
import com.afilishop.app.data.NativeHomeRepository
import com.afilishop.app.data.NativeHomeSnapshot
import com.afilishop.app.data.PremiumHomeProduct
import com.afilishop.app.model.Banner
import com.afilishop.app.model.Category
import com.afilishop.app.model.SocialVideo
import com.afilishop.app.ui.AfiliShopViewModel
import com.afilishop.app.ui.components.ProductCard
import java.text.NumberFormat
import java.util.Locale
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

private val PARITY_CATEGORY_ARTWORK = mapOf(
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
fun NativeHomeParityScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onProduct: (String) -> Unit,
    onSearch: () -> Unit,
    onNotifications: () -> Unit,
) {
    val appState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val repository = remember { NativeHomeRepository() }
    var snapshot by remember { mutableStateOf<NativeHomeSnapshot?>(null) }
    var loadingRemote by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        snapshot = repository.load()
        loadingRemote = false
    }

    val home = snapshot
    val products = home?.products?.takeIf { it.isNotEmpty() } ?: appState.home.products
    val categories = home?.categories?.takeIf { it.isNotEmpty() } ?: appState.home.categories
    val banners = home?.banners?.takeIf { it.isNotEmpty() } ?: appState.home.banners
    val screenWidth = LocalConfiguration.current.screenWidthDp
    val gridColumns = if (screenWidth >= 390) 3 else 2

    val alert = home?.contentSettings?.get("system_alert") as? JsonObject
    val alertEnabled = alert?.get("enabled")?.jsonPrimitive?.booleanOrNull == true
    val alertMessage = alert?.get("message")?.jsonPrimitive?.contentOrNull
    val alertType = alert?.get("type")?.jsonPrimitive?.contentOrNull

    val siteLogo = home?.siteSettings?.get("site_logo") as? JsonObject
    val siteLogoType = siteLogo?.get("type")?.jsonPrimitive?.contentOrNull
    val siteLogoUrl = if (siteLogoType == "image") {
        siteLogo?.get("content")?.jsonPrimitive?.contentOrNull
    } else {
        null
    }

    val whatsapp = home?.siteSettings?.get("whatsapp_config") as? JsonObject
    val whatsappEnabled = whatsapp?.get("enabled")?.jsonPrimitive?.booleanOrNull != false
    val whatsappNumber = whatsapp?.get("number")?.jsonPrimitive?.contentOrNull
        ?.filter(Char::isDigit)
        .orEmpty()

    Scaffold(
        modifier = Modifier.padding(padding),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            ParityHeader(
                logoUrl = siteLogoUrl,
                loading = loadingRemote,
                onSearch = onSearch,
                onNotifications = onNotifications,
            )
        },
    ) { inner ->
        Box(Modifier.fillMaxSize()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(gridColumns),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                contentPadding = PaddingValues(
                    top = inner.calculateTopPadding() + 12.dp,
                    bottom = 28.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (alertEnabled && !alertMessage.isNullOrBlank()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        SystemAlertCard(alertMessage, alertType)
                    }
                }

                item(span = { GridItemSpan(maxLineSpan) }) {
                    HeroCarousel(banners)
                }

                if (categories.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        CategoryStrip(
                            categories = categories,
                            onAll = viewModel::clearCategoryFilter,
                            onCategory = viewModel::filterCategory,
                        )
                    }
                }

                if (!home?.premiumProducts.isNullOrEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        PremiumProductsRow(
                            products = home!!.premiumProducts,
                            onOpen = { product ->
                                val link = product.originalAffiliateUrl ?: product.affiliateLink
                                if (!link.isNullOrBlank()) {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
                                    }
                                }
                            },
                        )
                    }
                }

                if (!home?.premiumVideos.isNullOrEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        PremiumVideosRow(home!!.premiumVideos)
                    }
                }

                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.padding(top = 8.dp, bottom = 2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Icon(
                                Icons.Default.LocalOffer,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(19.dp),
                            )
                            Text(
                                "Ofertas para você",
                                fontSize = 18.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                        Text(
                            if (snapshot != null) {
                                "${products.size} produtos disponíveis na AfiliShop"
                            } else {
                                "Carregando o catálogo da AfiliShop…"
                            },
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }

                items(products, key = { it.id }) { product ->
                    ProductCard(
                        product = product,
                        compact = true,
                        onClick = { onProduct(product.id) },
                        favorite = product.id in appState.favoriteIds,
                        onFavorite = if (appState.user != null) {
                            { viewModel.toggleFavorite(product.id) }
                        } else {
                            null
                        },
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

            if (whatsappEnabled && whatsappNumber.isNotBlank()) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp, bottom = 18.dp)
                        .size(54.dp)
                        .clickable {
                            val url = "https://wa.me/$whatsappNumber?text=" +
                                Uri.encode("Olá! Vim pelo AfiliShop.")
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                        },
                    shape = CircleShape,
                    color = Color(0xFF25D366),
                    shadowElevation = 8.dp,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Chat,
                            contentDescription = "WhatsApp",
                            tint = Color.White,
                            modifier = Modifier.size(27.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ParityHeader(
    logoUrl: String?,
    loading: Boolean,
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
            if (!logoUrl.isNullOrBlank()) {
                AsyncImage(
                    model = logoUrl,
                    contentDescription = "AfiliShop",
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Image(
                    painter = painterResource(R.mipmap.ic_launcher),
                    contentDescription = "AfiliShop",
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape),
                )
            }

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
                        "Buscar produtos, categorias ou usuários...",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }

            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                )
            }

            IconButton(onClick = onNotifications, modifier = Modifier.size(38.dp)) {
                Icon(
                    Icons.Default.Notifications,
                    contentDescription = "Notificações",
                    modifier = Modifier.size(21.dp),
                )
            }
        }
    }
}

@Composable
private fun SystemAlertCard(message: String, type: String?) {
    val destructive = type == "destructive"
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = if (destructive) {
            MaterialTheme.colorScheme.error.copy(alpha = 0.08f)
        } else {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.07f)
        },
    ) {
        Text(
            message,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun HeroCarousel(banners: List<Banner>) {
    val width = LocalConfiguration.current.screenWidthDp - 24
    val slides = if (banners.isEmpty()) listOf<Banner?>(null) else banners.map { it }

    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        contentPadding = PaddingValues(end = 4.dp),
    ) {
        items(slides) { banner ->
            PremiumHeroCard(
                banner = banner,
                modifier = Modifier.width(width.dp),
            )
        }
    }
}

@Composable
private fun PremiumHeroCard(banner: Banner?, modifier: Modifier = Modifier) {
    val title = banner?.title ?: "Afiliados Premium"
    val subtitle = banner?.subtitle
        ?: "Descubra os melhores produtos publicados pelos nossos criadores verificados."

    Card(
        modifier = modifier.height(220.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
    ) {
        Box(Modifier.fillMaxSize()) {
            if (!banner?.mediaUrl.isNullOrBlank() && banner?.type != "video") {
                AsyncImage(
                    model = banner?.mediaUrl,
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
                    title,
                    color = Color.White,
                    fontSize = 24.sp,
                    lineHeight = 25.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 8.dp),
                )

                Text(
                    subtitle,
                    color = Color.White.copy(alpha = 0.90f),
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 5.dp),
                )
            }
        }
    }
}

@Composable
private fun CategoryStrip(
    categories: List<Category>,
    onAll: () -> Unit,
    onCategory: (String) -> Unit,
) {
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
                CategoryCircle("Todas", null, "A", onAll)
            }
            items(categories, key = { it.id }) { category ->
                CategoryCircle(
                    name = category.name,
                    imageUrl = categoryArtworkUrl(category),
                    fallback = category.icon ?: category.name.take(1),
                    onClick = { onCategory(category.id) },
                )
            }
        }
    }
}

@Composable
private fun CategoryCircle(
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
        Text(
            name,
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
    val configured = category.slug?.let { PARITY_CATEGORY_ARTWORK[it] }
    val raw = configured ?: category.icon ?: return null
    return when {
        raw.startsWith("http://") || raw.startsWith("https://") -> raw
        raw.startsWith("/") -> BuildConfig.API_BASE_URL.trimEnd('/') + raw
        else -> null
    }
}

@Composable
private fun PremiumProductsRow(
    products: List<PremiumHomeProduct>,
    onOpen: (PremiumHomeProduct) -> Unit,
) {
    val currency = remember { NumberFormat.getCurrencyInstance(Locale("pt", "BR")) }
    Column(Modifier.padding(top = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = Color(0xFFE0A100),
                modifier = Modifier.size(20.dp),
            )
            Column(Modifier.padding(start = 6.dp)) {
                Text("Produtos Premium", fontWeight = FontWeight.Black, fontSize = 17.sp)
                Text(
                    "Produtos publicados por afiliados VIP",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(products, key = { it.id }) { product ->
                Card(
                    modifier = Modifier
                        .width(168.dp)
                        .clickable { onOpen(product) },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(156.dp)
                            .background(Color.White),
                    ) {
                        AsyncImage(
                            model = product.thumbnail,
                            contentDescription = product.title,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(10.dp),
                            contentScale = ContentScale.Fit,
                        )
                        Surface(
                            modifier = Modifier.padding(7.dp),
                            shape = CircleShape,
                            color = Color(0xFFFFF1B8),
                        ) {
                            Text(
                                "VIP",
                                color = Color(0xFF7A5500),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                        }
                    }
                    Column(Modifier.padding(10.dp)) {
                        Text(
                            product.title,
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            minLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            product.currentPrice?.let(currency::format) ?: "Consultar preço",
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                        if ((product.originalPrice ?: 0.0) > (product.currentPrice ?: 0.0)) {
                            Text(
                                currency.format(product.originalPrice),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp,
                                textDecoration = TextDecoration.LineThrough,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PremiumVideosRow(videos: List<SocialVideo>) {
    Column(Modifier.padding(top = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Default.PlayArrow,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(21.dp),
            )
            Column(Modifier.padding(start = 6.dp)) {
                Text("Vídeos dos Premium", fontWeight = FontWeight.Black, fontSize = 17.sp)
                Text(
                    "Os melhores achados dos afiliados VIP",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(videos, key = { it.id }) { video ->
                Card(
                    modifier = Modifier
                        .width(130.dp)
                        .height(202.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF171717)),
                ) {
                    Box(Modifier.fillMaxSize()) {
                        val cover = video.productImage ?: video.thumbnailUrl
                        if (!cover.isNullOrBlank()) {
                            AsyncImage(
                                model = cover,
                                contentDescription = video.caption,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                            )
                        }
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)),
                                    ),
                                ),
                        )
                        Surface(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(42.dp),
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.90f),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.PlayArrow,
                                    contentDescription = "Vídeo",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(25.dp),
                                )
                            }
                        }
                        Text(
                            "${video.likesCount ?: 0} curtidas",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(9.dp),
                        )
                    }
                }
            }
        }
    }
}
