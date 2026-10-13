package com.afilishop.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.afilishop.app.model.LiveRoom

/** Discovery only: joining, camera permissions and viewer membership belong to LiveScreen. */
@Composable
internal fun FeedLiveCard(room: LiveRoom, onEnter: (String) -> Unit, onOtherLives: () -> Unit) {
    val orange = Color(0xFFFF6A00)
    val hostName = room.host?.displayName?.takeIf { it.isNotBlank() } ?: "Criador AfiliShop"
    Box(Modifier.fillMaxSize().background(Color(0xFF0B0D0E))) {
        val cover = room.coverUrl?.takeIf { it.isNotBlank() } ?: room.host?.avatarUrl
        if (cover != null) AsyncImage(cover, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Icon(Icons.Default.Videocam, null, Modifier.align(Alignment.Center).size(80.dp), tint = orange.copy(alpha = .35f))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
            Color.Black.copy(alpha = .35f), Color.Black.copy(alpha = .1f), Color.Black.copy(alpha = .92f),
        ))))
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
            .padding(top = 66.dp, start = 20.dp, end = 20.dp, bottom = 20.dp)) {
            Column(Modifier.align(Alignment.BottomCenter).widthIn(max = 520.dp).fillMaxWidth()
                .verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(shape = RoundedCornerShape(9.dp), color = if (room.isLive) orange else Color(0xFF343941)) {
                        Text(if (room.isLive) "AO VIVO" else "ENCERRADA", Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                            color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                    if (room.isLive) {
                        Icon(Icons.Default.Visibility, null, Modifier.size(18.dp), tint = Color.White)
                        Text("${(room.viewerCount ?: 0).coerceAtLeast(0)} assistindo", color = Color.White,
                            style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ProfileFrameAvatar(room.hostId, room.host?.avatarUrl, Modifier.size(52.dp), hostName)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(hostName, color = Color.White, style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (room.isLive) "Transmitindo agora" else "Esta transmissão terminou",
                            color = Color(0xFFCED1D5), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Text(room.title?.takeIf { it.isNotBlank() } ?: "Ao vivo no AfiliShop", color = Color.White,
                    style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                    maxLines = 3, overflow = TextOverflow.Ellipsis)
                AfiliButton(onClick = { if (room.isLive) onEnter(room.id) else onOtherLives() },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = orange, contentColor = Color.White)) {
                    Icon(Icons.Default.Videocam, null, Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (room.isLive) "Entrar na live" else "Ver outras lives", fontWeight = FontWeight.SemiBold)
                }
                Row(Modifier.align(Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.KeyboardArrowUp, null, Modifier.size(20.dp), tint = Color(0xFFCED1D5))
                    Text("Deslize para continuar nos vídeos", color = Color(0xFFCED1D5), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
