package com.afilishop.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.afilishop.app.R
import com.afilishop.app.model.LiveRoom
import com.afilishop.app.ui.NativeLiveState
import com.afilishop.app.ui.components.ProfileFrameAvatar

internal val LiveEntryBackground = Color(0xFF0B0D0E)
internal val LiveEntrySurface = Color(0xFF15181B)
internal val LiveEntryOrange = Color(0xFFFF6A00)
internal val LiveEntrySecondary = Color(0xFFBCC1C9)
internal val LiveEntryBorder = Color(0xFF41464D)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LiveEntryTopBar(title: String, onBack: () -> Unit, enabled: Boolean = true, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(title = { Text(title, fontWeight = FontWeight.Bold) },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF111317), titleContentColor = Color.White),
        navigationIcon = { IconButton(onClick = onBack, enabled = enabled) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = Color.White)
        } }, actions = actions)
}

@Composable
internal fun LiveOrangeButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, busy: Boolean = false) {
    val shape = RoundedCornerShape(16.dp)
    Button(onClick = onClick, enabled = enabled, shape = shape,
        modifier = modifier.heightIn(min = 52.dp).background(
            if (enabled) Brush.horizontalGradient(listOf(Color(0xFFFF9400), Color(0xFFFF6200)))
            else Brush.horizontalGradient(listOf(Color(0xFF34383E), Color(0xFF34383E))), shape),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = Color.White,
            disabledContainerColor = Color.Transparent, disabledContentColor = LiveEntrySecondary)) {
        if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
        else Icon(Icons.Default.Videocam, null, Modifier.size(23.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun LiveLobbyScreen(
    state: NativeLiveState, isAdmin: Boolean, padding: PaddingValues,
    onBack: () -> Unit, onRefresh: () -> Unit, onPrepare: () -> Unit, onJoin: (String) -> Unit,
) {
    val canHost = isAdmin || state.eligibility?.canHost(isAdmin) == true
    Scaffold(modifier = Modifier.padding(padding), containerColor = LiveEntryBackground, contentColor = Color.White,
        topBar = { LiveEntryTopBar("Lives", onBack, actions = {
            IconButton(onClick = onRefresh, enabled = !state.loading && !state.roomsLoading) {
                Icon(Icons.Default.Refresh, "Atualizar lives", tint = LiveEntrySecondary)
            }
        }) }, contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)) { inner ->
        Box(Modifier.fillMaxSize().padding(inner), contentAlignment = Alignment.TopCenter) {
            LazyVerticalGrid(columns = GridCells.Adaptive(300.dp), modifier = Modifier.widthIn(max = 900.dp).fillMaxSize(),
                contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                        .background(Brush.horizontalGradient(listOf(LiveEntrySurface, Color(0xFF382315))))
                        .padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("Sua comunidade, ao vivo", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text("Seus achados. Sua conexão.", color = LiveEntrySecondary, style = MaterialTheme.typography.bodyMedium)
                                LiveOrangeButton("Criar minha live", onPrepare, Modifier.fillMaxWidth(), enabled = canHost && !state.busy)
                            }
                            Image(painterResource(R.drawable.afilishop_live_astronaut), null,
                                Modifier.width(88.dp).height(132.dp), contentScale = ContentScale.Fit)
                        }
                        if (!canHost) {
                            Text(when {
                                state.eligibility == null && state.loading -> "Consultando sua disponibilidade…"
                                state.eligibility == null -> "Não foi possível consultar sua liberação. Atualize para tentar novamente."
                                else -> "Para transmitir, alcance 500 seguidores ou receba uma liberação."
                            }, color = LiveEntrySecondary, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                val error = state.error ?: state.roomsError
                if (error != null) item(span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        Text(error, color = Color(0xFFFFB5A3), style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = onRefresh, enabled = !state.busy) { Text("Tentar novamente", color = LiveEntryOrange) }
                    }
                }
                if (state.busy) item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LinearProgressIndicator(Modifier.fillMaxWidth(), color = LiveEntryOrange)
                        Text("Entrando na live…", color = LiveEntrySecondary)
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("No ar agora", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Box(Modifier.size(7.dp).background(LiveEntryOrange, CircleShape))
                        Text("${state.rooms.size} ${if (state.rooms.size == 1) "live" else "lives"}",
                            color = LiveEntrySecondary, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                items(state.rooms, key = { it.id }) { room -> LiveDiscoveryCard(room, !state.busy) { onJoin(room.id) } }
                if (state.rooms.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 38.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        if (state.roomsLoading) CircularProgressIndicator(color = LiveEntryOrange)
                        else Icon(Icons.Default.Videocam, null, Modifier.size(44.dp), tint = LiveEntryOrange)
                        Text(if (state.roomsLoading) "Buscando transmissões…" else if (state.roomsError != null)
                            "Atualize para buscar transmissões." else "Nenhuma live no ar agora.", color = LiveEntrySecondary)
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Novas conexões começam aqui", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyLarge)
                        Text("Entre em uma live e participe da conversa.", color = LiveEntrySecondary, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveDiscoveryCard(room: LiveRoom, enabled: Boolean, onClick: () -> Unit) {
    Card(onClick = onClick, enabled = enabled && room.isLive, shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, LiveEntryBorder), colors = CardDefaults.cardColors(containerColor = LiveEntrySurface)) {
        Box(Modifier.fillMaxWidth().heightIn(min = 300.dp).aspectRatio(1f)) {
            val cover = room.coverUrl?.takeIf { it.isNotBlank() } ?: room.host?.avatarUrl
            if (cover != null) AsyncImage(cover, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Icon(Icons.Default.Videocam, null, Modifier.align(Alignment.Center).size(54.dp), tint = LiveEntryOrange)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .18f), Color.Transparent, Color.Black.copy(alpha = .95f)))))
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(9.dp), color = LiveEntryOrange) {
                    Text("AO VIVO", Modifier.padding(horizontal = 10.dp, vertical = 6.dp), color = Color.White,
                        style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.weight(1f))
                Surface(shape = RoundedCornerShape(20.dp), color = Color.Black.copy(alpha = .65f)) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Visibility, null, Modifier.size(16.dp), tint = Color.White)
                        Text("${(room.viewerCount ?: 0).coerceAtLeast(0)}", color = Color.White, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ProfileFrameAvatar(room.hostId, room.host?.avatarUrl, Modifier.size(48.dp), room.host?.displayName)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(room.host?.displayName ?: "Criador AfiliShop", color = Color.White, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                    Text(room.title?.takeIf { it.isNotBlank() } ?: "Ao vivo no AfiliShop", color = Color.White, fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("${(room.viewerCount ?: 0).coerceAtLeast(0)} assistindo", color = LiveEntrySecondary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
