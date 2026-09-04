package com.afilishop.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.view.LayoutInflater
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.afilishop.app.BuildConfig
import com.afilishop.app.R
import com.afilishop.app.model.Banner
import com.afilishop.app.model.Category
import com.afilishop.app.model.Product
import com.afilishop.app.model.SocialVideo
import com.afilishop.app.model.SponsoredCampaign
import com.afilishop.app.ui.AfiliShopViewModel
import com.afilishop.app.ui.components.ProductCard
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

private const val BRAND_LOGO_PATH =
    "/__l5e/assets-v1/b06324b1-2b94-482a-a63a-6c1ece841fae/afilishop-light.png"

private val AppleRevealEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onProduct: (String) -> Unit,
    onExplore: () -> Unit,
    onVideos: () -> Unit,
    onVip: () -> Unit,
    onAccount: () -> Unit,
    onNotifications: () -> Unit,
    onCommunity: () -> Unit,
    onToggleTheme: () -> Unit,
    onAdvertise: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var searchText by rememberSaveable { mutableStateOf("") }
    var entered by remember { mutableStateOf(false) }
    val reveal by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(700, easing = AppleRevealEase),
        label = "home-apple-reveal",
    )
    LaunchedEffect(Unit) { entered = true }
    val presentation = state.home.presentation
    val logoUrl = presentation.logoUrl
        ?.let(::resolvedSiteUrl)
        ?: siteUrl(BRAND_LOGO_PATH)
    val searching = searchText.isNotBlank()
    val premiumProducts = remember(searching, state.home.premiumProducts, state.home.products) {
        if (searching) {
            emptyList()
        } else {
            state.home.premiumProducts.ifEmpty {
                state.home.products.filter { (it.priorityTier ?: 0) > 0 }
            }
        }
    }
    val premiumIds = remember(premiumProducts) {
        premiumProducts.mapTo(mutableSetOf()) { it.id }
    }
    val catalogProducts = remember(state.home.products, premiumIds) {
        state.home.products.filterNot { it.id in premiumIds }
    }
    val hasContent = state.home.products.isNotEmpty() ||
        premiumProducts.isNotEmpty() ||
        state.home.categories.isNotEmpty() ||
        state.home.banners.isNotEmpty()
    val unreadNotifications = state.notifications.count { !it.isRead }

    val buyProduct: (Product) -> Unit = { product ->
        val href = product.affiliateUrl ?: product.originalAffiliateUrl
        if (href.isNullOrBlank()) {
            onProduct(product.id)
        } else {
            viewModel.recordProductClick(product.id)
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(href)))
            }.onFailure { onProduct(product.id) }
        }
    }

    Scaffold(
        modifier = Modifier.padding(padding),
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
                shadowElevation = 2.dp,
            ) {
                Column {
                    TopAppBar(
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AsyncImage(
                                    model = logoUrl,
                                    contentDescription = "Logo AfiliShop",
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .graphicsLayer {
                                            scaleX = 0.92f + (reveal * 0.08f)
                                            scaleY = 0.92f + (reveal * 0.08f)
                                            shadowElevation = reveal * 12f
                                        },
                                    contentScale = ContentScale.Crop,
                                )
                                Text(
                                    presentation.brandName.uppercase(Locale("pt", "BR")),
                                    modifier = Modifier.padding(start = 8.dp),
                                    fontWeight = FontWeight.Black,
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                        },
                        actions = {
                            if (state.isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier
                                        .padding(horizontal = 8.dp)
                                        .size(18.dp),
                                    strokeWidth = 2.dp,
                                )
                            }
                            IconButton(onClick = onToggleTheme) {
                                Icon(Icons.Default.DarkMode, "Alternar tema")
                            }
                            IconButton(onClick = onNotifications) {
                                BadgedBox(
                                    badge = {
                                        if (unreadNotifications > 0) {
                                            Badge {
                                                Text(if (unreadNotifications > 99) "99+" else unreadNotifications.toString())
                                            }
                                        }
                                    },
                                ) {
                                    Icon(Icons.Default.NotificationsNone, "Notificações")
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Color.Transparent,
                        ),
                    )
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 22.dp, end = 22.dp, bottom = 8.dp)
                            .height(48.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                        ),
                    ) {
                        BasicTextField(
                            value = searchText,
                            onValueChange = { searchText = it },
                            modifier = Modifier.fillMaxSize(),
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    if (searchText.isBlank()) viewModel.refresh() else viewModel.search(searchText)
                                },
                            ),
                            decorationBox = { innerTextField ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(start = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier.weight(1f),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        if (searchText.isBlank()) {
                                            Text(
                                                "Buscar produtos...",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        innerTextField()
                                    }
                                    IconButton(
                                        onClick = {
                                            if (searchText.isBlank()) viewModel.refresh() else viewModel.search(searchText)
                                        },
                                    ) {
                                        Icon(
                                            Icons.Default.Search,
                                            "Buscar",
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            },
                        )
                    }
                }
            }
        },
    ) { inner ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(156.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp)
                .graphicsLayer {
                    alpha = reveal
                    translationY = (30.dp.toPx()) * (1f - reveal)
                },
            contentPadding = PaddingValues(
                top = inner.calculateTopPadding() + 10.dp,
                bottom = 28.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.isLoading && !hasContent) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    LoadingHome()
                }
            } else {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    if (state.home.banners.isNotEmpty()) {
                        BannerCarousel(
                            banners = state.home.banners,
                            onProduct = onProduct,
                        )
                    } else {
                        WelcomeHero(
                            title = presentation.welcomeTitle,
                            subtitle = presentation.welcomeSubtitle,
                        )
                    }
                }

                if (
                    presentation.systemAlertEnabled &&
                    !presentation.systemAlertMessage.isNullOrBlank()
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        SystemAlertCard(
                            title = presentation.systemAlertTitle,
                            message = presentation.systemAlertMessage.orEmpty(),
                        )
                    }
                }

                if (state.home.categories.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        CategoriesRail(
                            categories = state.home.categories,
                            onCategory = viewModel::filterCategory,
                            onAll = {
                                viewModel.clearCategoryFilter()
                                onExplore()
                            },
                        )
                    }
                }

                item(span = { GridItemSpan(maxLineSpan) }) {
                    ShortcutGrid(
                        onExplore = onExplore,
                        onCommunity = onCommunity,
                        onVip = onVip,
                    )
                }

                if (!searching) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        PremiumProductRail(
                            title = "Produtos Premium",
                            subtitle = "Produtos publicados por afiliados VIP",
                            products = premiumProducts,
                            campaigns = state.sponsoredRotation,
                            rotationSeconds = state.sponsoredSettings.rotationSeconds,
                            favoriteIds = state.favoriteIds,
                            canFavorite = state.user != null,
                            onProduct = onProduct,
                            onFavorite = viewModel::toggleFavorite,
                            onBuy = buyProduct,
                            onSeeAll = onVip,
                            onAdvertise = onAdvertise,
                            onSponsoredVisible = { campaign ->
                                viewModel.recordSponsoredEvent(campaign.id, "impression")
                            },
                            onSponsoredBuy = { campaign ->
                                viewModel.recordSponsoredEvent(campaign.id, "click")
                                val sponsored = campaign.product
                                if (sponsored != null) {
                                    buyProduct(
                                        Product(
                                            id = sponsored.id,
                                            title = sponsored.title,
                                            price = sponsored.price,
                                            imageUrl = sponsored.imageUrl,
                                            affiliateUrl = sponsored.affiliateUrl,
                                            originalAffiliateUrl = sponsored.originalAffiliateUrl,
                                            discountPercentage = sponsored.discountPercentage,
                                            source = sponsored.source,
                                        ),
                                    )
                                }
                            },
                        )
                    }
                }

                if (state.videos.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        PremiumVideosRail(
                            videos = state.videos.take(10),
                            onSeeAll = onVideos,
                        )
                    }
                }

                if (state.user == null) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        LoggedOutWelcome(onAccount)
                    }
                }

                item(span = { GridItemSpan(maxLineSpan) }) {
                    SectionTitle(
                        title = "Para você",
                        subtitle = "Ofertas e achados publicados na AfiliShop",
                    )
                }

                if (catalogProducts.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        EmptyHome(onRetry = viewModel::refresh)
                    }
                } else {
                    items(catalogProducts, key = { "catalog-" + it.id }) { product ->
                        ProductCard(
                            product = product,
                            onClick = { onProduct(product.id) },
                            favorite = product.id in state.favoriteIds,
                            onFavorite = if (state.user != null) {
                                { viewModel.toggleFavorite(product.id) }
                            } else null,
                            onBuy = { buyProduct(product) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoriesRail(
    categories: List<Category>,
    onCategory: (String) -> Unit,
    onAll: () -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                "Categorias",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Black,
                modifier = Modifier.weight(1f),
            )
            Text(
                "Ver todas",
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.clickable(onClick = onAll),
            )
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(top = 10.dp, bottom = 2.dp),
        ) {
            items(categories, key = { it.id }) { category ->
                CategoryTile(
                    name = category.name,
                    imageUrl = categoryArtworkUrl(category),
                    fallback = category.icon ?: category.name.take(1),
                    onClick = { onCategory(category.id) },
                )
            }
            item {
                CategoryTile(
                    name = "Ver mais",
                    imageUrl = null,
                    fallback = "•••",
                    onClick = onAll,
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
        modifier = Modifier.width(68.dp),
    ) {
        Surface(
            onClick = onClick,
            modifier = Modifier.size(58.dp),
            shape = CircleShape,
            color = Color.White,
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
            ),
            shadowElevation = 1.dp,
        ) {
            Box(
                modifier = Modifier.padding(4.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (!imageUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = imageUrl,
                        contentDescription = name,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                    )
                } else if (name == "Ver mais") {
                    Icon(
                        Icons.Default.MoreHoriz,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                } else {
                    Text(
                        fallback.take(2),
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Black,
                    )
                }
            }
        }
        Text(
            text = name,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 5.dp),
        )
    }
}

@Composable
private fun ShortcutGrid(
    onExplore: () -> Unit,
    onCommunity: () -> Unit,
    onVip: () -> Unit,
) {
    val shortcuts = listOf(
        Shortcut("Mais vendidos", "pelos Premium", Icons.Default.LocalFireDepartment, Color(0xFFFF6A00), onExplore),
        Shortcut("Destaques da", "comunidade", Icons.Default.Star, Color(0xFFE8A800), onCommunity),
        Shortcut("Frete grátis", "em selecionados", Icons.Default.LocalShipping, Color(0xFF14A06F), onExplore),
        Shortcut("Afiliados", "Verificados", Icons.Default.Shield, Color(0xFF7257D5), onVip),
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        shortcuts.chunked(2).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { shortcut ->
                    Card(
                        onClick = shortcut.onClick,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                color = shortcut.tint.copy(alpha = 0.13f),
                                shape = RoundedCornerShape(13.dp),
                            ) {
                                Icon(
                                    shortcut.icon,
                                    null,
                                    tint = shortcut.tint,
                                    modifier = Modifier.padding(9.dp),
                                )
                            }
                            Column(Modifier.padding(start = 8.dp)) {
                                Text(
                                    shortcut.title,
                                    fontWeight = FontWeight.Black,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                )
                                Text(
                                    shortcut.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PremiumProductRail(
    title: String,
    subtitle: String,
    products: List<Product>,
    campaigns: List<SponsoredCampaign>,
    rotationSeconds: Int,
    favoriteIds: Set<String>,
    canFavorite: Boolean,
    onProduct: (String) -> Unit,
    onFavorite: (String) -> Unit,
    onBuy: (Product) -> Unit,
    onSeeAll: () -> Unit,
    onAdvertise: () -> Unit,
    onSponsoredVisible: (SponsoredCampaign) -> Unit,
    onSponsoredBuy: (SponsoredCampaign) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.WorkspacePremium,
                        null,
                        tint = Color(0xFFE8A800),
                        modifier = Modifier.size(21.dp),
                    )
                    Text(
                        title,
                        fontWeight = FontWeight.Black,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    border = BorderStroke(1.dp, Color(0xFFE8A800)),
                    color = Color.Transparent,
                    modifier = Modifier.clickable(onClick = onAdvertise),
                ) {
                    Text(
                        "Anuncie aqui",
                        color = Color(0xFFE8A800),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    )
                }
                Text(
                    "Ver todos",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(top = 5.dp).clickable(onClick = onSeeAll),
                )
            }
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(top = 10.dp, bottom = 2.dp),
        ) {
            item(key = "sponsored-slot") {
                SponsoredSlot(
                    campaigns = campaigns,
                    rotationSeconds = rotationSeconds,
                    onVisible = onSponsoredVisible,
                    onBuy = onSponsoredBuy,
                    onAdvertise = onAdvertise,
                )
            }
            items(products, key = { "premium-" + it.id }) { product ->
                ProductCard(
                    product = product,
                    modifier = Modifier.width(168.dp),
                    onClick = { onProduct(product.id) },
                    favorite = product.id in favoriteIds,
                    onFavorite = if (canFavorite) ({ onFavorite(product.id) }) else null,
                    onBuy = { onBuy(product) },
                    showCreator = true,
                )
            }
        }
    }
}

@Composable
private fun SponsoredSlot(
    campaigns: List<SponsoredCampaign>,
    rotationSeconds: Int,
    onVisible: (SponsoredCampaign) -> Unit,
    onBuy: (SponsoredCampaign) -> Unit,
    onAdvertise: () -> Unit,
) {
    if (campaigns.isEmpty()) {
        EmptySponsoredCard(onAdvertise)
        return
    }
    val identity = campaigns.joinToString("|") { it.id }
    androidx.compose.runtime.key(identity) {
        val interval = rotationSeconds.coerceIn(3, 60)
        val first = remember(identity, interval) {
            ((System.currentTimeMillis() / (interval * 1_000L)) % campaigns.size).toInt()
        }
        val pager = rememberPagerState(initialPage = first, pageCount = { campaigns.size })
        val lifecycleOwner = LocalLifecycleOwner.current
        var foreground by remember { mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, _ ->
                foreground = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
        LaunchedEffect(pager, foreground, campaigns.size, interval) {
            while (foreground && campaigns.size > 1) {
                delay(interval * 1_000L)
                pager.animateScrollToPage((pager.currentPage + 1) % campaigns.size)
            }
        }
        HorizontalPager(
            state = pager,
            modifier = Modifier.width(190.dp),
            pageSpacing = 4.dp,
        ) { page ->
            val campaign = campaigns[page]
            SponsoredProductCard(
                campaign = campaign,
                isCurrent = page == pager.currentPage && foreground,
                onVisible = onVisible,
                onBuy = { onBuy(campaign) },
            )
        }
    }
}

@Composable
private fun SponsoredProductCard(
    campaign: SponsoredCampaign,
    isCurrent: Boolean,
    onVisible: (SponsoredCampaign) -> Unit,
    onBuy: () -> Unit,
) {
    val product = campaign.product
    val rootView = LocalView.current
    var mostlyVisible by remember(campaign.id) { mutableStateOf(false) }
    LaunchedEffect(campaign.id, isCurrent, mostlyVisible) {
        if (isCurrent && mostlyVisible) onVisible(campaign)
    }
    Surface(
        modifier = Modifier
            .width(194.dp)
            .onGloballyPositioned { coordinates ->
                val bounds = coordinates.boundsInWindow()
                val visibleWidth = (minOf(bounds.right, rootView.width.toFloat()) - maxOf(bounds.left, 0f)).coerceAtLeast(0f)
                val visibleHeight = (minOf(bounds.bottom, rootView.height.toFloat()) - maxOf(bounds.top, 0f)).coerceAtLeast(0f)
                mostlyVisible = bounds.width > 0f && bounds.height > 0f &&
                    visibleWidth * visibleHeight >= bounds.width * bounds.height * 0.55f
            },
        shape = RoundedCornerShape(22.dp),
        color = Color(0xFF120D05),
        border = BorderStroke(3.dp, Brush.linearGradient(listOf(Color(0xFFFFF4B0), Color(0xFFFF9D00), Color(0xFFFFE36D), Color(0xFFFF8A00)))),
        shadowElevation = 15.dp,
    ) {
        Column(
            Modifier
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF2B1B05), Color(0xFF120D07), Color(0xFF070707)),
                    ),
                )
                .padding(8.dp),
        ) {
            Box {
                AsyncImage(
                    model = product?.imageUrl,
                    contentDescription = product?.title ?: "Produto patrocinado",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(176.dp).clip(RoundedCornerShape(16.dp)),
                )
                Surface(
                    color = Color(0xFF18130A),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Color(0xFFFFCA45)),
                    modifier = Modifier.padding(8.dp),
                ) {
                    Text(
                        "PATROCINADO",
                        color = Color(0xFFFFD45C),
                        fontWeight = FontWeight.Black,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                product?.discountPercentage?.takeIf { it > 0 }?.let { discount ->
                    Surface(
                        color = Color(0xFFFF5A4F),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                    ) {
                        Text(
                            "-${discount.toInt()}%",
                            color = Color.White,
                            fontWeight = FontWeight.Black,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            Surface(
                color = Color(0xFF17130B),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Color(0xFFFFC342)),
                modifier = Modifier.fillMaxWidth().padding(top = 7.dp),
            ) {
                Text(
                    "◆  DESTAQUE VIP",
                    color = Color(0xFFFFD054),
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Black,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            }
            Text(
                "✦ Espaço publicitário pago ✦",
                color = Color(0xFFFFC83D),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth().padding(top = 7.dp),
                textAlign = TextAlign.Center,
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(shape = CircleShape, color = Color(0xFFFFA000), modifier = Modifier.size(25.dp)) {
                    if (!product?.sellerAvatarUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = product?.sellerAvatarUrl,
                            contentDescription = product?.sellerName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                        )
                    } else {
                        Icon(Icons.Default.WorkspacePremium, null, tint = Color(0xFF211300), modifier = Modifier.padding(4.dp))
                    }
                }
                Text(
                    product?.sellerName ?: "Afiliado VIP",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.weight(1f).padding(start = 7.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                product?.title ?: "Produto indisponível",
                color = Color.White,
                modifier = Modifier.padding(top = 4.dp),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                product?.price?.let(::formatSponsoredPrice) ?: "Consulte",
                color = Color(0xFFFF7A1A),
                fontWeight = FontWeight.Black,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 5.dp),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 9.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0xFFFF8A00), Color(0xFFFF4D00))))
                    .clickable(enabled = product != null, onClick = onBuy)
                    .padding(vertical = 11.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("COMPRAR AGORA", color = Color.White, fontWeight = FontWeight.Black)
            }
        }
    }
}

@Composable
private fun EmptySponsoredCard(onAdvertise: () -> Unit) {
    Surface(
        modifier = Modifier.width(194.dp).height(368.dp).clickable(onClick = onAdvertise),
        shape = RoundedCornerShape(22.dp),
        color = Color(0xFF120D05),
        border = BorderStroke(3.dp, Brush.linearGradient(listOf(Color(0xFFFFF4B0), Color(0xFFFF9D00), Color(0xFFFFE36D), Color(0xFFFF8A00)))),
        shadowElevation = 15.dp,
    ) {
        Column(
            Modifier
                .background(Brush.verticalGradient(listOf(Color(0xFF352008), Color(0xFF130D06), Color.Black)))
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Surface(
                color = Color(0xFF171008),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, Color(0xFFFFD45C)),
            ) {
                Text(
                    "★ POSIÇÃO Nº 1",
                    color = Color(0xFFFFD45C),
                    fontWeight = FontWeight.Black,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
            Surface(
                shape = CircleShape,
                color = Color(0xFFFFA000).copy(alpha = 0.18f),
                border = BorderStroke(1.dp, Color(0xFFFFC342)),
                modifier = Modifier.padding(top = 18.dp).size(66.dp),
            ) {
                Icon(Icons.Default.WorkspacePremium, null, tint = Color(0xFFFFC342), modifier = Modifier.padding(15.dp))
            }
            Text(
                "SEU PRODUTO EM DESTAQUE",
                color = Color.White,
                fontWeight = FontWeight.Black,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 16.dp),
            )
            Text(
                "Apareça primeiro na vitrine dos afiliados VIP.",
                color = Color.White.copy(alpha = 0.76f),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 8.dp),
            )
            Text(
                "A partir de R$ 4,90",
                color = Color(0xFFFFC342),
                fontWeight = FontWeight.Black,
                modifier = Modifier.padding(top = 12.dp),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0xFFFFA000), Color(0xFFFF4D00))))
                    .clickable(onClick = onAdvertise)
                    .padding(vertical = 11.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("ANUNCIAR AGORA", color = Color.White, fontWeight = FontWeight.Black)
            }
            Text(
                "Espaço publicitário pago",
                color = Color.White.copy(alpha = 0.5f),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun PremiumVideosRail(
    videos: List<SocialVideo>,
    onSeeAll: () -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.PlayArrow,
                        null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        "Vídeos dos Premium",
                        fontWeight = FontWeight.Black,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
                Text(
                    "Os melhores achados dos afiliados VIP",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                "Ver todos",
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.clickable(onClick = onSeeAll),
            )
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(top = 10.dp, bottom = 2.dp),
        ) {
            items(videos, key = { it.id }) { video ->
                Card(
                    onClick = onSeeAll,
                    modifier = Modifier
                        .width(130.dp)
                        .aspectRatio(9f / 14f),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF151515)),
                ) {
                    Box(Modifier.fillMaxSize()) {
                        val preview = video.thumbnailUrl ?: video.productImage
                        if (!preview.isNullOrBlank()) {
                            AsyncImage(
                                model = preview,
                                contentDescription = video.caption ?: "Vídeo AfiliShop",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.Transparent,
                                            Color.Transparent,
                                            Color.Black.copy(alpha = 0.82f),
                                        ),
                                    ),
                                ),
                        )
                        Surface(
                            modifier = Modifier.align(Alignment.Center),
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.45f),
                        ) {
                            Icon(
                                Icons.Default.PlayArrow,
                                null,
                                tint = Color.White,
                                modifier = Modifier.padding(9.dp),
                            )
                        }
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(9.dp),
                        ) {
                            Text(
                                video.profile?.displayName ?: "Criador AfiliShop",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                            )
                            Text(
                                formatCount(video.viewsCount) + " visualizações",
                                color = Color.White.copy(alpha = 0.78f),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BannerCarousel(
    banners: List<Banner>,
    onProduct: (String) -> Unit,
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val carouselScope = rememberCoroutineScope()
    var bannerMuted by rememberSaveable { mutableStateOf(true) }
    val activeIndex = listState.firstVisibleItemIndex.coerceIn(0, banners.lastIndex.coerceAtLeast(0))

    LaunchedEffect(banners, activeIndex) {
        if (banners.size < 2) return@LaunchedEffect
        val activeBanner = banners.getOrNull(activeIndex) ?: return@LaunchedEffect
        if (!activeBanner.isVideo()) {
            delay(5_000)
            if (listState.firstVisibleItemIndex != activeIndex) return@LaunchedEffect
            val next = (activeIndex + 1) % banners.size
            listState.animateScrollToItem(next)
        }
    }

    Column {
        BoxWithConstraints {
            val cardWidth = maxWidth
            LazyRow(
                state = listState,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(banners, key = { _, item -> item.id }) { index, banner ->
                    Card(
                        onClick = {
                            val link = banner.linkUrl.orEmpty()
                            if (link.contains("/produto/")) {
                                onProduct(link.substringAfterLast("/"))
                            } else if (link.isNotBlank()) {
                                val absolute = if (link.startsWith("/")) siteUrl(link) else link
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(absolute)))
                                }
                            }
                        },
                        modifier = Modifier
                            .width(cardWidth)
                            .height(176.dp),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                        ),
                    ) {
                        Box(Modifier.fillMaxSize()) {
                            val media = banner.mediaUrl
                            if (!media.isNullOrBlank()) {
                                if (banner.isVideo()) {
                                    BannerVideo(
                                        url = media,
                                        isActive = index == listState.firstVisibleItemIndex,
                                        muted = bannerMuted,
                                        onToggleMuted = { bannerMuted = !bannerMuted },
                                        onEnded = {
                                            if (banners.size > 1 && index == listState.firstVisibleItemIndex) {
                                                carouselScope.launch {
                                                    listState.animateScrollToItem((index + 1) % banners.size)
                                                }
                                            }
                                        },
                                    )
                                } else {
                                    AsyncImage(
                                        model = media,
                                        contentDescription = banner.title ?: "Banner AfiliShop",
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop,
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                Color.Transparent,
                                                Color.Transparent,
                                                Color.Black.copy(alpha = 0.68f),
                                            ),
                                        ),
                                    ),
                            )
                            if (!banner.title.isNullOrBlank() || !banner.subtitle.isNullOrBlank()) {
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(15.dp),
                                ) {
                                    if (!banner.title.isNullOrBlank()) {
                                        Text(
                                            banner.title,
                                            color = Color.White,
                                            fontWeight = FontWeight.Black,
                                            style = MaterialTheme.typography.titleLarge,
                                        )
                                    }
                                    if (!banner.subtitle.isNullOrBlank()) {
                                        Text(
                                            banner.subtitle,
                                            color = Color.White.copy(alpha = 0.9f),
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 2,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (banners.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 7.dp),
                horizontalArrangement = Arrangement.Center,
            ) {
                banners.indices.forEach { index ->
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .width(if (index == listState.firstVisibleItemIndex) 22.dp else 6.dp)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(
                                if (index == listState.firstVisibleItemIndex) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outline
                                },
                            ),
                    )
                }
            }
        }
    }
}

@Composable
private fun BannerVideo(
    url: String,
    isActive: Boolean,
    muted: Boolean,
    onToggleMuted: () -> Unit,
    onEnded: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var appInForeground by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    var wasActive by remember(url) { mutableStateOf(false) }
    val currentOnEnded by rememberUpdatedState(onEnded)
    val player = remember(url) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(url))
            repeatMode = Player.REPEAT_MODE_OFF
            volume = if (muted) 0f else 1f
            playWhenReady = false
            prepare()
        }
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> appInForeground = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> appInForeground = false

                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(player, isActive, muted, appInForeground) {
        player.volume = if (muted) 0f else 1f
        if (isActive && !wasActive) player.seekTo(0)
        wasActive = isActive
        player.playWhenReady = isActive && appInForeground
        if (isActive && appInForeground) player.play() else player.pause()
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) currentOnEnded()
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(22.dp)),
    ) {
        AndroidView(
            factory = {
                (LayoutInflater.from(it).inflate(R.layout.view_banner_player, null) as PlayerView).apply {
                    this.player = player
                }
            },
            update = { it.player = player },
            modifier = Modifier.fillMaxSize(),
        )
        Surface(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
                .size(36.dp),
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.38f),
            contentColor = Color.White,
        ) {
            IconButton(onClick = onToggleMuted) {
                Icon(
                    imageVector = if (muted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                    contentDescription = if (muted) "Ativar som do banner" else "Silenciar banner",
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun LoggedOutWelcome(onAccount: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF151515)),
    ) {
        Box {
            Column(Modifier.padding(20.dp)) {
                Text(
                    "Bem-vindo à AfiliShop!",
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    "Crie sua conta para salvar favoritos, publicar vídeos e ganhar pontos.",
                    color = Color.White.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 5.dp),
                )
                Button(
                    onClick = onAccount,
                    shape = CircleShape,
                    modifier = Modifier.padding(top = 13.dp),
                ) {
                    Text("Entrar ou criar conta", fontWeight = FontWeight.Bold)
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(14.dp)
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
            )
        }
    }
}

@Composable
private fun SectionTitle(title: String, subtitle: String) {
    Column {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Black,
        )
        Text(
            subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LoadingHome() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 80.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
        Text(
            "Carregando a AfiliShop completa…",
            modifier = Modifier.padding(top = 14.dp),
            fontWeight = FontWeight.Bold,
        )
        Text(
            "Produtos, banners, categorias e vídeos",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun EmptyHome(onRetry: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
        ),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Default.Refresh, null)
            Text(
                "O conteúdo da AfiliShop não carregou.",
                fontWeight = FontWeight.Black,
                modifier = Modifier.padding(top = 8.dp),
            )
            Text(
                "Verifique sua conexão e tente novamente.",
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onRetry,
                modifier = Modifier.padding(top = 12.dp),
            ) {
                Text("Tentar novamente")
            }
        }
    }
}

