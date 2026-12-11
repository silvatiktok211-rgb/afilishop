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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.unit.Dp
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
import com.afilishop.app.BuildConfig
import com.afilishop.app.model.*
import com.afilishop.app.ui.*
import com.afilishop.app.ui.components.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun LiveScreen(viewModel: AfiliShopViewModel, padding: PaddingValues, onBack: () -> Unit, initialLiveId: String? = null) {
    val account by viewModel.uiState.collectAsStateWithLifecycle()
    val controller = viewModel.liveController
    val live by controller.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var preparing by rememberSaveable(account.user?.id) { mutableStateOf(false) }
    var title by rememberSaveable(account.user?.id) { mutableStateOf("") }
    var micOn by rememberSaveable(account.user?.id) { mutableStateOf(true) }
    var frontCamera by rememberSaveable(account.user?.id) { mutableStateOf(true) }
    var requestedEntry by rememberSaveable(initialLiveId, account.user?.id) { mutableStateOf(false) }
    var enteredRequestedRoom by rememberSaveable(initialLiveId, account.user?.id) { mutableStateOf(false) }
    LaunchedEffect(initialLiveId, account.user?.id) {
        if (!initialLiveId.isNullOrBlank() && !requestedEntry) {
            requestedEntry = true
            controller.enter(liveId = initialLiveId)
        }
    }
    LaunchedEffect(initialLiveId, live.active?.live?.id, live.busy) {
        if (live.active != null) preparing = false
        if (initialLiveId != null && live.active?.live?.id == initialLiveId) enteredRequestedRoom = true
        else if (enteredRequestedRoom && live.active == null && !live.busy) onBack()
    }
    DisposableEffect(controller, context) {
        onDispose { if (context.liveActivity()?.isChangingConfigurations != true) controller.leaveWhenHidden() }
    }
    LaunchedEffect(account.user?.id, lifecycle) {
        if (!preparing || live.eligibility == null) controller.load()
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            controller.refreshActive()
            while (true) {
                if (!preparing && controller.state.value.active == null) controller.load()
                delay(15_000)
            }
        }
    }
    if (live.active?.live != null) {
        LiveRoomContent(live, account.user?.id, controller)
        return
    }
    val canHost = account.isAdmin || live.eligibility?.canHost(account.isAdmin) == true
    if (preparing) {
        LivePreparationScreen(
            title = title, onTitle = { title = it },
            settings = LiveBroadcastSettings(micOn, frontCamera),
            onSettings = { micOn = it.micOn; frontCamera = it.frontCamera },
            canHost = canHost, busy = live.busy, error = live.error, padding = padding,
            onStart = { selectedTitle, selectedSettings -> controller.enter(title = selectedTitle, settings = selectedSettings) },
            onBack = { preparing = false; controller.clearError() },
        )
    } else LiveLobbyScreen(live, account.isAdmin, padding, onBack,
        onRefresh = { controller.load(force = true) },
        onPrepare = { if (canHost && !live.busy) { controller.clearError(); preparing = true } },
        onJoin = { controller.enter(liveId = it) },
    )
}

/**
 * Fade only chat pixels into the actual video underneath, never paint a black
 * gradient over the player. Keep recent messages readable; disable the mask
 * when browsing history or when all messages fit in the viewport.
 */
private fun Modifier.liveChatTopFade(height: Dp, enabled: Boolean): Modifier {
    if (!enabled) return this
    return this.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithCache {
            val edge = height.toPx().coerceAtMost(size.height * .30f)
            val mask = if (edge > 0f) Brush.verticalGradient(
                0f to Color.Transparent,
                .45f to Color.Black.copy(alpha = .38f),
                1f to Color.Black,
                startY = 0f, endY = edge,
            ) else null
            onDrawWithContent {
                drawContent()
                if (mask != null) drawRect(brush = mask, blendMode = BlendMode.DstIn)
            }
        }
}

