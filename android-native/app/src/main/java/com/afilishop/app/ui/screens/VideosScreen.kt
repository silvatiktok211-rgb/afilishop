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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.afilishop.app.model.SocialVideo
import com.afilishop.app.ui.AfiliShopViewModel

@Composable
fun VideosScreen(viewModel: AfiliShopViewModel, padding: PaddingValues, onProfile: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    if (state.videos.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { Text("Nenhum vídeo publicado ainda.") }
        return
    }
    val pagerState = rememberPagerState(pageCount = { state.videos.size })
    VerticalPager(state = pagerState, modifier = Modifier.fillMaxSize().padding(padding)) { page -> VideoFeedItem(video = state.videos[page], viewModel = viewModel, onProfile = onProfile) }
}

@Composable
private fun VideoFeedItem(video: SocialVideo, viewModel: AfiliShopViewModel, onProfile: () -> Unit) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val player = remember(video.videoUrl) { ExoPlayer.Builder(context).build().apply { setMediaItem(MediaItem.fromUri(video.videoUrl)); prepare(); playWhenReady = true; repeatMode = ExoPlayer.REPEAT_MODE_ONE } }
    DisposableEffect(player) { onDispose { player.release() } }
    var liked by remember { mutableStateOf(false) }
    var showComments by remember { mutableStateOf(false) }
    var comment by remember { mutableStateOf("") }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(factory = { PlayerView(it).apply { useController = true; this.player = player } }, modifier = Modifier.fillMaxSize(), update = { it.player = player })
        Box(Modifier.fillMaxWidth().align(Alignment.BottomCenter).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .88f)))).padding(20.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { IconButton(onClick = onProfile) { Icon(Icons.Default.Person, "Perfil", tint = Color.White, modifier = Modifier.size(34.dp)) }; Text(video.profile?.displayName ?: "Criador AfiliShop", color = Color.White, style = MaterialTheme.typography.titleMedium) }
                    Spacer(Modifier.size(8.dp))
                    Text(video.caption ?: "Confira esta oferta no AfiliShop", color = Color.White, style = MaterialTheme.typography.bodyLarge)
                    if (showComments) {
                        state.videoComments.takeLast(5).forEach { Text(it.content, color = Color.White, modifier = Modifier.padding(vertical = 2.dp)) }
                        if (state.user != null) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(value = comment, onValueChange = { comment = it }, modifier = Modifier.weight(1f), label = { Text("Comentar") }, singleLine = true)
                                Button(onClick = { viewModel.addVideoComment(video.id, comment); comment = "" }) { Text("Enviar") }
                            }
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(onClick = { liked = !liked; viewModel.toggleVideoLike(video.id) }, enabled = state.user != null) { Icon(if (liked) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Curtir", tint = if (liked) Color(0xFFFF6A00) else Color.White) }
                    Text("${video.likesCount ?: 0}", color = Color.White, style = MaterialTheme.typography.labelSmall)
                    IconButton(onClick = { showComments = !showComments; if (showComments) viewModel.loadVideoComments(video.id) }) { Icon(Icons.Default.ChatBubbleOutline, "Comentar", tint = Color.White) }
                    IconButton(onClick = { context.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(android.content.Intent.EXTRA_TEXT, video.videoUrl) }, "Compartilhar vídeo")) }) { Icon(Icons.Default.Share, "Compartilhar", tint = Color.White) }
                }
            }
        }
    }
}
