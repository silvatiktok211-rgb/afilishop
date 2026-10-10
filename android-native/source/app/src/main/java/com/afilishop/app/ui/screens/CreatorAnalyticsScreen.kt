package com.afilishop.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Visibility
import com.afilishop.app.ui.components.AfiliCard as Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.afilishop.app.model.SocialVideo
import com.afilishop.app.ui.AfiliShopViewModel
import java.util.Locale
import kotlin.math.max

private enum class AnalyticsSortMode { VIEWS, ENGAGEMENT, RECENT }

private data class AnalyticsSnapshot(
    val totalViews: Long,
    val totalLikes: Long,
    val totalComments: Long,
    val totalShares: Long,
    val totalSaves: Long,
    val totalInteractions: Long,
    val engagement: Double,
    val averageViews: Double,
    val averageInteractions: Double,
    val likeRate: Double,
    val commentRate: Double,
    val shareRate: Double,
    val saveRate: Double,
    val bestVideo: SocialVideo?,
    val mostLiked: SocialVideo?,
    val mostCommented: SocialVideo?,
    val mostShared: SocialVideo?,
    val mostSaved: SocialVideo?,
)

private data class QualityAnalyticsSnapshot(
    val sessions: Long = 0,
    val totalWatchTimeMs: Long = 0,
    val averageWatchTimeMs: Double = 0.0,
    val completionRatePct: Double = 0.0,
    val replayRatePct: Double = 0.0,
    val quickSkipRatePct: Double = 0.0,
)


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatorAnalyticsScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onBack: () -> Unit,
    onVideo: (userId: String, videoId: String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentUserId = state.user?.id
    var entered by remember { mutableStateOf(false) }
    var sortMode by remember { mutableStateOf(AnalyticsSortMode.VIEWS) }

    /*
     * Analytics não precisa recarregar o pacote inteiro da conta.
     * Carrega somente o perfil social quando ainda não existe snapshot do criador.
     * Isso evita repetir notificações, conversas, assinatura, favoritos, pontos e
     * demais consultas pesadas só por abrir esta tela.
     */
    LaunchedEffect(currentUserId) {
        if (currentUserId != null) {
            val hasCreatorSnapshot =
                state.publicProfileId == currentUserId &&
                    state.socialProfile != null &&
                    state.profileVideos.isNotEmpty()
            if (!hasCreatorSnapshot) viewModel.loadSocialProfile(currentUserId)
            viewModel.loadCreatorQualityAnalytics()
            viewModel.loadCreatorBusinessAnalytics()
            viewModel.loadCreatorAudienceAnalytics()
        }
        entered = true
    }

    val videos = state.profileVideos
    val profile = state.socialProfile ?: state.profile
    val analytics = remember(videos) { buildAnalyticsSnapshot(videos) }
    val qualityAnalytics = state.creatorQualityAnalytics
    val quality = remember(qualityAnalytics) { buildQualityAnalyticsSnapshot(qualityAnalytics) }
    val orderedVideos = remember(videos, sortMode) {
        when (sortMode) {
            AnalyticsSortMode.VIEWS -> videos.sortedWith(
                compareByDescending<SocialVideo> { it.viewsCount }
                    .thenByDescending { it.likesCount ?: 0 },
            )

            AnalyticsSortMode.ENGAGEMENT -> videos.sortedWith(
                compareByDescending<SocialVideo> { engagementFor(it) }
                    .thenByDescending { it.viewsCount },
            )

            AnalyticsSortMode.RECENT -> videos.sortedByDescending { it.createdAt.orEmpty() }
        }
    }

    Scaffold(
        modifier = Modifier.padding(padding),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Analytics", fontWeight = FontWeight.Bold)
                        Text(
                            "Desempenho real do seu conteúdo",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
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
        when {
            state.isProfileLoading && videos.isEmpty() -> LoadingAnalytics(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(inner),
            )

            videos.isEmpty() -> EmptyAnalytics(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(inner)
                    .padding(24.dp),
            )

            else -> LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(inner),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    AnimatedSection(entered = entered, delayMillis = 0) {
                        AnalyticsHero(
                            videos = videos.size,
                            totalViews = analytics.totalViews,
                            totalInteractions = analytics.totalInteractions,
                            engagement = analytics.engagement,
                        )
                    }
                }

                item {
                    AnimatedSection(entered = entered, delayMillis = 50) {
                        QualityOverviewCard(
                            quality = quality,
                            loading = state.isCreatorQualityAnalyticsLoading,
                        )
                    }
                }

                item {
                    AnimatedSection(entered = entered, delayMillis = 60) {
                        AudienceCard(
                            followers = profile?.followersCount ?: 0,
                            following = profile?.followingCount ?: 0,
                            analytics = state.creatorAudienceAnalytics,
                        )
                    }
                }

                state.creatorBusinessAnalytics?.let { business ->
                    item {
                        AnimatedSection(entered = entered, delayMillis = 85) {
                            CreatorBusinessFunnelCard(business)
                        }
                    }
                }

                item {
                    AnimatedSection(entered = entered, delayMillis = 110) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SectionHeader(
                                title = "Visão geral",
                                subtitle = "Médias calculadas com os vídeos publicados",
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                MiniStatCard(
                                    modifier = Modifier.weight(1f),
                                    label = "Média de views",
                                    value = compactCount(analytics.averageViews.toLong()),
                                    icon = Icons.Default.Visibility,
                                )
                                MiniStatCard(
                                    modifier = Modifier.weight(1f),
                                    label = "Média de interações",
                                    value = compactCount(analytics.averageInteractions.toLong()),
                                    icon = Icons.Default.TrendingUp,
                                )
                            }
                        }
                    }
                }

                item {
                    AnimatedSection(entered = entered, delayMillis = 160) {
                        InteractionBreakdown(
                            likes = analytics.totalLikes,
                            comments = analytics.totalComments,
                            shares = analytics.totalShares,
                            saves = analytics.totalSaves,
                            animate = entered,
                        )
                    }
                }

                item {
                    AnimatedSection(entered = entered, delayMillis = 220) {
                        RateGrid(analytics = analytics)
                    }
                }

                analytics.bestVideo?.let { video ->
                    item {
                        AnimatedSection(entered = entered, delayMillis = 280) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                SectionHeader(
                                    title = "Melhor desempenho",
                                    subtitle = "O vídeo que mais concentrou visualizações e interações",
                                )
                                FeaturedVideoCard(
                                    video = video,
                                    onClick = {
                                        (video.userId ?: currentUserId)?.let { onVideo(it, video.id) }
                                    },
                                )
                            }
                        }
                    }
                }

                item {
                    AnimatedSection(entered = entered, delayMillis = 330) {
                        StrongSignalsCard(
                            mostLiked = analytics.mostLiked,
                            mostCommented = analytics.mostCommented,
                            mostShared = analytics.mostShared,
                            mostSaved = analytics.mostSaved,
                        )
                    }
                }

                item {
                    AnimatedSection(entered = entered, delayMillis = 390) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column {
                                    Text(
                                        "Desempenho por vídeo",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        "${videos.size} publicados",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            SortSelector(
                                selected = sortMode,
                                onSelected = { sortMode = it },
                            )
                        }
                    }
                }

                items(
                    count = orderedVideos.size,
                    key = { index -> orderedVideos[index].id },
                ) { index ->
                    val video = orderedVideos[index]
                    AnimatedSection(
                        entered = entered,
                        delayMillis = (430 + (index.coerceAtMost(6) * 35)),
                    ) {
                        DetailedVideoCard(
                            position = index + 1,
                            video = video,
                            onClick = {
                                (video.userId ?: currentUserId)?.let { onVideo(it, video.id) }
                            },
                        )
                    }
                }

                item { Spacer(Modifier.height(12.dp)) }
            }
        }
    }
}

