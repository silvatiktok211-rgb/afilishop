package com.afilishop.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.afilishop.app.model.PhotoAlbum
import com.afilishop.app.model.SocialVideo

internal fun publicationCoverCandidates(video: SocialVideo): List<String> =
    listOf(video.coverUrl, video.thumbnailUrl, PhotoAlbum.fromVideoUrl(video.videoUrl)?.imageUrls?.firstOrNull(), video.videoUrl)
        .mapNotNull { it?.trim()?.takeIf { url -> url.startsWith("https://") || url.startsWith("http://") } }
        .distinct()

@Composable
private fun PublicationCover(video: SocialVideo, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val candidates = remember(video.coverUrl, video.thumbnailUrl, video.videoUrl) { publicationCoverCandidates(video) }
    var index by remember(candidates) { mutableIntStateOf(0) }
    Box(modifier.background(Color(0xFF262830)), contentAlignment = Alignment.Center) {
        Icon(Icons.Default.VideoLibrary, null, tint = Color(0xFF85858E), modifier = Modifier.size(32.dp))
        val candidate = candidates.getOrNull(index)
        if (candidate != null) {
            key(candidate) {
                AsyncImage(
                    model = remember(candidate, context) { ImageRequest.Builder(context).data(candidate).build() },
                    contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                    onError = { if (candidates.getOrNull(index) == candidate) index++ },
                )
            }
        } else {
            Text("Sem capa", color = Color.White.copy(alpha = .7f), fontSize = 11.sp,
                modifier = Modifier.align(Alignment.BottomCenter).padding(6.dp))
        }
    }
}

@Composable
internal fun SharePublicationScreen(
    videos: List<SocialVideo>,
    recipient: String,
    dark: Boolean,
    canSend: Boolean,
    onBack: () -> Unit,
    onSend: (SocialVideo) -> Unit,
    loading: Boolean = false,
    loadError: Boolean = false,
    onRetry: () -> Unit = {},
) {
    val background = if (dark) Color(0xFF101114) else Color(0xFFF6F7FA)
    val foreground = if (dark) Color.White else Color(0xFF17181C)
    val muted = foreground.copy(alpha = .62f)
    val orange = Color(0xFFFF7900)
    var query by rememberSaveable { mutableStateOf("") }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedVideo = videos.firstOrNull { it.id == selectedId }
    val visible = remember(videos, query) {
        val needle = query.trim()
        videos.filter { video ->
            needle.isEmpty() || listOf(video.caption, video.productTitle, video.profile?.displayName)
                .any { it?.contains(needle, ignoreCase = true) == true }
        }
    }
    Dialog(onDismissRequest = onBack, properties = DialogProperties(
        usePlatformDefaultWidth = false, dismissOnClickOutside = false, decorFitsSystemWindows = false,
    )) {
        Surface(color = background, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, "Voltar à conversa", tint = foreground)
                    }
                    Column(Modifier.weight(1f).padding(start = 4.dp)) {
                        Text("Compartilhar publicação", color = foreground, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text("Para: $recipient", color = muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                OutlinedTextField(
                    value = query, onValueChange = { query = it.take(120) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    singleLine = true, placeholder = { Text("Buscar publicação", color = muted) },
                    leadingIcon = { Icon(Icons.Default.Search, null, tint = muted) },
                    trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                        Icon(Icons.Default.Close, "Limpar busca", tint = muted)
                    } },
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = foreground, unfocusedTextColor = foreground,
                        focusedBorderColor = orange, unfocusedBorderColor = foreground.copy(alpha = .18f),
                        cursorColor = orange,
                    ),
                )
                Text("Minhas publicações", color = foreground, fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp))
                if (loading || loadError) {
                    Column(Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        if (loading) {
                            CircularProgressIndicator(color = orange)
                            Text("Carregando suas publicações…", color = muted, modifier = Modifier.padding(top = 12.dp))
                        } else {
                            Text("Não foi possível carregar seus vídeos.", color = foreground, textAlign = TextAlign.Center)
                            TextButton(onClick = onRetry) { Text("Tentar novamente", color = orange) }
                        }
                    }
                } else if (visible.isEmpty()) {
                    Column(Modifier.weight(1f).fillMaxWidth().padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Icon(Icons.Default.VideoLibrary, null, tint = muted, modifier = Modifier.size(48.dp))
                        Spacer(Modifier.height(12.dp))
                        Text(if (query.isBlank()) "Você ainda não tem publicações" else "Nenhuma publicação encontrada",
                            color = foreground, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        Text(if (query.isBlank()) "Publique um vídeo para poder compartilhá-lo aqui." else "Tente outro termo.",
                            color = muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 106.dp),
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(visible, key = { it.id }) { video ->
                            val chosen = video.id == selectedId
                            val shape = RoundedCornerShape(13.dp)
                            Column(Modifier.clip(shape).clickable(role = Role.RadioButton) {
                                selectedId = if (chosen) null else video.id
                            }.semantics { selected = chosen }) {
                                Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(shape)
                                    .border(if (chosen) 2.dp else 1.dp, if (chosen) orange else foreground.copy(alpha = .1f), shape)) {
                                    PublicationCover(video, Modifier.fillMaxSize())
                                    Icon(Icons.Default.PlayArrow, null, tint = Color.White,
                                        modifier = Modifier.align(Alignment.BottomStart).padding(7.dp)
                                            .background(Color.Black.copy(alpha = .55f), CircleShape).padding(3.dp).size(16.dp))
                                    Box(Modifier.align(Alignment.TopEnd).padding(7.dp).size(24.dp)
                                        .background(if (chosen) orange else Color.Black.copy(alpha = .45f), CircleShape)
                                        .border(1.5.dp, if (chosen) orange else Color.White, CircleShape),
                                        contentAlignment = Alignment.Center) {
                                        if (chosen) Icon(Icons.Default.Check, "Selecionado", tint = Color.White, modifier = Modifier.size(17.dp))
                                    }
                                }
                                Text(video.caption?.takeIf { it.isNotBlank() } ?: video.productTitle ?: "Publicação AfiliShop",
                                    color = foreground, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 2.dp, vertical = 5.dp))
                            }
                        }
                    }
                }
                HorizontalDivider(color = foreground.copy(alpha = .12f))
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text(if (selectedVideo == null) "Selecione uma publicação" else "1 publicação selecionada",
                        color = muted, fontSize = 13.sp)
                    PremiumActionButton(
                        label = "Enviar publicação", onClick = { selectedVideo?.let(onSend) },
                        modifier = Modifier.fillMaxWidth(), dark = dark, primary = true,
                        enabled = canSend && selectedVideo != null && !loading && !loadError, icon = Icons.Default.Send,
                    )
                }
            }
        }
    }
}
