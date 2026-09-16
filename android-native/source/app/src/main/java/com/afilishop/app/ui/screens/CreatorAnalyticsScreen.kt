package com.afilishop.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.afilishop.app.model.SocialVideo
import com.afilishop.app.ui.AfiliShopViewModel
import java.util.Locale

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
    val totalViews = videos.sumOf { it.viewsCount }
    val totalLikes = videos.sumOf { it.likesCount ?: 0 }
    val totalComments = videos.sumOf { it.commentsCount ?: 0 }
    val totalShares = videos.sumOf { it.sharesCount }
    val totalSaves = videos.sumOf { it.savesCount ?: 0 }
    val engagement = if (totalViews > 0) {
        ((totalLikes + totalComments + totalShares + totalSaves).toDouble() / totalViews.toDouble()) * 100.0
    } else 0.0
    val topVideos = videos.sortedWith(
        compareByDescending<SocialVideo> { it.viewsCount }
            .thenByDescending { it.likesCount ?: 0 },
    ).take(3)

    Scaffold(
        modifier = Modifier.padding(padding),
        topBar = {
            TopAppBar(
                title = { Text("Analytics", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, "Voltar")
                    }
                },
            )
        },
    ) { inner ->
        Column(
            modifier = Modifier.fillMaxSize().padding(inner).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Analytics, null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            "Desempenho do perfil",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        AnalyticsMetric(Icons.Default.Visibility, "Views", compactCount(totalViews))
                        AnalyticsMetric(Icons.Default.Favorite, "Curtidas", compactCount(totalLikes))
                        AnalyticsMetric(Icons.Default.ChatBubble, "Comentários", compactCount(totalComments))
                        AnalyticsMetric(
                            Icons.Default.Analytics,
                            "Engaj.",
                            String.format(Locale("pt", "BR"), "%.1f%%", engagement),
                        )
                    }
                }
            }

            Text(
                "Top 3 vídeos",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
            )

            if (topVideos.isEmpty()) {
                Text(
                    "Publique vídeos para começar a acompanhar o desempenho.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                topVideos.forEachIndexed { index, video ->
                    AnalyticsVideoRow(
                        position = index + 1,
                        video = video,
                        onClick = {
                            video.userId?.let { onVideo(it, video.id) }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun AnalyticsMetric(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        Text(value, fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelLarge)
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun AnalyticsVideoRow(position: Int, video: SocialVideo, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                position.toString(),
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(end = 12.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    video.caption?.takeIf { it.isNotBlank() } ?: "Vídeo publicado",
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier.padding(top = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SmallMetric(Icons.Default.Visibility, compactCount(video.viewsCount))
                    SmallMetric(Icons.Default.Favorite, compactCount(video.likesCount ?: 0))
                    SmallMetric(Icons.Default.ChatBubble, compactCount(video.commentsCount ?: 0))
                    SmallMetric(Icons.Default.Share, compactCount(video.sharesCount))
                    SmallMetric(Icons.Default.Bookmark, compactCount(video.savesCount ?: 0))
                }
            }
        }
    }
}

@Composable
private fun SmallMetric(icon: androidx.compose.ui.graphics.vector.ImageVector, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 3.dp),
        )
    }
}

private fun compactCount(value: Int): String = when {
    value >= 1_000_000 -> String.format(Locale.US, "%.1fM", value / 1_000_000.0).replace(".0", "")
    value >= 1_000 -> String.format(Locale.US, "%.1fk", value / 1_000.0).replace(".0", "")
    else -> value.toString()
}