@Composable
private fun AnimatedSection(
    entered: Boolean,
    delayMillis: Int,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visible = entered,
        enter = fadeIn(tween(durationMillis = 420, delayMillis = delayMillis)) +
            slideInVertically(
                animationSpec = tween(durationMillis = 420, delayMillis = delayMillis),
                initialOffsetY = { it / 5 },
            ),
    ) {
        content()
    }
}

@Composable
private fun LoadingAnalytics(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
        Text(
            "Preparando seu Analytics…",
            modifier = Modifier.padding(top = 14.dp),
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun EmptyAnalytics(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Default.Analytics,
            contentDescription = null,
            modifier = Modifier.size(58.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            "Seu Analytics começa com o primeiro vídeo",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 14.dp),
            textAlign = TextAlign.Center,
        )
        Text(
            "Visualizações, curtidas, comentários, compartilhamentos, salvos, taxas e ranking aparecem aqui usando os dados reais das suas publicações.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun AnalyticsHero(
    videos: Int,
    totalViews: Long,
    totalInteractions: Long,
    engagement: Double,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Analytics, null, tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.padding(start = 10.dp)) {
                    Text(
                        "Resumo do perfil",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        "Leitura consolidada dos seus vídeos publicados",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                HeroMetric("Vídeos", videos.toString())
                HeroMetric("Views", compactCount(totalViews))
                HeroMetric("Interações", compactCount(totalInteractions))
                HeroMetric("Engaj.", formatPercent(engagement))
            }
        }
    }
}

