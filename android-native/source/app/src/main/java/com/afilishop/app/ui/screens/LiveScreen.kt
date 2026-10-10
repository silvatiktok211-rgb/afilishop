package com.afilishop.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import coil3.compose.AsyncImage
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.LiveTv
import com.afilishop.app.ui.components.AfiliButton as Button
import com.afilishop.app.ui.components.AfiliCard as Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.afilishop.app.ui.components.AfiliTextField as OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.afilishop.app.ui.AfiliShopViewModel
import com.afilishop.app.ui.components.AgoraLiveView

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveScreen(viewModel: AfiliShopViewModel, padding: PaddingValues, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var selectedLiveId by remember { mutableStateOf<String?>(null) }
    var pendingLiveTitle by remember { mutableStateOf<String?>(null) }
    var permissionMessage by remember { mutableStateOf<String?>(null) }
    val livePermissions = remember {
        arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val requestedTitle = pendingLiveTitle
        pendingLiveTitle = null
        val allGranted = livePermissions.all { permission ->
            grants[permission] == true ||
                ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        }
        if (allGranted && requestedTitle != null) {
            viewModel.startLive(requestedTitle)
            title = ""
            permissionMessage = null
        } else {
            permissionMessage = "Permita câmera e microfone para iniciar a transmissão."
        }
    }
    LaunchedEffect(Unit) { viewModel.loadLives() }
    Scaffold(modifier = Modifier.padding(padding), topBar = { TopAppBar(title = { Text("Lives") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Voltar") } }) }) { inner ->
        LazyVerticalGrid(columns = GridCells.Adaptive(156.dp), modifier = Modifier.fillMaxSize().padding(inner).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 16.dp)) {
            if (state.user != null && state.activeLive == null) item(span = { GridItemSpan(maxLineSpan) }) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Começar uma live", style = MaterialTheme.typography.titleLarge)
                        OutlinedTextField(value = title, onValueChange = { title = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Título") }, singleLine = true)
                        Button(
                            onClick = {
                                val requestedTitle = title.trim()
                                val allGranted = livePermissions.all { permission ->
                                    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
                                }
                                if (allGranted) {
                                    viewModel.startLive(requestedTitle)
                                    title = ""
                                    permissionMessage = null
                                } else {
                                    pendingLiveTitle = requestedTitle
                                    permissionLauncher.launch(livePermissions)
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Iniciar live") }
                        permissionMessage?.let { message ->
                            Text(message, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
            state.activeLive?.let { active -> item(span = { GridItemSpan(maxLineSpan) }) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(active.live?.title ?: "Transmissão ao vivo", style = MaterialTheme.typography.titleLarge)
                        if (!active.appId.isNullOrBlank() && !active.channel.isNullOrBlank() && active.uid != null) AgoraLiveView(appId = active.appId, token = active.token, channel = active.channel, uid = active.uid, isBroadcaster = active.live?.hostId == state.user?.id, modifier = Modifier.fillMaxWidth().aspectRatio(9f / 13f).clip(RoundedCornerShape(16.dp)))
                        if (active.appId.isNullOrBlank() || active.channel.isNullOrBlank() || active.uid == null) {
                            Text("Não foi possível conectar à transmissão. Saia e tente entrar novamente.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            active.live?.id?.let { id -> Button(onClick = { viewModel.leaveLive(id) }, modifier = Modifier.weight(1f)) { Text("Sair") } }
                            active.live?.hostId?.let { host -> if (host == state.user?.id) Button(onClick = { active.live.id.let(viewModel::endLive) }, modifier = Modifier.weight(1f)) { Text("Encerrar") } }
                        }
                    }
                }
            } }
            if (state.liveRooms.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Text("Nenhuma live acontecendo agora.") }
            items(state.liveRooms, key = { it.id }) { room ->
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                        val cover = room.coverUrl ?: room.host?.avatarUrl
                        if (cover != null) AsyncImage(cover, room.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        else Icon(Icons.Default.LiveTv, null, Modifier.align(Alignment.Center).size(40.dp), tint = MaterialTheme.colorScheme.primary)
                        androidx.compose.material3.Surface(
                            modifier = Modifier.align(Alignment.TopStart).padding(10.dp),
                            shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.primary,
                        ) { Text("AO VIVO", Modifier.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary) }
                    }
                    Column(Modifier.padding(12.dp)) {
                        Text(room.title ?: "Live AfiliShop", style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("${room.viewerCount ?: 0} espectadores", style = MaterialTheme.typography.labelMedium)
                        Button(onClick = { selectedLiveId = room.id; viewModel.joinLive(room.id) }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp), enabled = state.activeLive == null) { Text("Entrar na live") }
                    }
                }
            }
            if (state.liveGifts.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) { Text("Presentes disponíveis", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 8.dp)) }
                items(state.liveGifts, key = { "gift-${it.id}" }, span = { GridItemSpan(maxLineSpan) }) { gift ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${gift.emoji ?: "Presente"}  ${gift.name} — ${gift.costPoints} pontos", Modifier.weight(1f).padding(end = 12.dp))
                        if (selectedLiveId != null) Button(onClick = { viewModel.sendLiveGift(selectedLiveId!!, gift.id) }) { Text("Enviar") }
                    }
                }
            }
            state.liveMessage?.let { item(span = { GridItemSpan(maxLineSpan) }) { Text(it, color = MaterialTheme.colorScheme.primary) } }
        }
    }
}

