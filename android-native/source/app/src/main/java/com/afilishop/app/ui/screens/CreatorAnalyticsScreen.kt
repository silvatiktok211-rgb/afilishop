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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.afilishop.app.model.SocialVideo
import com.afilishop.app.ui.AfiliShopViewModel
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatorAnalyticsScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onBack: () -> Unit,
    onVideo: (String, String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val userId = state.user?.id

    LaunchedEffect(userId) {
        if (!userId.isNullOrBlank()) viewModel.loadSocialProfile(userId)
    }

    val videos = state.profileVideos
    val totalViews = videos.sumOf(SocialVideo::viewsCount)
    val totalLikes = videos.sumOf { it.likesCount ?: 0 }
    val totalComments = videos.sumOf { it.commentsCount ?: 0 }
    val totalShares = videos.sumOf(SocialVideo::sharesCount)
    val totalSaves = videos.sumOf { it.savesCount ?: 0 }
    val totalInteractions = totalLikes + totalComments + totalShares + totalSaves
    val engagement = percent(totalInteractions, totalViews)
    val saveRate = percent(totalSaves, totalViews)
    val shareRate = percent(totalShares, totalViews)
    val topVideos = videos.sortedWith(
        compareByDescending<SocialVideo> { it.viewsCount }
            .thenByDescending { it.likesCount ?: 0 },
    ).take(5)
    val strongest = topVideos.firstOrNull()
    val followers = state.socialProfile?.followersCount ?: state.profile?.followersCount ?: 0

    Scaffold(
        modifier = Modifier.padding(padding),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Central de desempenho", fontWeight = FontWeight.ExtraBold)
                        Text(
                            "Seus números reais no AfiliShop",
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
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                        ) {
                            Icon(
                                Icons.Default.TrendingUp,
                                null,
                                modifier = Modifier.padding(10.dp).size(24.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(
                                if (videos.isEmpty()) "Seu desempenho começa no primeiro vídeo" else "Seu conteúdo está em movimento",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Text(
                                if (videos.isEmpty()) {
                                    "Quando você publicar, alcance e interação aparecem aqui automaticamente."
                                } else {
                                    "${compact(totalViews)} visualizações somadas em ${videos.size} vídeos publicados."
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
                        HeroMetric("Views", compact(totalViews))
                        HeroMetric("Seguidores", compact(followers))
                        HeroMetric("Engajamento", formatPercent(engagement))
                    }
                }
            }

            Text(
                "Visão geral",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AnalyticsMetricCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.FavoriteBorder,
                    label = "Curtidas",
                    value = compact(totalLikes),
                )
                AnalyticsMetricCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.ChatBubbleOutline,
                    label = "Comentários",
                    value = compact(totalComments),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AnalyticsMetricCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.Share,
                    label = "Compartilhamentos",
                    value = compact(totalShares),
                )
                AnalyticsMetricCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.BookmarkBorder,
                    label = "Salvamentos",
                    value = compact(totalSaves),
                )
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text("Qualidade da interação", fontWeight = FontWeight.ExtraBold)
                    RateRow("Engajamento total", engagement, 12.0)
                    RateRow("Taxa de salvamento", saveRate, 5.0)
                    RateRow("Taxa de compartilhamento", shareRate, 3.0)
                    Text(
                        "As taxas usam as visualizações atuais dos seus vídeos como base. Não misturamos números estimados com dados reais.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            strongest?.let { video ->
                Text(
                    "Conteúdo em destaque",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                )
                Card(
                    onClick = { userId?.let { onVideo(it, video.id) } },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(92.dp)
                                .background(Color.Black, RoundedCornerShape(16.dp)),
                        ) {
                            AsyncImage(
                                model = video.thumbnailUrl ?: video.videoUrl,
                                contentDescription = video.caption ?: "Vídeo em destaque",
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f).padding(start = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(
                                video.caption?.takeIf { it.isNotBlank() } ?: "Seu vídeo mais assistido",
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = FontWeight.Bold,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Visibility, null, modifier = Modifier.size(16.dp))
                                Text(
                                    " ${compact(video.viewsCount)} views",
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                            Text(
                                "${compact(video.likesCount ?: 0)} curtidas • ${compact(video.commentsCount ?: 0)} comentários • ${compact(video.sharesCount)} compartilhamentos",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            if (topVideos.isNotEmpty()) {
                Text(
                    "Ranking dos seus vídeos",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                )
                topVideos.forEachIndexed { index, video ->
                    VideoPerformanceRow(
                        position = index + 1,
                        video = video,
                        onClick = { userId?.let { onVideo(it, video.id) } },
                    )
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                ),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("Insight automático", fontWeight = FontWeight.ExtraBold)
                    Text(
                        analyticsInsight(videos, totalViews, saveRate, shareRate, strongest),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "Este insight muda conforme seus próprios vídeos acumulam sinais reais.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun HeroMetric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AnalyticsMetricCard(
    modifier: Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
) {
    Card(modifier = modifier, shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun RateRow(label: String, rate: Double, strongAt: Double) {
    val progress = (rate / strongAt).coerceIn(0.0, 1.0).toFloat()
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            Text(formatPercent(rate), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().height(5.dp),
        )
    }
}

@Composable
private fun VideoPerformanceRow(position: Int, video: SocialVideo, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Text(
                    "#$position",
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(
                    video.caption?.takeIf { it.isNotBlank() } ?: "Vídeo sem descrição",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "${compact(video.viewsCount)} views • ${compact(video.likesCount ?: 0)} curtidas • ${compact(video.savesCount ?: 0)} salvos",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(Icons.Default.VideoLibrary, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun analyticsInsight(
    videos: List<SocialVideo>,
    totalViews: Int,
    saveRate: Double,
    shareRate: Double,
    strongest: SocialVideo?,
): String {
    if (videos.isEmpty()) return "Publique seu primeiro vídeo para a Central começar a identificar o que mais chama atenção do seu público."
    if (totalViews <= 0) return "Seus vídeos já estão publicados. Assim que as primeiras visualizações chegarem, o AfiliShop começa a comparar interação e alcance."
    if (saveRate >= 3.0) return "Seus vídeos têm um bom sinal de intenção: bastante gente está salvando o conteúdo. Vale repetir temas e formatos que entregam utilidade."
    if (shareRate >= 2.0) return "Compartilhamentos estão fortes em relação às visualizações. Seu conteúdo tem potencial de descoberta fora da sua audiência atual."
    if (strongest != null && strongest.viewsCount.toDouble() / totalViews.toDouble() >= 0.5) {
        return "Seu alcance está concentrado em um vídeo. Observe o tema e a abertura desse conteúdo antes da próxima publicação para tentar repetir o padrão."
    }
    return "Seu desempenho está mais distribuído entre os vídeos. Continue publicando para o AfiliShop acumular sinais suficientes e encontrar padrões mais claros."
}

private fun percent(part: Int, total: Int): Double = if (total > 0) {
    part.toDouble() / total.toDouble() * 100.0
} else 0.0

private fun formatPercent(value: Double): String = String.format(Locale("pt", "BR"), "%.1f%%", value)

private fun compact(value: Int): String = when {
    value >= 1_000_000 -> String.format(Locale("pt", "BR"), "%.1f mi", value / 1_000_000.0)
    value >= 1_000 -> String.format(Locale("pt", "BR"), "%.1f mil", value / 1_000.0)
    else -> value.toString()
}
