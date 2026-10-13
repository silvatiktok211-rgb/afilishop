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
fun LiveScreen(viewModel: AfiliShopViewModel, padding: PaddingValues, onBack: () -> Unit, initialLiveId: String? = null) {
    val account by viewModel.uiState.collectAsStateWithLifecycle()
    val controller = viewModel.liveController
    val live by controller.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var title by rememberSaveable { mutableStateOf("") }
    var pendingTitle by rememberSaveable { mutableStateOf<String?>(null) }
    var permissionError by remember { mutableStateOf<String?>(null) }
    var requestedEntry by rememberSaveable(initialLiveId, account.user?.id) { mutableStateOf(false) }
    var enteredRequestedRoom by rememberSaveable(initialLiveId, account.user?.id) { mutableStateOf(false) }
    LaunchedEffect(initialLiveId, account.user?.id) {
        if (!initialLiveId.isNullOrBlank() && !requestedEntry) {
            requestedEntry = true
            controller.enter(liveId = initialLiveId)
        }
    }
    LaunchedEffect(initialLiveId, live.active?.live?.id, live.busy) {
        if (initialLiveId != null && live.active?.live?.id == initialLiveId) enteredRequestedRoom = true
        else if (enteredRequestedRoom && live.active == null && !live.busy) onBack()
    }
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
        topBar = { TopAppBar(title = { Text("Lives", fontWeight = FontWeight.Bold) }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Voltar") } }, actions = { IconButton(onClick = { controller.load(force = true) }, enabled = !live.loading && !live.roomsLoading) { Icon(Icons.Default.Refresh, "Atualizar lives") } }) },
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
            live.roomsError?.let { message -> item(span = { GridItemSpan(maxLineSpan) }) {
                Text(message, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(8.dp))
            } }
            if (initialLiveId != null && live.busy) item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("Entrando na live…", style = MaterialTheme.typography.bodyMedium)
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) { Text("No ar agora", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp)) }
            if (live.rooms.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Default.LiveTv, null, Modifier.size(42.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(if (live.roomsLoading) "Buscando transmissões…" else if (live.roomsError != null) "Atualize para buscar transmissões." else "Nenhuma live no ar agora.", color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    var mic by rememberSaveable(room.id) { mutableStateOf(true) }
    var camera by rememberSaveable(room.id) { mutableStateOf(true) }
    var quality by rememberSaveable(room.id) { mutableStateOf(LiveVideoQuality.BALANCED) }
    var showEntrances by rememberSaveable(room.id) { mutableStateOf(true) }
    var showGifts by rememberSaveable(room.id) { mutableStateOf(true) }
    var effectSound by rememberSaveable(room.id) { mutableStateOf(true) }
    var keepAwake by rememberSaveable(room.id) { mutableStateOf(true) }
    var cameraSwitch by remember(room.id) { mutableIntStateOf(0) }
    var message by rememberSaveable(room.id) { mutableStateOf("") }
    var status by remember(room.id) { mutableStateOf<String?>("Conectando à live…") }
    var confirmEnd by remember(room.id) { mutableStateOf(false) }
    var giftSheet by remember(room.id) { mutableStateOf(false) }
    var giftInitial by remember(room.id) { mutableStateOf<String?>(null) }
    var settings by remember(room.id) { mutableStateOf(false) }
    var audience by remember(room.id) { mutableStateOf(false) }
    var elapsed by remember(room.id) { mutableStateOf("00:00") }
    var heart by remember(room.id) { mutableIntStateOf(0) }
    val heartProgress = remember(room.id) { Animatable(1f) }
    val chatScroll = rememberLazyListState()
    val keyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    fun leave() { if (isHost && !state.ended) confirmEnd = true else controller.leave() }
    fun send() { if (controller.sendChat(message)) message = "" }
    fun dismissKeyboard() { focus.clearFocus(); keyboard?.hide() }
    fun openGifts(id: String? = null) { dismissKeyboard(); controller.clearError(); giftInitial = id; giftSheet = true }
    fun share() {
        val url = "${BuildConfig.API_BASE_URL.trimEnd('/')}/lives"
        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, "${room.title ?: "Live AfiliShop"}\n$url") }, "Compartilhar live"))
    }
    BackHandler { if (keyboardOpen) dismissKeyboard() else leave() }
    KeepLiveScreenAwake(keepAwake && !state.ended)
    LaunchedEffect(heart) { if (heart > 0) { heartProgress.snapTo(0f); heartProgress.animateTo(1f, tween(1100)) } }
    LaunchedEffect(state.chat.lastOrNull()?.id) { if (chatScroll.firstVisibleItemIndex <= 1) chatScroll.animateScrollToItem(0) }
    LaunchedEffect(state.giftReceipt?.id) { if (state.giftReceipt != null) { delay(4_000); controller.clearGiftReceipt() } }
    LaunchedEffect(room.startedAt, lifecycle, state.ended) {
        val start = runCatching { java.time.Instant.parse(room.startedAt).toEpochMilli() }.getOrNull()
        if (start != null && !state.ended) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val seconds = ((System.currentTimeMillis() - start) / 1_000).coerceAtLeast(0)
                elapsed = if (seconds < 3600) "%02d:%02d".format(seconds / 60, seconds % 60) else "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60)
                delay(1_000)
            }
        }
    }
    val effect = state.effects.firstOrNull()
    val displayEffect = effect != null && !state.ended && !keyboardOpen && if (effect.welcome) showEntrances else showGifts
    LaunchedEffect(effect?.id, displayEffect) { if (effect != null && !displayEffect) controller.effectFinished(effect.id) }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val compact = keyboardOpen || maxHeight < 420.dp
        val showQuickRose = maxWidth >= 360.dp
        if (!state.ended && session.appId != null && session.channel != null && session.uid != null) {
            AgoraLiveView(session.appId, session.token, session.channel, session.uid, isHost, Modifier.fillMaxSize(), mic, camera, cameraSwitch, onStatus = { status = it }, quality = quality)
        }
        if (isHost && !camera) Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) { Icon(Icons.Default.VideocamOff, "Câmera desligada", tint = Color.White.copy(alpha = .5f), modifier = Modifier.size(60.dp)) }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .65f), Color.Transparent, Color.Transparent, Color.Black.copy(alpha = .85f)))))
        if (!isHost && !state.ended) Box(Modifier.fillMaxSize().pointerInput(room.id) { detectTapGestures(onDoubleTap = { controller.like(); heart++ }) })
        if (heartProgress.value < 1f) Icon(Icons.Default.Favorite, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.align(Alignment.Center).size(80.dp).graphicsLayer { translationY = -240 * heartProgress.value; alpha = 1 - heartProgress.value })
        if (displayEffect && effect != null) key(effect.id) { LiveEffectOverlay(effect, onFinished = { controller.effectFinished(effect.id) }, soundOn = effectSound) }
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 12.dp, vertical = 4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Surface(Modifier.weight(1f), shape = RoundedCornerShape(28.dp), color = Color.Black.copy(alpha = .5f)) {
                    Row(Modifier.padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LiveProfileAvatar(room.hostId, room.host?.avatarUrl, room.host?.displayName, 36.dp)
                        Column(Modifier.weight(1f)) {
                            Text(room.host?.displayName ?: if (isHost) "Você" else "Criador AfiliShop", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (state.ended) "ENCERRADA" else "AO VIVO", color = Color(0xFFFFAE80), fontWeight = FontWeight.Bold, fontSize = 10.sp)
                        }
                    }
                }
                if (!isHost && !state.following && !state.ended) IconButton(onClick = controller::follow, enabled = !state.followingBusy) { Icon(Icons.Default.PersonAdd, "Seguir criador", tint = Color.White) }
                if (isHost && !state.ended) IconButton(onClick = { dismissKeyboard(); settings = true }) { Icon(Icons.Default.Tune, "Controles do criador", tint = Color.White) }
                IconButton(onClick = { leave() }, enabled = !state.busy) { Icon(Icons.Default.Close, if (isHost) "Encerrar live" else "Sair da live", tint = Color.White) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(onClick = { dismissKeyboard(); audience = true }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), shape = RoundedCornerShape(18.dp), color = Color.Black.copy(alpha = .55f)) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Visibility, null, Modifier.size(18.dp), tint = Color(0xFFFFAE80))
                        Text(room.viewerCount?.let { liveNumber(it.coerceAtLeast(0)) } ?: "—", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("assistindo", color = Color.White.copy(alpha = .8f), fontSize = 11.sp, modifier = Modifier.weight(1f), maxLines = 1)
                        Icon(Icons.Default.ChevronRight, null, Modifier.size(16.dp), tint = Color.White)
                    }
                }
                Surface(shape = RoundedCornerShape(16.dp), color = Color.Black.copy(alpha = .5f)) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Favorite, null, Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(" ${liveNumber(room.totalLikes + state.pendingLikes)}", color = Color.White, style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (!compact) Text(elapsed, color = Color.White.copy(alpha = .85f), fontSize = 11.sp)
            }
            if (!compact) Text(room.title ?: "Live AfiliShop", Modifier.padding(top = 6.dp), color = Color.White.copy(alpha = .85f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (status != null && !state.ended) Text(status.orEmpty(), Modifier.padding(vertical = 4.dp), color = Color.White, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // Only the scrollable chat gives up height to the keyboard. Photos keep their diameter.
            Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Bottom) {
                LiveEntranceBanner(state.entranceNotices.firstOrNull(), !compact && showEntrances && !state.ended, controller::entranceFinished)
                state.chatError?.let { Text(it, Modifier.clickable { controller.refreshActive() }.padding(vertical = 6.dp), color = Color(0xFFFFD0B8), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                if (!state.ended) LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 280.dp), state = chatScroll, reverseLayout = true, verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
                    items(state.chat.asReversed(), key = { it.id }) { event ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            LiveProfileAvatar(event.userId, event.person?.avatarUrl, event.person?.displayName)
                            Column(Modifier.weight(1f).background(Color.Black.copy(alpha = if (event.kind == LiveEventKind.CHAT) .32f else .16f), RoundedCornerShape(14.dp)).padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(event.person?.displayName ?: "Participante", Modifier.weight(1f, fill = false), color = Color(0xFFFFC586), fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (event.userId == room.hostId) Text("CRIADOR", color = Color(0xFFFFC586), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                }
                                Text(event.text, color = Color.White.copy(alpha = if (event.pending) .65f else .95f), fontSize = 13.sp)
                                if (event.failed) Text("Falhou · tocar para reenviar", color = Color(0xFFFFB4AB), fontSize = 11.sp, modifier = Modifier.clickable { controller.sendChat(event.text, event.id) }.padding(vertical = 4.dp))
                            }
                        }
                    }
                }
                if (!state.ended && chatScroll.firstVisibleItemIndex > 1) TextButton(onClick = { scope.launch { chatScroll.animateScrollToItem(0) } }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("↓ Mensagens recentes", color = Color.White) }
            }
            if (!giftSheet) {
                state.error?.let { Text(it, Modifier.fillMaxWidth().padding(vertical = 6.dp), color = Color(0xFFFFB4AB), fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                state.giftReceipt?.let { Text("✓ ${it.name} ×${it.quantity} enviado!", Modifier.padding(vertical = 4.dp), color = Color(0xFFFFC586), fontSize = 12.sp) }
            }
            if (state.ended) {
                Text("Esta live foi encerrada", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                AfiliButton(controller::leave, Modifier.fillMaxWidth().padding(top = 12.dp), enabled = !state.busy) { Text("Voltar às lives") }
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(message, { message = it.take(300) }, Modifier.weight(1f), placeholder = { Text("Enviar mensagem…", fontSize = 13.sp) }, shape = RoundedCornerShape(28.dp), maxLines = 2,
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedContainerColor = Color.Black.copy(alpha = .5f), unfocusedContainerColor = Color.Black.copy(alpha = .5f), unfocusedPlaceholderColor = Color.White.copy(alpha = .65f), focusedPlaceholderColor = Color.White.copy(alpha = .65f)),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { send() }), enabled = !state.busy)
                    FilledIconButton(onClick = { send() }, enabled = message.isNotBlank() && !state.busy && state.chat.count { it.pending } < 3) { Icon(Icons.Default.Send, "Enviar mensagem") }
                }
                if (!keyboardOpen) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    if (isHost) {
                        IconButton(onClick = { mic = !mic }) { Icon(if (mic) Icons.Default.Mic else Icons.Default.MicOff, if (mic) "Desligar microfone" else "Ligar microfone", tint = if (mic) Color.White else Color(0xFFFFB4AB)) }
                        IconButton(onClick = { camera = !camera }) { Icon(if (camera) Icons.Default.Videocam else Icons.Default.VideocamOff, if (camera) "Desligar câmera" else "Ligar câmera", tint = Color.White) }
                        IconButton(onClick = { cameraSwitch++ }, enabled = camera) { Icon(Icons.Default.Cameraswitch, "Alternar câmera", tint = Color.White) }
                        IconButton(onClick = { share() }) { Icon(Icons.Default.Share, "Compartilhar live", tint = Color.White) }
                        TextButton(onClick = { confirmEnd = true }, enabled = !state.busy) { Text("Encerrar", color = Color(0xFFFFB4AB)) }
                    } else {
                        IconButton(onClick = { controller.like(); heart++ }) { Icon(Icons.Default.Favorite, "Curtir live", tint = MaterialTheme.colorScheme.primary) }
                        val rose = state.gifts.firstOrNull { it.name.contains("rosa", true) || it.name.contains("rose", true) }
                        if (rose != null && showQuickRose) IconButton(onClick = { openGifts(rose.id) }, enabled = !state.sendingGift) { Text("🌹", fontSize = 24.sp) }
                        FilledTonalButton(onClick = { openGifts() }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) { Icon(Icons.Default.CardGiftcard, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Presentes", fontSize = 12.sp) }
                        IconButton(onClick = { share() }) { Icon(Icons.Default.Share, "Compartilhar live", tint = Color.White) }
                        IconButton(onClick = { dismissKeyboard(); settings = true }) { Icon(Icons.Default.Tune, "Preferências da live", tint = Color.White) }
                    }
                }
            }
        }
    }
    if (confirmEnd) AlertDialog(onDismissRequest = { if (!state.busy) confirmEnd = false }, title = { Text("Encerrar transmissão?") }, text = { Text("A live será encerrada para todos os espectadores.") }, confirmButton = { TextButton(onClick = { confirmEnd = false; controller.leave() }, enabled = !state.busy) { Text("Encerrar live") } }, dismissButton = { TextButton(onClick = { confirmEnd = false }) { Text("Continuar") } })
    if (giftSheet && !state.ended) LiveGiftSheet(state, controller, giftInitial) { giftSheet = false }
    if (audience) LiveAudienceSheet(room, state.recentViewers) { audience = false }
    if (settings && !state.ended) LiveSettingsSheet(isHost, mic, camera, quality, showEntrances, showGifts, effectSound, keepAwake,
        onMic = { mic = it }, onCamera = { camera = it }, onFlip = { cameraSwitch++ }, onQuality = { quality = it },
        onEntrances = { showEntrances = it }, onGifts = { showGifts = it }, onSound = { effectSound = it }, onAwake = { keepAwake = it }, onDismiss = { settings = false })
}

private tailrec fun Context.liveActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.liveActivity()
    else -> null
}