@Composable
private fun WelcomeHero(title: String?, subtitle: String?) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
    ) {
        Row(
            Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    title ?: "Descubra os melhores achados",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                )
                Spacer(Modifier.height(6.dp))
                Text(subtitle ?: "Ofertas, cupons e produtos de criadores verificados.")
            }
            Icon(
                Icons.Default.Badge,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun SystemAlertCard(title: String?, message: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Default.NotificationsNone,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Column(Modifier.padding(start = 12.dp)) {
                if (!title.isNullOrBlank()) {
                    Text(
                        title,
                        fontWeight = FontWeight.Black,
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                Text(
                    message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private data class Shortcut(
    val title: String,
    val subtitle: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val tint: Color,
    val onClick: () -> Unit,
)

private fun categoryArtworkUrl(category: Category): String? {
    val configured = category.slug?.let { CATEGORY_ARTWORK_BY_SLUG[it] }
    val raw = configured ?: category.icon ?: return null
    return when {
        raw.startsWith("http://") || raw.startsWith("https://") -> raw
        raw.startsWith("/") -> siteUrl(raw)
        else -> null
    }
}

private fun Banner.isVideo(): Boolean {
    val value = mediaUrl.orEmpty().lowercase(Locale.ROOT)
    return type.equals("video", ignoreCase = true) ||
        value.endsWith(".mp4") ||
        value.endsWith(".webm") ||
        value.endsWith(".m3u8")
}

private fun formatCount(value: Int): String = when {
    value >= 1_000_000 -> String.format(Locale("pt", "BR"), "%.1fM", value / 1_000_000.0)
    value >= 1_000 -> String.format(Locale("pt", "BR"), "%.1fK", value / 1_000.0)
    else -> value.toString()
}

private fun formatSponsoredPrice(value: Double): String =
    NumberFormat.getCurrencyInstance(Locale("pt", "BR")).format(value)

private fun siteUrl(path: String): String =
    BuildConfig.API_BASE_URL.trimEnd('/') + path

private fun resolvedSiteUrl(value: String): String = when {
    value.startsWith("http://") || value.startsWith("https://") -> value
    value.startsWith("/") -> siteUrl(value)
    else -> value
}