@Composable
private fun AudienceCard(
    followers: Int,
    following: Int,
    analytics: com.afilishop.app.model.CreatorAudienceAnalytics?,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(17.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Groups,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp),
                )
                Column(Modifier.padding(start = 12.dp).weight(1f)) {
                    Text("Público", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Comunidade atual e crescimento real dos últimos 30 dias",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                HeroMetric("Seguidores", compactCount(followers.toLong()))
                HeroMetric("Seguindo", compactCount(following.toLong()))
                HeroMetric("Novos", compactCount(analytics?.followersGained ?: 0))
            }
            if (analytics != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    HeroMetric("Visitas perfil", compactCount(analytics.profileVisits))
                    HeroMetric("Visitantes", compactCount(analytics.uniqueProfileVisitors))
                }
            }
        }
    }
}

@Composable
private fun CreatorBusinessFunnelCard(
    analytics: com.afilishop.app.model.CreatorBusinessAnalytics,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier = Modifier.padding(17.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.ShoppingBag,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
                Column(Modifier.padding(start = 10.dp)) {
                    Text(
                        "Produtos e conversão",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        "Métricas reais dos últimos 30 dias para criadores PRO/VIP",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                HeroMetric("Visualizações", compactCount(analytics.productViews))
                HeroMetric("Cliques", compactCount(analytics.productClicks))
                HeroMetric("CTR", formatPercent(analytics.productCtrPct))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                HeroMetric("Views de vídeo", compactCount(analytics.videoViews))
                HeroMetric("Produtos", compactCount(analytics.productCount))
                HeroMetric("Vídeos", compactCount(analytics.videoCount))
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, subtitle: String) {
    Column {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun HeroMetric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MiniStatCard(
    modifier: Modifier,
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
) {
    Card(modifier = modifier, shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(15.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Text(
                value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 10.dp),
            )
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun InteractionBreakdown(
    likes: Long,
    comments: Long,
    shares: Long,
    saves: Long,
    animate: Boolean,
) {
    val maxValue = max(max(likes, comments), max(shares, saves)).coerceAtLeast(1L)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier.padding(17.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SectionHeader(
                title = "Interações",
                subtitle = "Comparação proporcional entre as ações recebidas",
            )
            BreakdownRow(Icons.Default.Favorite, "Curtidas", likes, maxValue, animate)
            BreakdownRow(Icons.Default.ChatBubble, "Comentários", comments, maxValue, animate)
            BreakdownRow(Icons.Default.Share, "Compartilhamentos", shares, maxValue, animate)
            BreakdownRow(Icons.Default.Bookmark, "Salvos", saves, maxValue, animate)
        }
    }
}

@Composable
private fun BreakdownRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: Long,
    maxValue: Long,
    animate: Boolean,
) {
    val target = if (animate) (value.toFloat() / maxValue.toFloat()).coerceIn(0f, 1f) else 0f
    val fraction by animateFloatAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 800),
        label = "analytics-$label",
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, modifier = Modifier.size(17.dp), tint = MaterialTheme.colorScheme.primary)
            Text(
                label,
                modifier = Modifier.padding(start = 8.dp).weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(compactCount(value), fontWeight = FontWeight.Bold)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(7.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

@Composable
private fun RateGrid(analytics: AnalyticsSnapshot) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier = Modifier.padding(17.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionHeader(
                title = "Taxas por visualização",
                subtitle = "Percentual de views que virou cada tipo de interação",
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                RateTile("Curtida", analytics.likeRate, Modifier.weight(1f))
                RateTile("Comentário", analytics.commentRate, Modifier.weight(1f))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                RateTile("Compartilhamento", analytics.shareRate, Modifier.weight(1f))
                RateTile("Salvamento", analytics.saveRate, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun RateTile(label: String, value: Double, modifier: Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(13.dp),
    ) {
        Text(formatPercent(value), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun StrongSignalsCard(
    mostLiked: SocialVideo?,
    mostCommented: SocialVideo?,
    mostShared: SocialVideo?,
    mostSaved: SocialVideo?,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier.padding(17.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionHeader(
                title = "Sinais fortes",
                subtitle = "Quais publicações lideram em cada ação",
            )
            SignalRow(Icons.Default.Favorite, "Mais curtido", mostLiked, mostLiked?.likesCount ?: 0)
            SignalRow(Icons.Default.ChatBubble, "Mais comentado", mostCommented, mostCommented?.commentsCount ?: 0)
            SignalRow(Icons.Default.Share, "Mais compartilhado", mostShared, mostShared?.sharesCount ?: 0)
            SignalRow(Icons.Default.Bookmark, "Mais salvo", mostSaved, mostSaved?.savesCount ?: 0)
        }
    }
}

@Composable
private fun SignalRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    video: SocialVideo?,
    value: Int,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        Column(Modifier.padding(start = 9.dp).weight(1f)) {
            Text(label, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
            Text(
                video?.caption?.takeIf { it.isNotBlank() } ?: "Sem dados ainda",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(compactCount(value.toLong()), fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SortSelector(
    selected: AnalyticsSortMode,
    onSelected: (AnalyticsSortMode) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SortPill(
            label = "Mais vistos",
            selected = selected == AnalyticsSortMode.VIEWS,
            modifier = Modifier.weight(1f),
            onClick = { onSelected(AnalyticsSortMode.VIEWS) },
        )
        SortPill(
            label = "Engajamento",
            selected = selected == AnalyticsSortMode.ENGAGEMENT,
            modifier = Modifier.weight(1f),
            onClick = { onSelected(AnalyticsSortMode.ENGAGEMENT) },
        )
        SortPill(
            label = "Recentes",
            selected = selected == AnalyticsSortMode.RECENT,
            modifier = Modifier.weight(1f),
            onClick = { onSelected(AnalyticsSortMode.RECENT) },
        )
    }
}

@Composable
private fun SortPill(
    label: String,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
        ),
    ) {
        Text(
            label,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun FeaturedVideoCard(video: SocialVideo, onClick: () -> Unit) {
    val interactions = videoInteractions(video)
    val videoEngagement = if (video.viewsCount > 0) {
        interactions.toDouble() / video.viewsCount.toDouble() * 100.0
    } else 0.0
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VideoThumbnail(video = video, size = 96)
            Column(
                modifier = Modifier.padding(start = 14.dp).weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    video.caption?.takeIf { it.isNotBlank() } ?: "Vídeo publicado",
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${compactCount(video.viewsCount.toLong())} views • ${formatPercent(videoEngagement)} engajamento",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                MetricsLine(video)
            }
        }
    }
}

@Composable
private fun DetailedVideoCard(
    position: Int,
    video: SocialVideo,
    onClick: () -> Unit,
) {
    val engagement = engagementFor(video)
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                VideoThumbnail(video = video, size = 84)
                Column(
                    modifier = Modifier.padding(start = 12.dp).weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "#$position",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(end = 7.dp),
                        )
                        Text(
                            video.caption?.takeIf { it.isNotBlank() } ?: "Vídeo publicado",
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    formatDate(video.createdAt)?.let { date ->
                        Text(
                            "Publicado em $date",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        "${compactCount(video.viewsCount.toLong())} visualizações • ${formatPercent(engagement)} engajamento",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            MetricsLine(video)
        }
    }
}

@Composable
private fun VideoThumbnail(video: SocialVideo, size: Int) {
    val cover = video.coverUrl?.takeIf { it.isNotBlank() }
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (cover != null) {
            AsyncImage(
                model = cover,
                contentDescription = "Capa do vídeo",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Icon(
                Icons.Default.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size((size / 3).dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun MetricsLine(video: SocialVideo) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        SmallMetric(Icons.Default.Visibility, compactCount(video.viewsCount.toLong()))
        SmallMetric(Icons.Default.Favorite, compactCount((video.likesCount ?: 0).toLong()))
        SmallMetric(Icons.Default.ChatBubble, compactCount((video.commentsCount ?: 0).toLong()))
        SmallMetric(Icons.Default.Share, compactCount(video.sharesCount.toLong()))
        SmallMetric(Icons.Default.Bookmark, compactCount((video.savesCount ?: 0).toLong()))
    }
}

@Composable
private fun SmallMetric(icon: androidx.compose.ui.graphics.vector.ImageVector, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            value,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 3.dp),
        )
    }
}

private fun buildAnalyticsSnapshot(videos: List<SocialVideo>): AnalyticsSnapshot {
    val totalViews = videos.sumOf { it.viewsCount.toLong() }
    val totalLikes = videos.sumOf { (it.likesCount ?: 0).toLong() }
    val totalComments = videos.sumOf { (it.commentsCount ?: 0).toLong() }
    val totalShares = videos.sumOf { it.sharesCount.toLong() }
    val totalSaves = videos.sumOf { (it.savesCount ?: 0).toLong() }
    val totalInteractions = totalLikes + totalComments + totalShares + totalSaves
    fun rate(value: Long): Double = if (totalViews > 0L) value.toDouble() / totalViews.toDouble() * 100.0 else 0.0

    return AnalyticsSnapshot(
        totalViews = totalViews,
        totalLikes = totalLikes,
        totalComments = totalComments,
        totalShares = totalShares,
        totalSaves = totalSaves,
        totalInteractions = totalInteractions,
        engagement = rate(totalInteractions),
        averageViews = if (videos.isNotEmpty()) totalViews.toDouble() / videos.size else 0.0,
        averageInteractions = if (videos.isNotEmpty()) totalInteractions.toDouble() / videos.size else 0.0,
        likeRate = rate(totalLikes),
        commentRate = rate(totalComments),
        shareRate = rate(totalShares),
        saveRate = rate(totalSaves),
        bestVideo = videos.maxWithOrNull(
            compareBy<SocialVideo> { it.viewsCount }
                .thenBy { videoInteractions(it) },
        ),
        mostLiked = videos.maxByOrNull { it.likesCount ?: 0 },
        mostCommented = videos.maxByOrNull { it.commentsCount ?: 0 },
        mostShared = videos.maxByOrNull { it.sharesCount },
        mostSaved = videos.maxByOrNull { it.savesCount ?: 0 },
    )
}

private fun videoInteractions(video: SocialVideo): Long =
    (video.likesCount ?: 0).toLong() +
        (video.commentsCount ?: 0).toLong() +
        video.sharesCount.toLong() +
        (video.savesCount ?: 0).toLong()

private fun engagementFor(video: SocialVideo): Double = if (video.viewsCount > 0) {
    videoInteractions(video).toDouble() / video.viewsCount.toDouble() * 100.0
} else 0.0

private fun formatPercent(value: Double): String =
    String.format(Locale("pt", "BR"), "%.1f%%", value)

private fun formatDate(value: String?): String? {
    val date = value?.take(10)?.split("-") ?: return null
    if (date.size != 3) return null
    return "${date[2]}/${date[1]}/${date[0]}"
}

@Composable
private fun QualityOverviewCard(
    quality: QualityAnalyticsSnapshot,
    loading: Boolean,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier.padding(17.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionHeader(
                title = "Retenção e qualidade",
                subtitle = "Tempo assistido, conclusão, replay e saída rápida reais",
            )
            if (loading && quality.sessions == 0L) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp))
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    HeroMetric("Sessões", compactCount(quality.sessions))
                    HeroMetric("Tempo médio", formatDurationMs(quality.averageWatchTimeMs))
                    HeroMetric("Conclusão", formatPercent(quality.completionRatePct))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    HeroMetric("Replay", formatPercent(quality.replayRatePct))
                    HeroMetric("Saída rápida", formatPercent(quality.quickSkipRatePct))
                    HeroMetric("Tempo total", formatDurationMs(quality.totalWatchTimeMs.toDouble()))
                }
            }
        }
    }
}

private fun buildQualityAnalyticsSnapshot(
    rows: List<com.afilishop.app.model.CreatorVideoQualityAnalytics>,
): QualityAnalyticsSnapshot {
    val sessions = rows.sumOf { it.sessions }
    if (sessions <= 0L) return QualityAnalyticsSnapshot()

    val totalWatchTime = rows.sumOf { it.watchTimeMs }
    val completions = rows.sumOf { it.completions }
    val replaySessions = rows.sumOf { it.replaySessions }
    val quickSkips = rows.sumOf { it.quickSkips }

    return QualityAnalyticsSnapshot(
        sessions = sessions,
        totalWatchTimeMs = totalWatchTime,
        averageWatchTimeMs = totalWatchTime.toDouble() / sessions.toDouble(),
        completionRatePct = completions.toDouble() / sessions.toDouble() * 100.0,
        replayRatePct = replaySessions.toDouble() / sessions.toDouble() * 100.0,
        quickSkipRatePct = quickSkips.toDouble() / sessions.toDouble() * 100.0,
    )
}

private fun formatDurationMs(valueMs: Double): String {
    val seconds = (valueMs / 1000.0).coerceAtLeast(0.0)
    return if (seconds < 60.0) {
        String.format(Locale.getDefault(), "%.1fs", seconds)
    } else {
        val minutes = (seconds / 60.0).toInt()
        val remainder = (seconds % 60.0).toInt()
        "${minutes}m ${remainder}s"
    }
}

private fun compactCount(value: Long): String = when {
    value >= 1_000_000_000L -> String.format(Locale.US, "%.1fB", value / 1_000_000_000.0).replace(".0", "")
    value >= 1_000_000L -> String.format(Locale.US, "%.1fM", value / 1_000_000.0).replace(".0", "")
    value >= 1_000L -> String.format(Locale.US, "%.1fk", value / 1_000.0).replace(".0", "")
    else -> value.toString()
}

