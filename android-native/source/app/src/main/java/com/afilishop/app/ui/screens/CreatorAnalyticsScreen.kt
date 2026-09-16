package com.afilishop.app.ui.screens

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
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.afilishop.app.model.SocialVideo
import com.afilishop.app.ui.AfiliShopViewModel
import java.util.Locale
import kotlin.math.max

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatorAnalyticsScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onBack: () -> Unit,
    onVideo: (userId: String, videoId: String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.user?.id) {
        if (state.user != null) viewModel.loadAccountData()
    }

    val videos = state.profileVideos
    val totalViews = videos.sumOf { it.viewsCount.toLong() }
    val totalLikes = videos.sumOf { (it.likesCount ?: 0).toLong() }
    val totalComments = videos.sumOf { (it.commentsCount ?: 0).toLong() }
    val totalShares = videos.sumOf { it.sharesCount.toLong() }
    val totalSaves = videos.sumOf { (it.savesCount ?: 0).toLong() }
    val totalInteractions = totalLikes + totalComments + totalShares + totalSaves
    val engagement = if (totalViews > 0L) totalInteractions.toDouble() / totalViews.toDouble() * 100.0 else 0.0
    val averageViews = if (videos.isNotEmpty()) totalViews.toDouble() / videos.size else 0.0
    val averageInteractions = if (videos.isNotEmpty()) totalInteractions.toDouble() / videos.size else 0.0
    val bestVideo = videos.maxWithOrNull(
        compareBy<SocialVideo> { it.viewsCount }
            .thenBy { it.likesCount ?: 0 }
            .thenBy { it.commentsCount ?: 0 },
    )
    val orderedVideos = videos.sortedWith(
        compareByDescending<SocialVideo> { it.viewsCount }
            .thenByDescending { it.likesCount ?: 0 }
            .thenByDescending { it.commentsCount ?: 0 },
    )

    Scaffold(
        modifier = Modifier.padding(padding),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Analytics", fontWeight = FontWeight.Black)
                        Text(
                            "Desempenho do seu conteúdo",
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
        if (videos.isEmpty()) {
            EmptyAnalytics(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(inner)
                    .padding(24.dp),
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(inner),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    AnalyticsHero(
                        videos = videos.size,
                        totalViews = totalViews,
                        totalInteractions = totalInteractions,
                        engagement = engagement,
                    )
                }

                item {
                    Text(
                        "Visão geral",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Black,
                    )
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MiniStatCard(
                            modifier = Modifier.weight(1f),
                            label = "Média de views",
                            value = compactCount(averageViews.toLong()),
                            icon = Icons.Default.Visibility,
                        )
                        MiniStatCard(
                            modifier = Modifier.weight(1f),
                            label = "Média de interações",
                            value = compactCount(averageInteractions.toLong()),
                            icon = Icons.Default.TrendingUp,
                        )
                    }
                }

                item {
                    InteractionBreakdown(
                        likes = totalLikes,
                        comments = totalComments,
                        shares = totalShares,
                        saves = totalSaves,
                    )
                }

                bestVideo?.let { video ->
                    item {
                        Text(
                            "Melhor desempenho",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Black,
                        )
                    }
                    item {
                        FeaturedVideoCard(
                            video = video,
                            onClick = {
                                video.userId?.let { onVideo(it, video.id) }
                            },
                        )
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "Desempenho por vídeo",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Black,
                        )
                        Text(
                            "${videos.size} publicados",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                items(
                    count = orderedVideos.size,
                    key = { index -> orderedVideos[index].id },
                ) { index ->
                    val video = orderedVideos[index]
                    DetailedVideoCard(
                        position = index + 1,
                        video = video,
                        onClick = {
                            video.userId?.let { onVideo(it, video.id) }
                        },
                    )
                }

                item { Spacer(Modifier.height(12.dp)) }
            }
        }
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
            fontWeight = FontWeight.Black,
            modifier = Modifier.padding(top = 14.dp),
        )
        Text(
            "Aqui vão aparecer visualizações, curtidas, comentários, compartilhamentos, salvos, engajamento e o desempenho individual de cada publicação.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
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
                        fontWeight = FontWeight.Black,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        "Dados totais dos seus vídeos publicados",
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
private fun HeroMetric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleLarge)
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
                fontWeight = FontWeight.Black,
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
) {
    val maxValue = max(max(likes, comments), max(shares, saves)).coerceAtLeast(1L)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
    ) {
        Column(
            modifier = Modifier.padding(17.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                "Interações",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Black,
            )
            BreakdownRow(Icons.Default.Favorite, "Curtidas", likes, maxValue)
            BreakdownRow(Icons.Default.ChatBubble, "Comentários", comments, maxValue)
            BreakdownRow(Icons.Default.Share, "Compartilhamentos", shares, maxValue)
            BreakdownRow(Icons.Default.Bookmark, "Salvos", saves, maxValue)
        }
    }
}

@Composable
private fun BreakdownRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: Long,
    maxValue: Long,
) {
    val fraction = (value.toFloat() / maxValue.toFloat()).coerceIn(0f, 1f)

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
private fun FeaturedVideoCard(video: SocialVideo, onClick: () -> Unit) {
    val interactions = videoInteractions(video)
    val videoEngagement = if (video.viewsCount > 0) {
        interactions.toDouble() / video.viewsCount.toDouble() * 100.0
    } else 0.0

    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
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
                    fontWeight = FontWeight.Black,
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
    val interactions = videoInteractions(video)
    val engagement = if (video.viewsCount > 0) {
        interactions.toDouble() / video.viewsCount.toDouble() * 100.0
    } else 0.0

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
                            fontWeight = FontWeight.Black,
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

private fun videoInteractions(video: SocialVideo): Long =
    (video.likesCount ?: 0).toLong() +
        (video.commentsCount ?: 0).toLong() +
        video.sharesCount.toLong() +
        (video.savesCount ?: 0).toLong()

private fun formatPercent(value: Double): String =
    String.format(Locale("pt", "BR"), "%.1f%%", value)

private fun formatDate(value: String?): String? {
    val date = value?.take(10)?.split("-") ?: return null
    if (date.size != 3) return null
    return "${date[2]}/${date[1]}/${date[0]}"
}

private fun compactCount(value: Long): String = when {
    value >= 1_000_000_000L -> String.format(Locale.US, "%.1fB", value / 1_000_000_000.0).replace(".0", "")
    value >= 1_000_000L -> String.format(Locale.US, "%.1fM", value / 1_000_000.0).replace(".0", "")
    value >= 1_000L -> String.format(Locale.US, "%.1fk", value / 1_000.0).replace(".0", "")
    else -> value.toString()
}
