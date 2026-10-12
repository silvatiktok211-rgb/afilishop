package com.afilishop.app.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import coil3.compose.AsyncImage
import com.afilishop.app.BuildConfig
import com.afilishop.app.model.*
import com.afilishop.app.ui.*
import com.afilishop.app.ui.components.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveScreen(viewModel: AfiliShopViewModel, padding: PaddingValues, onBack: () -> Unit) {
    val account by viewModel.uiState.collectAsStateWithLifecycle()
    val controller = viewModel.liveController
    val live by controller.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var title by rememberSaveable { mutableStateOf("") }
    var pendingTitle by rememberSaveable { mutableStateOf<String?>(null) }
    var permissionError by remember { mutableStateOf<String?>(null) }
    DisposableEffect(controller, context) {
        onDispose { if (context.liveActivity()?.isChangingConfigurations != true) controller.leaveWhenHidden() }
    }
    val permissions = remember { arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val requested = pendingTitle
        pendingTitle = null
        if (permissions.all { result[it] == true || ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }) {
            requested?.let { controller.enter(title = it) }
            permissionError = null
        } else permissionError = "Permita câmera e microfone para transmitir. Você pode continuar assistindo às lives."
    }
    LaunchedEffect(account.user?.id, lifecycle) {
        controller.load()
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            controller.refreshActive()
            while (true) {
                if (controller.state.value.active == null) controller.load()
                delay(15_000)
            }
        }
    }
    if (live.active?.live != null) {
        LiveRoomContent(live, account.user?.id, controller)
        return
    }
    Scaffold(
        modifier = Modifier.padding(padding),
        topBar = { TopAppBar(title = { Text("Lives", fontWeight = FontWeight.Bold) }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Voltar") } }, actions = { IconButton(onClick = { controller.load(force = true) }, enabled = !live.loading) { Icon(Icons.Default.Refresh, "Atualizar lives") } }) },
    ) { inner ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(150.dp), modifier = Modifier.fillMaxSize().padding(inner).imePadding(),
            contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer), shape = RoundedCornerShape(24.dp)) {
                    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Default.LiveTv, null, tint = MaterialTheme.colorScheme.primary)
                            Text("Sua comunidade, ao vivo", style = MaterialTheme.typography.titleLarge)
                        }
                        if (live.eligibility?.canHost(account.isAdmin) == true || account.isAdmin) {
                            Text("Compartilhe seus achados e converse com quem acompanha você.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            AfiliTextField(title, { title = it.take(120) }, Modifier.fillMaxWidth(), label = { Text("Título da live (opcional)") }, singleLine = true, enabled = !live.busy)
                            AfiliButton(onClick = {
                                permissionError = null
                                if (permissions.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }) controller.enter(title = title)
                                else { pendingTitle = title; launcher.launch(permissions) }
                            }, modifier = Modifier.fillMaxWidth(), enabled = !live.busy) {
                                if (live.busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                else Icon(Icons.Default.Videocam, null)
                                Spacer(Modifier.width(8.dp)); Text(if (live.busy) "Preparando…" else "Iniciar live")
                            }
                        } else if (live.loading && live.eligibility == null) {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                            Text("Consultando sua disponibilidade…", style = MaterialTheme.typography.bodySmall)
                        } else {
                            Text("Para transmitir, alcance 500 seguidores ou receba uma liberação. Você pode assistir às lives disponíveis.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            live.eligibility?.let { Text("${it.followers} / 500 seguidores", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge) }
                        }
                        permissionError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
            live.error?.let { message -> item(span = { GridItemSpan(maxLineSpan) }) {
                Text(message, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(8.dp))
            } }
            item(span = { GridItemSpan(maxLineSpan) }) { Text("No ar agora", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp)) }
            if (live.rooms.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Default.LiveTv, null, Modifier.size(42.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(if (live.loading) "Buscando transmissões…" else "Nenhuma live no ar agora.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(live.rooms, key = { it.id }) { room ->
                Card(onClick = { controller.enter(liveId = room.id) }, enabled = !live.busy, shape = RoundedCornerShape(20.dp)) {
                    Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                        val image = room.coverUrl ?: room.host?.avatarUrl
                        if (image != null) AsyncImage(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        else Icon(Icons.Default.LiveTv, null, Modifier.align(Alignment.Center).size(40.dp), tint = MaterialTheme.colorScheme.primary)
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .9f)))))
                        Surface(Modifier.align(Alignment.TopStart).padding(10.dp), shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.primary) { Text("AO VIVO", Modifier.padding(6.dp), style = MaterialTheme.typography.labelSmall) }
                        Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
                            Text(room.title ?: "Live AfiliShop", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(room.host?.displayName ?: "Criador AfiliShop", color = Color.White.copy(alpha = .8f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${room.viewerCount ?: 0} assistindo", color = Color.White, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LiveRoomContent(state: NativeLiveState, userId: String?, controller: LiveSessionController) {
    val session = state.active ?: return
    val room = session.live ?: return
    val isHost = room.hostId == userId
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mic by rememberSaveable(room.id) { mutableStateOf(true) }
    var camera by rememberSaveable(room.id) { mutableStateOf(true) }
    var cameraSwitch by remember(room.id) { mutableIntStateOf(0) }
    var message by rememberSaveable(room.id) { mutableStateOf("") }
    var status by remember(room.id) { mutableStateOf<String?>("Conectando à live…") }
    var confirmEnd by remember(room.id) { mutableStateOf(false) }
    var giftSheet by remember(room.id) { mutableStateOf(false) }
    var selectedGift by remember(room.id) { mutableStateOf<LiveGift?>(null) }
    var heart by remember(room.id) { mutableIntStateOf(0) }
    val heartProgress = remember(room.id) { Animatable(1f) }
    val chatScroll = rememberLazyListState()
    val keyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    fun leave() { if (isHost && !state.ended) confirmEnd = true else controller.leave() }
    fun send() { if (controller.sendChat(message)) message = "" }
    BackHandler { leave() }
    LaunchedEffect(heart) { if (heart > 0) { heartProgress.snapTo(0f); heartProgress.animateTo(1f, tween(1100)) } }
    LaunchedEffect(state.chat.lastOrNull()?.id) { if (chatScroll.firstVisibleItemIndex <= 1) chatScroll.animateScrollToItem(0) }
    LaunchedEffect(state.sendingGift) { if (!state.sendingGift && selectedGift != null && state.error == null) selectedGift = null }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val availableHeight = maxHeight
        if (!state.ended && session.appId != null && session.channel != null && session.uid != null) {
            AgoraLiveView(session.appId, session.token, session.channel, session.uid, isHost, Modifier.fillMaxSize(), mic, camera, cameraSwitch, onStatus = { status = it })
        }
        if (isHost && !camera) Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) { Icon(Icons.Default.VideocamOff, "Câmera desligada", tint = Color.White.copy(alpha = .5f), modifier = Modifier.size(60.dp)) }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .6f), Color.Transparent, Color.Transparent, Color.Black.copy(alpha = .85f)))))
        if (!isHost && !state.ended) Box(Modifier.fillMaxSize().pointerInput(room.id) { detectTapGestures(onDoubleTap = { controller.like(); heart++ }) })
        if (heartProgress.value < 1f) Icon(Icons.Default.Favorite, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.align(Alignment.Center).size(80.dp).graphicsLayer { translationY = -240 * heartProgress.value; alpha = 1 - heartProgress.value })
        state.effects.firstOrNull()?.let { effect -> key(effect.id) { LiveEffectOverlay(effect, onFinished = { controller.effectFinished(effect.id) }) } }
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 12.dp, vertical = 6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(modifier = Modifier.weight(1f), shape = RoundedCornerShape(28.dp), color = Color.Black.copy(alpha = .45f)) {
                    Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ProfileFrameAvatar(room.hostId, room.host?.avatarUrl, Modifier.size(38.dp), displayName = room.host?.displayName)
                        Column(Modifier.weight(1f)) {
                            Text(room.host?.displayName ?: if (isHost) "Você" else "Criador AfiliShop", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("AO VIVO · ${room.viewerCount ?: 0} assistindo", color = Color.White.copy(alpha = .75f), fontSize = 10.sp, maxLines = 1)
                        }
                    }
                }
                if (!isHost && !state.following) FilledTonalIconButton(onClick = controller::follow, enabled = !state.followingBusy) { Icon(Icons.Default.PersonAdd, "Seguir criador") }
                IconButton(onClick = { leave() }, enabled = !state.busy) { Icon(Icons.Default.Close, if (isHost) "Encerrar live" else "Sair da live", tint = Color.White) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = CircleShape, color = Color.Black.copy(alpha = .4f)) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Favorite, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(" ${room.totalLikes + state.pendingLikes}", color = Color.White, style = MaterialTheme.typography.labelMedium)
                    }
                }
                Spacer(Modifier.weight(1f))
                state.recentViewers.take(3).forEach { person -> ProfileFrameAvatar(person.id, person.avatarUrl, Modifier.size(28.dp), displayName = person.displayName) }
            }
            Text(room.title ?: "Live AfiliShop", Modifier.padding(top = 8.dp), color = Color.White.copy(alpha = .8f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (status != null && !state.ended) Surface(Modifier.padding(top = 10.dp), color = Color.Black.copy(alpha = .6f), shape = RoundedCornerShape(12.dp)) { Text(status.orEmpty(), Modifier.padding(12.dp), color = Color.White, fontSize = 12.sp) }
            Spacer(Modifier.weight(1f))
            state.chatError?.let { TextButton(onClick = controller::refreshActive) { Text("$it Toque para atualizar.", color = Color.White) } }
            val chatHeight = (availableHeight * if (keyboardOpen) .22f else .28f).coerceIn(80.dp, 220.dp)
            if (!state.ended) LazyColumn(Modifier.fillMaxWidth().heightIn(max = chatHeight), state = chatScroll, reverseLayout = true, verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
                items(state.chat.asReversed(), key = { it.id }) { event ->
                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        ProfileFrameAvatar(event.userId, event.person?.avatarUrl, Modifier.size(28.dp), displayName = event.person?.displayName)
                        Column(Modifier.weight(1f)) {
                            Text(event.person?.displayName ?: "Participante", color = if (event.userId == room.hostId) MaterialTheme.colorScheme.primary else Color(0xFFFFC586), fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            Text(event.text, color = Color.White.copy(alpha = if (event.pending) .6f else .95f), fontSize = 13.sp)
                            if (event.failed) Text("Falhou · tocar para reenviar", color = Color(0xFFFFB4AB), fontSize = 11.sp, modifier = Modifier.clickable { controller.sendChat(event.text, event.id) }.padding(vertical = 6.dp))
                        }
                    }
                }
            }
            if (chatScroll.firstVisibleItemIndex > 1) TextButton(onClick = { scope.launch { chatScroll.animateScrollToItem(0) } }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("↓ Mensagens recentes", color = Color.White) }
            state.error?.let { Surface(color = Color(0xFF612D20), shape = RoundedCornerShape(12.dp)) { Text(it, Modifier.padding(12.dp).fillMaxWidth(), color = Color.White, fontSize = 12.sp) } }
            if (state.ended) {
                Text("Esta live foi encerrada", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                AfiliButton(controller::leave, Modifier.fillMaxWidth().padding(top = 16.dp), enabled = !state.busy) { Text("Voltar às lives") }
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(message, { message = it.take(300) }, Modifier.weight(1f), placeholder = { Text("Enviar mensagem…", fontSize = 13.sp) }, shape = RoundedCornerShape(28.dp), maxLines = 3,
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedContainerColor = Color.Black.copy(alpha = .4f), unfocusedContainerColor = Color.Black.copy(alpha = .4f), unfocusedPlaceholderColor = Color.White.copy(alpha = .65f), focusedPlaceholderColor = Color.White.copy(alpha = .65f)),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { send() }), enabled = !state.busy)
                    FilledIconButton(onClick = { send() }, enabled = message.isNotBlank() && !state.busy && state.chat.count { it.pending } < 3) { Icon(Icons.Default.Send, "Enviar mensagem") }
                }
                if (!keyboardOpen) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    if (isHost) {
                        IconButton(onClick = { mic = !mic }) { Icon(if (mic) Icons.Default.Mic else Icons.Default.MicOff, if (mic) "Desligar microfone" else "Ligar microfone", tint = if (mic) Color.White else Color(0xFFFFB4AB)) }
                        IconButton(onClick = { camera = !camera }) { Icon(if (camera) Icons.Default.Videocam else Icons.Default.VideocamOff, if (camera) "Desligar câmera" else "Ligar câmera", tint = Color.White) }
                        IconButton(onClick = { cameraSwitch++ }, enabled = camera) { Icon(Icons.Default.Cameraswitch, "Alternar câmera", tint = Color.White) }
                    } else {
                        IconButton(onClick = { controller.like(); heart++ }) { Icon(Icons.Default.Favorite, "Curtir live", tint = MaterialTheme.colorScheme.primary) }
                        val rose = state.gifts.firstOrNull { it.name.contains("rosa", true) || it.name.contains("rose", true) }
                        if (rose != null) TextButton(onClick = { selectedGift = rose; giftSheet = true }, enabled = !state.sendingGift) { Text("🌹", fontSize = 24.sp) }
                        IconButton(onClick = { giftSheet = true }) { Icon(Icons.Default.CardGiftcard, "Enviar presente", tint = Color.White) }
                    }
                    IconButton(onClick = {
                        val url = "${BuildConfig.API_BASE_URL.trimEnd('/')}/lives"
                        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, "${room.title ?: "Live AfiliShop"}\n$url") }, "Compartilhar live"))
                    }) { Icon(Icons.Default.Share, "Compartilhar live", tint = Color.White) }
                    if (isHost) TextButton(onClick = { confirmEnd = true }, enabled = !state.busy) { Text("Encerrar", color = Color(0xFFFFB4AB)) }
                }
            }
        }
    }
    if (confirmEnd) AlertDialog(onDismissRequest = { if (!state.busy) confirmEnd = false }, title = { Text("Encerrar transmissão?") }, text = { Text("A live será encerrada para todos os espectadores.") }, confirmButton = { TextButton(onClick = { confirmEnd = false; controller.leave() }, enabled = !state.busy) { Text("Encerrar live") } }, dismissButton = { TextButton(onClick = { confirmEnd = false }) { Text("Continuar") } })
    if (giftSheet && !state.ended) ModalBottomSheet(onDismissRequest = { giftSheet = false; selectedGift = null }) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Presentes", style = MaterialTheme.typography.titleLarge)
            Text("Escolha um presente para apoiar ${room.host?.displayName ?: "o criador"}.", style = MaterialTheme.typography.bodyMedium)
            if (state.gifts.isEmpty()) Text("Nenhum presente disponível agora.", Modifier.padding(vertical = 24.dp))
            LazyVerticalGrid(GridCells.Adaptive(82.dp), Modifier.fillMaxWidth().heightIn(max = 300.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.gifts, key = { it.id }) { gift ->
                    Surface(onClick = { selectedGift = gift }, enabled = !state.sendingGift, shape = RoundedCornerShape(16.dp), color = if (selectedGift?.id == gift.id) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            if (gift.imageUrl != null) AsyncImage(gift.imageUrl, null, Modifier.size(42.dp), contentScale = ContentScale.Fit) else Text(gift.emoji ?: "🎁", fontSize = 28.sp)
                            Text(gift.name, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${gift.costPoints} pts", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            selectedGift?.let { gift -> AfiliButton(onClick = { controller.sendGift(gift) }, modifier = Modifier.fillMaxWidth(), enabled = !state.sendingGift) { Text(if (state.sendingGift) "Enviando…" else "Enviar ${gift.name} · ${gift.costPoints} pontos") } }
        }
    }
}

private tailrec fun Context.liveActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.liveActivity()
    else -> null
}
