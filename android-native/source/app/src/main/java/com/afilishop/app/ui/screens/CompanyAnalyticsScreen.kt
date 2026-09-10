package com.afilishop.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.TextButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.afilishop.app.model.CompanyAnalytics
import com.afilishop.app.model.CompanyTopProduct
import com.afilishop.app.ui.AfiliShopViewModel
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompanyAnalyticsScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val userId = state.user?.id
    val days = state.companyAnalyticsDays
    val analytics = state.companyAnalytics
    val analyticsError = state.companyAnalyticsError
    val loading = state.companyAnalyticsLoading
    LaunchedEffect(userId) {
        viewModel.loadProfessionalOverview()
        viewModel.loadCompanyAnalytics(days)
    }
    val overview = state.professionalOverview?.takeIf { it.ownerId == userId }
    if (overview == null) {
        ProfessionalLoading(padding, state.professionalLoading, state.professionalError, onBack, viewModel::loadProfessionalOverview)
        return
    }
    val store = overview.store
    val products = overview.products
    val videos = overview.videos
    val lifetimeViews = analytics?.lifetimeVideoViews
        ?: videos.sumOf { it.viewsCount.toLong() }
    val lifetimeLikes = analytics?.lifetimeVideoLikes
        ?: videos.sumOf { (it.likesCount ?: 0).toLong() }
    val localProductCount = analytics?.productCount ?: products.size.toLong()
    val localVideoCount = analytics?.videoCount ?: videos.size.toLong()

    Scaffold(
        modifier = Modifier.padding(padding),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Painel da empresa", fontWeight = FontWeight.ExtraBold)
                        Text(
                            "Vitrine, conteúdo e interesse comercial",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Voltar")
                    }
                },
            )
        },
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                ),
            ) {
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (store != null) Icons.Default.Storefront else Icons.Default.BusinessCenter,
                                contentDescription = null,
                                modifier = Modifier.size(28.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    store?.name ?: "Seu espaço profissional",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                com.afilishop.app.ui.components.VerificationBadge(
                                    verificationType = overview.profile?.verificationType,
                                    modifier = Modifier.padding(start = 6.dp),
                                )
                            }
                            Text(
                                if (store == null) {
                                    "Acompanhe seu catálogo e prepare sua presença comercial no AfiliShop."
                                } else {
                                    "Seu negócio separado da conta pessoal e do painel de criador."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        BusinessHeroMetric("Produtos", compact(localProductCount))
                        BusinessHeroMetric("Vídeos", compact(localVideoCount))
                        BusinessHeroMetric("Views totais", compact(lifetimeViews))
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = days == 7,
                    onClick = { viewModel.loadCompanyAnalytics(7) },
                    label = { Text("7 dias") },
                )
                FilterChip(
                    selected = days == 30,
                    onClick = { viewModel.loadCompanyAnalytics(30) },
                    label = { Text("30 dias") },
                )
            }

            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            TextButton(onClick = { viewModel.loadProfessionalOverview(); viewModel.loadCompanyAnalytics(days) }) { Text("Atualizar métricas") }
            state.professionalError?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            Text(
                "Funil comercial",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        CompanyMetric(
                            icon = Icons.Default.Visibility,
                            label = "Views de produto",
                            value = analytics?.productViews?.let(::compact) ?: "—",
                        )
                        CompanyMetric(
                            icon = Icons.Default.Mouse,
                            label = "Cliques",
                            value = analytics?.productClicks?.let(::compact) ?: "—",
                        )
                        CompanyMetric(
                            icon = Icons.Default.TrendingUp,
                            label = "CTR",
                            value = analytics?.productCtrPercent?.let(::percent) ?: "—",
                        )
                    }
                    Text(
                        "CTR mostra quantas visualizações de produto viraram clique. Venda só entra aqui quando houver rastreamento real de compra.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (!analyticsError.isNullOrBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Text(
                        analyticsError.orEmpty() + " O painel continua mostrando catálogo e alcance disponíveis no app.",
                        modifier = Modifier.padding(14.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Text(
                "Conteúdo que movimenta o negócio",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                ),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        CompanyMetric(
                            icon = Icons.Default.PlayCircleOutline,
                            label = "Views no período",
                            value = analytics?.videoViews?.let(::compact) ?: "—",
                        )
                        CompanyMetric(
                            icon = Icons.Default.Visibility,
                            label = "Views totais",
                            value = compact(lifetimeViews),
                        )
                        CompanyMetric(
                            icon = Icons.Default.TrendingUp,
                            label = "Curtidas totais",
                            value = compact(lifetimeLikes),
                        )
                    }
                }
            }

            Text(
                "Produtos que mais chamam atenção",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
            )

            val linkedVideos = videos.filter { it.productId != null || !it.productExternalUrl.isNullOrBlank() }
                .sortedByDescending { it.viewsCount }.take(5)
            if (linkedVideos.isNotEmpty()) {
                Text("Vídeos com produto vinculado", fontWeight = FontWeight.Bold)
                Text("Visualizações e interações do vídeo; atribuição de cliques por vídeo ainda não disponível.", style = MaterialTheme.typography.bodySmall)
                linkedVideos.forEach { video ->
                    ListItem(headlineContent = { Text(video.caption ?: "Vídeo", maxLines = 2) },
                        supportingContent = { Text("${video.viewsCount} visualizações • ${video.likesCount ?: 0} curtidas") })
                }
            }
            val topProducts = analytics?.topProducts.orEmpty()
            if (topProducts.isEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Icon(Icons.Default.Inventory2, null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            if (products.isEmpty()) {
                                "Cadastre produtos para começar a construir seu ranking comercial."
                            } else {
                                "Assim que houver visualizações e cliques suficientes, os produtos mais fortes aparecem aqui."
                            },
                            modifier = Modifier.padding(top = 8.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                topProducts.forEachIndexed { index, product ->
                    TopProductCard(rank = index + 1, product = product)
                }
            }

            CompanyOpportunityCard(
                analytics = analytics,
                hasProducts = products.isNotEmpty() || localProductCount > 0,
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun BusinessHeroMetric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CompanyMetric(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 4.dp),
    ) {
        Icon(icon, null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Text(value, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 5.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TopProductCard(rank: Int, product: CompanyTopProduct) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Text(
                    "#$rank",
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                    fontWeight = FontWeight.Black,
                )
            }
            if (!product.imageUrl.isNullOrBlank()) {
                AsyncImage(
                    model = product.imageUrl,
                    contentDescription = product.title,
                    modifier = Modifier
                        .padding(start = 10.dp)
                        .size(52.dp)
                        .clip(RoundedCornerShape(12.dp)),
                    contentScale = ContentScale.Crop,
                )
            }
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(
                    product.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "${compact(product.views)} views • ${compact(product.clicks)} cliques • ${percent(product.ctrPercent)} CTR",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CompanyOpportunityCard(analytics: CompanyAnalytics?, hasProducts: Boolean) {
    val message = when {
        !hasProducts -> "Primeira oportunidade: adicione produtos à sua vitrine para começar a medir interesse real."
        analytics == null -> "Seu catálogo já está pronto para análise. Quando as métricas avançadas estiverem disponíveis, o AfiliShop vai apontar onde você perde cliques."
        analytics.productViews == 0L -> "Seus produtos ainda precisam de exposição. Publique vídeos com produto vinculado para gerar as primeiras visitas."
        analytics.productClicks == 0L -> "Você já recebe visualizações, mas ainda não cliques. Teste capa, preço, descrição e chamada do vídeo."
        analytics.topProducts.isNotEmpty() -> "Compare os produtos do ranking por visualizações e cliques. O resultado mostra interesse registrado no período selecionado."
        
        else -> "Seu funil já tem movimento. Compare os produtos líderes e replique o formato que mais transforma view em clique."
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(Icons.Default.TrendingUp, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.padding(start = 10.dp)) {
                Text("Oportunidade agora", fontWeight = FontWeight.ExtraBold)
                Text(
                    message,
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun compact(value: Long): String = when {
    value >= 1_000_000 -> String.format(Locale.US, "%.1fM", value / 1_000_000.0)
    value >= 1_000 -> String.format(Locale.US, "%.1fK", value / 1_000.0)
    else -> value.toString()
}

private fun percent(value: Double): String = String.format(Locale.US, "%.1f%%", value)
