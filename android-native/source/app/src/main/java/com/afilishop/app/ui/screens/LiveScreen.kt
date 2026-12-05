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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.afilishop.app.ui.AfiliShopViewModel
import com.afilishop.app.ui.components.AgoraLiveView
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private const val LIVE_LIST_REFRESH_MS = 60_000L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveScreen(viewModel: AfiliShopViewModel, padding: PaddingValues, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    val lifecycleOwner = LocalLifecycleOwner.current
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
    LaunchedEffect(viewModel) { viewModel.loadLiveGifts() }
    LaunchedEffect(viewModel, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                viewModel.refreshLiveRooms()
                delay(LIVE_LIST_REFRESH_MS)
            }
        }
    }
    Scaffold(modifier = Modifier.padding(padding), topBar = { TopAppBar(title = { Text("Lives") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Voltar") } }) }) { inner ->
        LazyColumn(Modifier.fillMaxSize().padding(inner).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 16.dp)) {
            if (state.user != null) item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), modifier = Modifier.fillMaxWidth()) {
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
            state.activeLive?.let { active -> item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Sessão ativa", style = MaterialTheme.typography.titleLarge)
                        Text("Canal: ${active.channel ?: "—"}")
                        if (!active.appId.isNullOrBlank() && !active.channel.isNullOrBlank() && active.uid != null) AgoraLiveView(appId = active.appId, token = active.token, channel = active.channel, uid = active.uid, isBroadcaster = active.live?.hostId == state.user?.id, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
                        Text(if (active.token.isNullOrBlank()) "Token Agora pendente de configuração server-side." else "Token Agora emitido com segurança.")
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            active.live?.let { room ->
                                val isHost = room.hostId == state.user?.id && state.user != null
                                Button(
                                    onClick = { if (isHost) viewModel.endLive(room.id) else viewModel.leaveLive(room.id) },
                                    modifier = Modifier.weight(1f),
                                ) { Text(if (isHost) "Encerrar" else "Sair") }
                            }
                        }
                    }
                }
            } }
            if (state.liveRooms.isEmpty()) item { Text("Nenhuma live acontecendo agora.") }
            items(state.liveRooms, key = { it.id }) { room ->
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(16.dp)) {
                        Icon(Icons.Default.LiveTv, null, tint = MaterialTheme.colorScheme.primary)
                        Text(room.title ?: "Live AfiliShop", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 8.dp))
                        Text("${room.viewerCount ?: 0} espectadores", style = MaterialTheme.typography.labelMedium)
                        Button(onClick = { viewModel.joinLive(room.id) }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp), enabled = state.activeLive == null) { Text("Entrar na live") }
                    }
                }
            }
            if (state.liveGifts.isNotEmpty()) {
                item { Text("Presentes disponíveis", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 8.dp)) }
                items(state.liveGifts, key = { it.id }) { gift ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${gift.emoji ?: "Presente"}  ${gift.name} — ${gift.costPoints} pontos")
                        state.activeLive?.live?.let { room ->
                            Button(onClick = { viewModel.sendLiveGift(room.id, gift.id) }) { Text("Enviar") }
                        }
                    }
                }
            }
            state.liveMessage?.let { item { Text(it, color = MaterialTheme.colorScheme.primary) } }
        }
    }
}

