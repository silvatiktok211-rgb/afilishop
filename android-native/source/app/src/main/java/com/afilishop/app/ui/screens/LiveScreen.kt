package com.afilishop.app.ui.screens

import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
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
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalConfiguration
import coil3.compose.AsyncImage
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
    val accent = when {
        !normal -> Color(0xFFFFD18F)
        host -> Color(0xFFFFB1DD)
        else -> Color(0xFF91EBFF)
    }
    val name = event.person?.displayName?.takeIf { it.isNotBlank() }
        ?: if (own) "Você" else "Participante"
    val line = remember(name, event.text, accent, host) {
        buildAnnotatedString {
            appendInlineContent("badge", "★")
            withStyle(SpanStyle(color = accent, fontWeight = FontWeight.Bold)) {
                append(" ")
                append(name)
                append(": ")
            }
            append(event.text)
        }
    }
    val badge = remember(accent, host) {
        mapOf("badge" to InlineTextContent(
            Placeholder(21.sp, 13.sp, PlaceholderVerticalAlign.TextCenter)
        ) {
            Box(Modifier.fillMaxSize().background(accent.copy(alpha = .72f), CircleShape),
                contentAlignment = Alignment.Center) {
                Icon(if (host) Icons.Default.Mic else Icons.Default.Star, null,
                    Modifier.fillMaxHeight(.85f), tint = Color.White)
            }
        })
    }
    Column(Modifier.background(Color.Black.copy(alpha = .36f), RoundedCornerShape(14.dp))
        .padding(horizontal = 8.dp, vertical = 3.dp)) {
        Text(line, inlineContent = badge,
            color = if (normal) Color.White.copy(alpha = if (event.pending) .65f else 1f) else accent,
            fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold,
            style = TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = .55f), blurRadius = 3f)))
        if (own && event.pending) Text("Enviando…", color = Color.White, fontSize = 11.sp)
        if (own && event.failed) Text("Não enviado · tentar novamente", color = Color(0xFFFFB4AB), fontSize = 12.sp,
            modifier = Modifier.clickable(onClick = onRetry).padding(vertical = 4.dp))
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
    var legacyGiftSheet by remember(room.id) { mutableStateOf(false) }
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
        if (!chatScroll.isScrollInProgress && chatScroll.firstVisibleItemIndex == 0 && chatScroll.firstVisibleItemScrollOffset == 0) chatScroll.scrollToItem(0)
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
    val displayEffect = effect != null && !state.ended && if (effect.welcome) showEntrances else showGifts
    var cinematicEffectId by remember(room.id) { mutableStateOf<String?>(null) }
    val giftCinematicActive = displayEffect && effect?.id == cinematicEffectId && cinematicEffectId != null
    var giftPeak by remember(room.id) { mutableStateOf(false) }
    val packageCache = remember(context) { com.afilishop.app.data.GiftPackageCache(context) }
    val packageIcons = remember(room.id) { mutableStateMapOf<String, String>() }
    val packageConfigs = remember(room.id) { mutableStateMapOf<String, GiftPackage>() }
    val packageUrls = remember(room.id) { mutableStateMapOf<String, String>() }
    LaunchedEffect(room.id, state.gifts) {
        val packaged = state.gifts.filter { it.isActive && com.afilishop.app.data.GiftPackageCache.isManifest(it.videoUrl) }
        val activeUrls = packaged.associate { it.id to it.videoUrl }
        packageUrls.keys.toList().filter { packageUrls[it] != activeUrls[it] }.forEach { id ->
            packageUrls.remove(id); packageIcons.remove(id); packageConfigs.remove(id)
        }
        // Catalog metadata/icons first, then heavier animations, without blocking the live.
        packaged.forEach { gift ->
            try {
                val asset = packageCache.get(requireNotNull(gift.videoUrl), gift.id, gift.costPoints, metadataOnly = true)
                packageIcons[gift.id] = asset.icon.absolutePath
                packageConfigs[gift.id] = asset.config
                packageUrls[gift.id] = requireNotNull(gift.videoUrl)
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { }
        }
    }
    val queuedGift = state.effects.getOrNull(1)?.giftId
    LaunchedEffect(room.id, state.gifts, queuedGift, effect?.id, showGifts, state.ended) {
        if (!showGifts || state.ended) return@LaunchedEffect
        if (effect != null && queuedGift == null) return@LaunchedEffect
        delay(if (queuedGift == null) 1500L else 450L)
        state.gifts.asSequence().filter {
            it.isActive && com.afilishop.app.data.GiftPackageCache.isManifest(it.videoUrl) &&
                (queuedGift == null || it.id == queuedGift)
        }.take(if (queuedGift == null) 2 else 1).toList().forEach { gift ->
            try { packageCache.get(requireNotNull(gift.videoUrl), gift.id, gift.costPoints) }
            catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { }
        }
    }
    LaunchedEffect(effect?.id, displayEffect) {
        if (effect != null && !displayEffect) controller.effectFinished(effect.id)
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val compact = keyboardOpen || maxHeight < 420.dp
        // The weighted column also respects the actual IME / system insets.
        // These are maximums, not forced heights on small or landscape screens.
        val chatHeight = when {
            giftCinematicActive && keyboardOpen -> (maxHeight * .20f).coerceAtMost(80.dp)
            giftCinematicActive -> (maxHeight * .11f).coerceAtMost(80.dp)
            keyboardOpen -> (maxHeight * .24f).coerceAtMost(128.dp)
            else -> (maxHeight * .29f).coerceAtMost(244.dp)
        }
        val chatFade = if (giftCinematicActive) 12.dp else if (keyboardOpen) 38.dp else 24.dp
        val fadeLiveChat by remember(chatScroll) {
            derivedStateOf {
                chatScroll.firstVisibleItemIndex == 0 && chatScroll.canScrollForward &&
                    !chatScroll.isScrollInProgress
            }
        }
        if (!state.ended && session.appId != null && session.channel != null && session.uid != null) {
            AgoraLiveView(session.appId, session.token, session.channel, session.uid, isHost, Modifier.fillMaxSize(), mic, camera, cameraSwitch, onStatus = { status = it }, initialFrontCamera = state.broadcastSettings.frontCamera, giftAudioDuck = giftPeak && effectSound)
        }
        if (isHost && !camera) Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) { Icon(Icons.Default.VideocamOff, "Câmera desligada", tint = Color.White.copy(alpha = .5f), modifier = Modifier.size(60.dp)) }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .25f), Color.Transparent, Color.Transparent, Color.Black.copy(alpha = .48f)))))
        if (!isHost && !state.ended) Box(Modifier.fillMaxSize().pointerInput(room.id) { detectTapGestures(onDoubleTap = { controller.like(); heart++ }) })
        if (heartProgress.value < 1f) Icon(Icons.Default.Favorite, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.align(Alignment.Center).size(80.dp).graphicsLayer { translationY = -240 * heartProgress.value; alpha = 1 - heartProgress.value })
        // Keep the authored gift canvas at its original adaptive viewport size.
        // The host video stays live underneath; transparent regions reveal it.
        // The composer and room controls are composed above the gift.
        if (displayEffect && effect != null) key(effect.id) {
            if (effect.welcome) LiveEffectOverlay(effect, onFinished = { controller.effectFinished(effect.id) }, soundOn = effectSound)
            else PackagedLiveGift(effect, effectSound, { giftPeak = it }, { controller.effectFinished(effect.id) },
                onCinematic = { visible ->
                    if (visible) cinematicEffectId = effect.id
                    else if (cinematicEffectId == effect.id) cinematicEffectId = null
                })
        }
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 12.dp, vertical = 4.dp)) {
            val glass = Color.Black.copy(alpha = .38f)
            val faces = when {
                maxWidth < 360.dp || LocalDensity.current.fontScale > 1.25f -> 0
                maxWidth < 400.dp -> 2
                else -> 3
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.weight(1f)) {
                    Row(Modifier.widthIn(max = 246.dp).background(glass, CircleShape).padding(3.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        LiveProfileAvatar(room.hostId, room.host?.avatarUrl, room.host?.displayName, 30.dp)
                        Column(Modifier.weight(1f, fill = false).padding(end = 4.dp)) {
                            Text(room.host?.displayName ?: if (isHost) "Você" else "Criador AfiliShop",
                                color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                                lineHeight = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Favorite, "Curtidas", Modifier.size(11.dp), tint = Color(0xFFFF528F))
                                Text(" ${liveNumber(room.totalLikes + state.pendingLikes)}", color = Color.White,
                                    fontWeight = FontWeight.Bold, fontSize = 10.sp, lineHeight = 13.sp, maxLines = 1)
                            }
                        }
                        if (!isHost && !state.following && !state.ended) {
                            Box(Modifier.clip(CircleShape).background(Brush.horizontalGradient(
                                listOf(Color(0xFFE12EC9), Color(0xFF913CF5))))
                                .clickable(enabled = !state.followingBusy, onClick = controller::follow)
                                .heightIn(min = 30.dp).padding(horizontal = 9.dp), contentAlignment = Alignment.Center) {
                                Text(if (state.followingBusy) "…" else "Seguir", color = Color.White,
                                    fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }
                    }
                    Row(Modifier.heightIn(min = 44.dp).clickable(onClickLabel = "Ver espectadores") {
                        dismissKeyboard(); audience = true
                    }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        state.recentViewers.take(faces).forEach { viewer ->
                            LiveProfileAvatar(viewer.id, viewer.avatarUrl, viewer.displayName, 23.dp)
                        }
                        Row(Modifier.background(glass, CircleShape).padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            if (faces == 0 || state.recentViewers.isEmpty())
                                Icon(Icons.Default.Visibility, "Assistindo", Modifier.size(14.dp), tint = Color.White)
                            Text(" " + (room.viewerCount?.let { liveNumber(it.coerceAtLeast(0)) } ?: "—"),
                                color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                        }
                    }
                    IconButton(onClick = { leave() }, enabled = !state.busy, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Default.Close, if (isHost) "Encerrar live" else "Sair da live", tint = Color.White)
                    }
                }
                if (!compact) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(Modifier.background(glass, CircleShape).padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(7.dp).background(if (state.ended) Color.Gray else Color(0xFFFF4277), CircleShape))
                        Text(if (state.ended) "  ENCERRADA" else "  AO VIVO  $elapsed", color = Color.White,
                            fontWeight = FontWeight.Bold, fontSize = 11.sp, lineHeight = 14.sp)
                    }
                    Box(Modifier.weight(1f)) {
                    Text(room.title?.takeIf { it.isNotBlank() } ?: "Live AfiliShop",
                        Modifier.background(glass, CircleShape).padding(horizontal = 10.dp, vertical = 5.dp),
                        color = Color.White, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (isHost && !state.ended) {
                    IconButton(onClick = { share() }, modifier = Modifier.size(36.dp).background(glass, CircleShape)) {
                        Icon(Icons.Default.Share, "Compartilhar live", Modifier.size(18.dp), tint = Color.White)
                    }
                }
            }
            if (status != null && !state.ended) Text(status.orEmpty(), Modifier.padding(vertical = 4.dp), color = Color.White, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val bannerAtTop = giftCinematicActive && !compact
            val senderBanner: @Composable () -> Unit = {
                if (displayEffect && effect != null && !effect.welcome) {
                    LiveGiftSenderBanner(effect.copy(
                        imageUrl = effect.giftId?.let { packageIcons[it] } ?: effect.imageUrl,
                        giftName = effect.giftId?.let { packageConfigs[it]?.name } ?: effect.giftName,
                    )) { controller.effectFinished(effect.id) }
                }
            }
            if (bannerAtTop) {
                Spacer(Modifier.height(8.dp))
                senderBanner()
            }
            // Only the scrollable chat gives up height to the keyboard. Photos keep their diameter.
            Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Bottom) {
                if (!bannerAtTop) senderBanner()
                LiveEntranceBanner(state.entranceNotices.firstOrNull(), !giftCinematicActive && !compact && showEntrances && !state.ended, controller::entranceFinished)
                state.chatError?.let { Text(it, Modifier.clickable { controller.refreshActive() }.padding(vertical = 6.dp), color = Color(0xFFFFD0B8), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                if (!state.ended) LazyColumn(
                    Modifier.fillMaxWidth(when { compact -> 1f; giftCinematicActive -> .68f; else -> .76f })
                        .weight(1f, fill = false).heightIn(min = minOf(32.dp, chatHeight), max = chatHeight)
                        .liveChatTopFade(chatFade, fadeLiveChat),
                    state = chatScroll, reverseLayout = true,
                    verticalArrangement = Arrangement.spacedBy(if (giftCinematicActive) 2.dp else 3.dp),
                    contentPadding = PaddingValues(vertical = if (giftCinematicActive) 2.dp else 4.dp),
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
            if (!giftSheet && !legacyGiftSheet) {
                state.error?.let { Text(it, Modifier.fillMaxWidth().padding(vertical = 6.dp), color = Color(0xFFFFB4AB), fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                if (!giftCinematicActive) state.giftReceipt?.let { Text("✓ ${it.name} ×${it.quantity} enviado!", Modifier.padding(vertical = 4.dp), color = Color(0xFFFFC586), fontSize = 12.sp) }
            }
            if (state.ended) {
                Text("Esta live foi encerrada", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                AfiliButton(controller::leave, Modifier.fillMaxWidth().padding(top = 12.dp), enabled = !state.busy) { Text("Voltar às lives") }
            } else {
                CompactLiveComposer(
                    message = message, onMessage = { message = it.take(300) },
                    canSend = message.isNotBlank() && !state.busy && state.chat.count { it.pending } < 3,
                    enabled = !state.busy, keyboardOpen = keyboardOpen, giftBusy = state.sendingGift,
                    onSend = { send() }, onGift = { openGifts() },
                    onLike = { controller.like(); heart++ }, onShare = { share() },
                    host = isHost, mic = mic, camera = camera,
                    onMic = {
                        if (!mic && ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
                            microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
                        else mic = !mic
                    },
                    onCamera = { camera = !camera }, onFlip = { cameraSwitch++ },
                    onMore = { dismissKeyboard(); settings = true },
                )
                if (keyboardOpen && message.length >= 250) Text("${message.length}/300", color = Color.White.copy(alpha = .75f),
                    fontSize = 11.sp, modifier = Modifier.align(Alignment.End).padding(top = 2.dp))
            }
        }
    }
    if (confirmEnd) AlertDialog(onDismissRequest = { if (!state.busy) confirmEnd = false }, title = { Text("Encerrar transmissão?") }, text = { Text("A live será encerrada para todos os espectadores.") }, confirmButton = { TextButton(onClick = { confirmEnd = false; controller.leave() }, enabled = !state.busy) { Text("Encerrar live") } }, dismissButton = { TextButton(onClick = { confirmEnd = false }) { Text("Continuar") } })
    val catalogState = if (!giftSheet && !legacyGiftSheet) state else state.copy(giftImages = state.giftImages + packageIcons, gifts = state.gifts.map { gift ->
        packageConfigs[gift.id]?.takeIf { packageUrls[gift.id] == gift.videoUrl && it.priceCoins == gift.costPoints }?.let { config -> gift.copy(name = config.name) } ?: gift
    })
    if (giftSheet && !state.ended) CompactLiveGiftCatalog(
        catalogState, controller, giftInitial,
        onMore = { giftSheet = false; legacyGiftSheet = true },
        onDismiss = { giftSheet = false },
    )
    if (legacyGiftSheet && !state.ended) LiveGiftSheet(catalogState, controller, giftInitial) { legacyGiftSheet = false }
    if (audience) LiveAudienceSheet(room, state.recentViewers) { audience = false }
    if (settings && !state.ended) LiveSettingsSheet(isHost, mic, camera, showEntrances, showGifts, effectSound, keepAwake,
        onMic = { enabled ->
            if (enabled && ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
            } else mic = enabled
        }, onCamera = { camera = it }, onFlip = { cameraSwitch++ },
        onEntrances = { showEntrances = it }, onGifts = { showGifts = it }, onSound = { effectSound = it }, onAwake = { keepAwake = it }, onDismiss = { settings = false })
}


/** Small vector animation, without a GIF decoder or a network dependency. */
@Composable
private fun MiniLiveGiftBox() {
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        while (true) {
            pulse.animateTo(1.06f, tween(700))
            pulse.animateTo(1f, tween(700))
            delay(1600)
        }
    }
    Canvas(Modifier.size(26.dp).graphicsLayer { scaleX = pulse.value; scaleY = pulse.value }) {
        val u = size.width / 26f
        fun pt(x: Float, y: Float) = Offset(x * u, y * u)
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFF92FF), Color(0xFF923CFF))),
            topLeft = pt(3f, 10f), size = Size(20*u, 14*u), cornerRadius = CornerRadius(2*u))
        drawRoundRect(Color(0xFFC548ED), topLeft = pt(1f, 8f), size = Size(24*u, 5*u), cornerRadius = CornerRadius(1.5f*u))
        drawRect(Color(0xFFF7E7FF), topLeft = pt(11f, 8f), size = Size(4*u, 16*u))
        drawOval(Color(0xFFEAC0FF), topLeft = pt(5f, 2f), size = Size(8*u, 7*u), style = Stroke(1.8f*u))
        drawOval(Color(0xFFEAC0FF), topLeft = pt(13f, 2f), size = Size(8*u, 7*u), style = Stroke(1.8f*u))
        drawCircle(Color(0xFFFFF1BA).copy(alpha = .85f), radius = 1.3f*u, center = pt(24f, 5f))
    }
}

@Composable
private fun CompactLiveComposer(
    message: String, onMessage: (String) -> Unit, canSend: Boolean, enabled: Boolean,
    keyboardOpen: Boolean, giftBusy: Boolean,
    onSend: () -> Unit, onGift: () -> Unit, onLike: () -> Unit, onShare: () -> Unit,
    host: Boolean, mic: Boolean, camera: Boolean,
    onMic: () -> Unit, onCamera: () -> Unit, onFlip: () -> Unit, onMore: () -> Unit,
) {
    var reactions by remember { mutableStateOf(false) }
    BackHandler(enabled = reactions) { reactions = false }
    if (reactions) {
        Row(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = .55f), CircleShape),
            horizontalArrangement = Arrangement.SpaceEvenly) {
            listOf("❤️", "😂", "👏", "🔥", "😍", "🙌").forEach { symbol ->
                Text(symbol, Modifier.clip(CircleShape).clickable {
                    if (message.length + symbol.length <= 300) onMessage(message + symbol)
                    reactions = false
                }.padding(7.dp), fontSize = 19.sp)
            }
        }
    }
    val actionSize = if (LocalConfiguration.current.screenWidthDp < 360) 40.dp else 48.dp
    val control = Modifier.size(actionSize).padding(2.dp).background(Color.Black.copy(alpha = .34f), CircleShape)
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        BasicTextField(
            value = message, onValueChange = { reactions = false; onMessage(it) }, enabled = enabled,
            modifier = Modifier.weight(1f), singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
            cursorBrush = SolidColor(Color.White),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { if (canSend) onSend() }),
            decorationBox = { inner ->
                Row(Modifier.fillMaxWidth().heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.Black.copy(alpha = .42f))
                    .border(1.dp, Color.White.copy(alpha = .12f), RoundedCornerShape(24.dp))
                    .padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        if (message.isEmpty()) Text("Digite aqui…", color = Color.White.copy(alpha = .72f),
                            fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        inner()
                    }
                    if (message.isNotEmpty()) {
                        IconButton(onClick = onSend, enabled = canSend, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Default.Send, "Enviar mensagem", Modifier.size(20.dp),
                                tint = if (canSend) Color.White else Color.White.copy(alpha = .45f))
                        }
                    } else {
                        IconButton(onClick = { reactions = !reactions }, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Default.SentimentSatisfied, "Emojis", Modifier.size(23.dp), tint = Color.White)
                        }
                    }
                }
            },
        )
        if (!keyboardOpen) {
            if (host) {
                IconButton(onClick = onMic, modifier = control) {
                    Icon(if (mic) Icons.Default.Mic else Icons.Default.MicOff,
                        if (mic) "Desligar microfone" else "Ligar microfone",
                        tint = if (mic) Color.White else Color(0xFFFF949B))
                }
                IconButton(onClick = onCamera, modifier = control) {
                    Icon(if (camera) Icons.Default.Videocam else Icons.Default.VideocamOff,
                        if (camera) "Desligar câmera" else "Ligar câmera",
                        tint = if (camera) Color.White else Color(0xFFFF949B))
                }
                IconButton(onClick = onFlip, enabled = camera, modifier = control) {
                    Icon(Icons.Default.Cameraswitch, "Alternar câmera", tint = Color.White.copy(alpha = if (camera) 1f else .4f))
                }
            } else {
                IconButton(onClick = onLike, modifier = control) {
                    Icon(Icons.Default.FavoriteBorder, "Curtir live", tint = Color.White)
                }
                IconButton(onClick = onShare, modifier = control) {
                    Icon(Icons.Default.Share, "Compartilhar live", tint = Color.White)
                }
                IconButton(onClick = onGift, enabled = !giftBusy,
                    modifier = control.semantics { contentDescription = "Presentes" }) { MiniLiveGiftBox() }
            }
            IconButton(onClick = onMore, modifier = control) {
                Icon(Icons.Default.MoreHoriz, if (host) "Controles do criador" else "Preferências da live", tint = Color.White)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CompactLiveGiftCatalog(
    state: NativeLiveState, controller: LiveSessionController, initialId: String?,
    onMore: () -> Unit, onDismiss: () -> Unit,
) {
    val orange = Color(0xFFFF7900)
    val gifts = state.gifts.filter { it.isActive }
    var selectedId by rememberSaveable(initialId) { mutableStateOf(initialId) }
    var specials by rememberSaveable { mutableStateOf(false) }
    // Specials are animated gifts; use actual catalog metadata rather than fabricated items.
    val shown = if (specials) gifts.filter { !it.videoUrl.isNullOrBlank() } else gifts
    val selected = shown.firstOrNull { it.id == selectedId } ?: shown.firstOrNull()
    var quantity by rememberSaveable(selected?.id) { mutableIntStateOf(1) }
    val cost = (selected?.costPoints?.toLong() ?: 0L) * quantity
    val balance = state.giftBalance
    val canSend = selected != null && selected.costPoints >= 0 && !state.sendingGift &&
        (cost == 0L || (!state.balanceLoading && !state.balanceError && balance != null && cost <= balance.toLong()))
    val receiptAtOpen = remember { state.giftReceipt?.id }
    LaunchedEffect(Unit) { controller.prepareGifts() }
    LaunchedEffect(state.giftReceipt?.id) {
        if (state.giftReceipt != null && state.giftReceipt.id != receiptAtOpen) onDismiss()
    }
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val panelHeight = (screenHeight * if (screenHeight < 480.dp) .82f else .55f).coerceAtMost(440.dp)
    ModalBottomSheet(
        onDismissRequest = { if (!state.sendingGift) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF17181C),
        contentColor = Color.White,
        scrimColor = Color.Black.copy(alpha = .12f),
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
    ) {
        Column(Modifier.fillMaxWidth().height(panelHeight).padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CardGiftcard, null, Modifier.size(24.dp), tint = orange)
                Spacer(Modifier.width(8.dp))
                Text("Presentes", Modifier.weight(1f), fontSize = 19.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = onDismiss, enabled = !state.sendingGift) {
                    Icon(Icons.Default.Close, "Fechar presentes", tint = Color.White)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (special in listOf(false, true)) {
                    val active = special == specials
                    Surface(
                        onClick = { specials = special },
                        shape = RoundedCornerShape(20.dp),
                        color = if (active) orange else Color(0xFF2C2D32),
                    ) {
                        Text(if (special) "Especiais" else "Todos", Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                            color = if (active) Color.Black else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
            HorizontalDivider(color = Color.White.copy(alpha = .12f))
            if (shown.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(if (specials) "Nenhum presente especial disponível." else "Nenhum presente disponível no momento.",
                        color = Color.White.copy(alpha = .68f), textAlign = TextAlign.Center, fontSize = 13.sp)
                }
            } else {
                LazyVerticalGrid(columns = GridCells.Adaptive(minSize = 82.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)) {
                    items(shown, key = { it.id }) { gift ->
                        val active = selected?.id == gift.id
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .background(if (active) Color(0xFF28272A) else Color.Transparent)
                                .border(1.dp, if (active) orange else Color.White.copy(alpha = .07f), RoundedCornerShape(12.dp))
                                .selectable(selected = active, role = Role.RadioButton, enabled = !state.sendingGift, onClick = { selectedId = gift.id })
                                .padding(5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
                                val image = state.giftImages[gift.id] ?: gift.imageUrl
                                if (!image.isNullOrBlank()) AsyncImage(model = image, contentDescription = gift.name,
                                    modifier = Modifier.fillMaxSize().padding(3.dp), contentScale = ContentScale.Fit)
                                else Text(gift.emoji ?: "🎁", fontSize = 32.sp)
                            }
                            Text(gift.name, color = Color.White, fontSize = 11.sp, maxLines = 2,
                                overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                            Text("🪙 ${gift.costPoints}", fontSize = 11.sp, color = Color(0xFFFFC46C), maxLines = 1)
                        }
                    }
                }
            }
            state.error?.let { Text(it, color = Color(0xFFFFB4AB), fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            if (selected != null && !state.sendingGift && panelHeight >= 340.dp) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    Text("Quantidade", fontSize = 11.sp, color = Color.LightGray)
                    TextButton(onClick = { quantity = (quantity - 1).coerceAtLeast(1) }, enabled = quantity > 1,
                        contentPadding = PaddingValues(0.dp), modifier = Modifier.width(42.dp)) { Text("−", color = Color.White) }
                    Text(quantity.toString(), fontSize = 13.sp)
                    TextButton(onClick = { quantity = (quantity + 1).coerceAtMost(99) }, enabled = quantity < 99,
                        contentPadding = PaddingValues(0.dp), modifier = Modifier.width(42.dp)) { Text("+", color = Color.White) }
                }
            }
            Row(Modifier.fillMaxWidth().background(Color(0xFF23242A), RoundedCornerShape(16.dp)).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Saldo", color = Color.LightGray, fontSize = 11.sp)
                    Text(if (state.balanceLoading) "…" else balance?.let { "🪙 $it" } ?: "—",
                        color = Color.White, fontSize = 13.sp, maxLines = 1)
                }
                OutlinedButton(onClick = { controller.refreshGiftBalance(force = true) },
                    enabled = !state.balanceLoading && !state.sendingGift,
                    contentPadding = PaddingValues(horizontal = 8.dp), border = BorderStroke(1.dp, orange)) {
                    Text("Atualizar", color = Color.White, fontSize = 11.sp)
                }
                Button(onClick = { selected?.let { controller.sendGift(it, quantity) } }, enabled = canSend,
                    colors = ButtonDefaults.buttonColors(containerColor = orange, contentColor = Color.Black),
                    contentPadding = PaddingValues(horizontal = 12.dp)) {
                    Text(if (state.sendingGift) "Enviando…" else "Enviar", fontSize = 12.sp, maxLines = 1)
                }
            }
            if (selected != null && balance != null && cost > balance.toLong()) {
                Text("Saldo insuficiente · total: $cost moedas", fontSize = 11.sp, color = Color(0xFFFFC46C))
            }
            Text("Mais opções", color = Color.LightGray, fontSize = 11.sp,
                modifier = Modifier.align(Alignment.End).clickable(enabled = !state.sendingGift, onClick = onMore).padding(4.dp))
        }
        Spacer(Modifier.height(4.dp))
    }
}

private tailrec fun Context.liveActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.liveActivity()
    else -> null
}