/** Compact chat overlay, independent of the video, gifts and room controls. */
@Composable
private fun LiveCompactChatRow(event: LiveChatEvent, host: Boolean, own: Boolean, onRetry: () -> Unit) {
    val normal = event.kind == LiveEventKind.CHAT
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        LiveProfileAvatar(event.userId, event.person?.avatarUrl, event.person?.displayName, 24.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(event.person?.displayName ?: if (own) "Você" else "Participante",
                    Modifier.weight(1f, fill = false),
                    color = Color.White.copy(alpha = .72f), fontSize = 11.sp,
                    fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (host) Text("CRIADOR", fontSize = 9.sp, fontWeight = FontWeight.Bold,
                    color = Color(0xFFFFB16A),
                    modifier = Modifier.background(Color.Black.copy(alpha = .4f), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp, vertical = 1.dp))
            }
            Text(event.text, color = if (normal) Color.White.copy(alpha = if (event.pending) .6f else 1f) else Color(0xFFFFC586),
                fontSize = 13.sp, lineHeight = 17.sp,
                style = MaterialTheme.typography.bodySmall.copy(shadow = androidx.compose.ui.graphics.Shadow(
                    Color.Black.copy(alpha = .9f), blurRadius = 4f)))
            if (own && event.pending) Text("Enviando…", color = Color.White.copy(alpha = .55f), fontSize = 10.sp)
            if (own && event.failed) Text("Não enviado · tentar novamente", color = Color(0xFFFFB4AB), fontSize = 11.sp,
                modifier = Modifier.clickable(onClick = onRetry).padding(vertical = 4.dp))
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
    var mic by rememberSaveable(room.id) { mutableStateOf(state.broadcastSettings.micOn) }
    var camera by rememberSaveable(room.id) { mutableStateOf(true) }
    var showEntrances by rememberSaveable(room.id) { mutableStateOf(true) }
    var showGifts by rememberSaveable(room.id) { mutableStateOf(true) }
    var effectSound by rememberSaveable(room.id) { mutableStateOf(true) }
    var keepAwake by rememberSaveable(room.id) { mutableStateOf(true) }
    var cameraSwitch by remember(room.id) { mutableIntStateOf(0) }
    var message by rememberSaveable(room.id) { mutableStateOf("") }
    var status by remember(room.id) { mutableStateOf<String?>("Conectando à live…") }
    val microphonePermissionMessage = "Permita o microfone nas configurações do aplicativo para transmitir áudio."
    val microphonePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        mic = granted
        if (!granted) status = microphonePermissionMessage
        else if (status == microphonePermissionMessage) status = null
    }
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
    // Reverse layout already anchors the newest message at the bottom. Avoid
    // starting an animation for every incoming comment during busy streams.
    val newestChat = state.chat.lastOrNull()?.id
    LaunchedEffect(newestChat) {
        if (!chatScroll.isScrollInProgress && chatScroll.firstVisibleItemIndex == 0) chatScroll.scrollToItem(0)
    }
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
        // The weighted column also respects the actual IME / system insets.
        // These are maximums, not forced heights on small or landscape screens.
        val chatHeight = if (keyboardOpen) (maxHeight * .24f).coerceAtMost(128.dp)
            else (maxHeight * .20f).coerceAtMost(144.dp)
        val chatFade = if (keyboardOpen) 38.dp else 24.dp
        val fadeLiveChat by remember(chatScroll) {
            derivedStateOf {
                chatScroll.firstVisibleItemIndex == 0 && chatScroll.canScrollForward &&
                    !chatScroll.isScrollInProgress
            }
        }
        val showQuickRose = maxWidth >= 360.dp
        if (!state.ended && session.appId != null && session.channel != null && session.uid != null) {
            AgoraLiveView(session.appId, session.token, session.channel, session.uid, isHost, Modifier.fillMaxSize(), mic, camera, cameraSwitch, onStatus = { status = it }, initialFrontCamera = state.broadcastSettings.frontCamera)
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
                if (!state.ended) LazyColumn(
                    Modifier.fillMaxWidth(if (compact) 1f else .86f)
                        .weight(1f, fill = false).heightIn(max = chatHeight)
                        .liveChatTopFade(chatFade, fadeLiveChat),
                    state = chatScroll, reverseLayout = true,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                ) {
                    items(state.chat.asReversed(), key = { it.id }) { event ->
                        LiveCompactChatRow(event, event.userId == room.hostId, event.userId == userId,
                            onRetry = { controller.sendChat(event.text, event.id) })
                    }
                }
                if (!state.ended && chatScroll.firstVisibleItemIndex > 0) {
                    Surface(
                        onClick = { scope.launch { chatScroll.scrollToItem(0) } },
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 3.dp),
                        color = Color.Black.copy(alpha = .65f), shape = RoundedCornerShape(20.dp),
                    ) {
                        Text("↓ Mensagens recentes", color = Color.White, fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                    }
                }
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
                    OutlinedTextField(message, { message = it.take(300) }, Modifier.weight(1f), placeholder = { Text("Comentar…", fontSize = 13.sp) }, shape = RoundedCornerShape(24.dp), singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontSize = 14.sp),
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedContainerColor = Color.Black.copy(alpha = .5f), unfocusedContainerColor = Color.Black.copy(alpha = .5f), unfocusedPlaceholderColor = Color.White.copy(alpha = .65f), focusedPlaceholderColor = Color.White.copy(alpha = .65f)),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { send() }), enabled = !state.busy)
                    FilledIconButton(onClick = { send() }, enabled = message.isNotBlank() && !state.busy && state.chat.count { it.pending } < 3,
                        modifier = Modifier.size(42.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color(0xFFFF7900), contentColor = Color.White)) {
                        Icon(Icons.Default.Send, "Enviar mensagem", modifier = Modifier.size(20.dp))
                    }
                }
                if (keyboardOpen && message.length >= 250) Text("${message.length}/300", color = Color.White.copy(alpha = .75f),
                    fontSize = 11.sp, modifier = Modifier.align(Alignment.End).padding(top = 2.dp))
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
    if (settings && !state.ended) LiveSettingsSheet(isHost, mic, camera, showEntrances, showGifts, effectSound, keepAwake,
        onMic = { enabled ->
            if (enabled && ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
            } else mic = enabled
        }, onCamera = { camera = it }, onFlip = { cameraSwitch++ },
        onEntrances = { showEntrances = it }, onGifts = { showGifts = it }, onSound = { effectSound = it }, onAwake = { keepAwake = it }, onDismiss = { settings = false })
}

private tailrec fun Context.liveActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.liveActivity()
    else -> null
}
