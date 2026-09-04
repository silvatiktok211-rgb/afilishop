package com.afilishop.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.view.LayoutInflater
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.afilishop.app.BuildConfig
import com.afilishop.app.R
import com.afilishop.app.data.VideoFeedRepository
import com.afilishop.app.data.VideoRecommendationEngine
import com.afilishop.app.model.SocialVideo
import com.afilishop.app.model.VideoComment
import com.afilishop.app.ui.AfiliShopViewModel
import java.text.NumberFormat
import java.time.Duration
import java.time.Instant
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@Composable
fun VideosScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onProfile: (String) -> Unit,
    onProduct: (String) -> Unit,
    startVideoId: String? = null,
    feedVisitToken: Long = 0L,
    creatorUserId: String? = null,
    onBack: (() -> Unit)? = null,
    onLogin: () -> Unit = {},
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val feedRepository = remember { VideoFeedRepository() }
    val recommendationEngine = remember(state.user?.id) {
        VideoRecommendationEngine(context, state.user?.id)
    }
    val viewedThisSession = remember(state.user?.id) { mutableSetOf<String>() }
    fun arrangeForVisit(source: List<SocialVideo>): List<SocialVideo> {
        if (creatorUserId != null) return source
        val ranked = recommendationEngine.rankForVisit(source, feedVisitToken)
        val pinned = startVideoId?.let { id -> ranked.firstOrNull { it.id == id } } ?: return ranked
        return listOf(pinned) + ranked.filterNot { it.id == pinned.id }
    }
    val initialVideos = remember(creatorUserId, state.user?.id, startVideoId, feedVisitToken) {
        when {
            creatorUserId == null -> arrangeForVisit(state.videos)
            state.publicProfileId == creatorUserId && state.profileVideos.isNotEmpty() -> state.profileVideos
            else -> state.videos.filter { it.userId == creatorUserId }
        }
    }
    var videos by remember(creatorUserId, startVideoId, feedVisitToken) { mutableStateOf(initialVideos) }
    var loading by remember(creatorUserId, startVideoId, feedVisitToken) {
        mutableStateOf(
            initialVideos.isEmpty() ||
                (startVideoId != null && initialVideos.none { it.id == startVideoId }),
        )
    }
    var commentsVideoId by remember { mutableStateOf<String?>(null) }
    val feedBottomPadding = padding.calculateBottomPadding()
    val lifecycleOwner = LocalLifecycleOwner.current
    val view = LocalView.current
    var appInForeground by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }

    DisposableEffect(view) {
        val window = view.context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        @Suppress("DEPRECATION")
        val previousStatusColor = window?.statusBarColor
        @Suppress("DEPRECATION")
        val previousNavigationColor = window?.navigationBarColor
        val previousLightStatusBars = controller?.isAppearanceLightStatusBars
        val previousLightNavigationBars = controller?.isAppearanceLightNavigationBars

        if (window != null && controller != null) {
            @Suppress("DEPRECATION")
            window.statusBarColor = android.graphics.Color.BLACK
            @Suppress("DEPRECATION")
            window.navigationBarColor = android.graphics.Color.BLACK
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = false
        }

        onDispose {
            if (window != null && controller != null) {
                @Suppress("DEPRECATION")
                previousStatusColor?.let { window.statusBarColor = it }
                @Suppress("DEPRECATION")
                previousNavigationColor?.let { window.navigationBarColor = it }
                previousLightStatusBars?.let { controller.isAppearanceLightStatusBars = it }
                previousLightNavigationBars?.let { controller.isAppearanceLightNavigationBars = it }
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> appInForeground = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> appInForeground = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(creatorUserId, startVideoId, feedVisitToken) {
        if (videos.isEmpty()) loading = true
        val refreshedVideos = feedRepository.loadVideos(
            limit = if (creatorUserId == null) 40 else 100,
            creatorUserId = creatorUserId,
        )
        if (refreshedVideos.isNotEmpty() || videos.isEmpty()) {
            videos = if (creatorUserId == null) {
                arrangeForVisit(refreshedVideos)
            } else {
                refreshedVideos
            }
        }
        loading = false
    }
    DisposableEffect(feedRepository) { onDispose { feedRepository.close() } }

    if (loading) {
        Box(
            Modifier.fillMaxSize().padding(bottom = feedBottomPadding).background(Color.Black),
            contentAlignment = Alignment.Center,
        ) { CircularProgressIndicator(color = Color.White) }
        return
    }

    if (videos.isEmpty()) {
        Box(
            Modifier.fillMaxSize().padding(bottom = feedBottomPadding).background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Nenhum vídeo publicado ainda.", color = Color.White)
                onBack?.let { back ->
                    TextButton(onClick = back, modifier = Modifier.padding(top = 8.dp)) { Text("Voltar") }
                }
            }
        }
        return
    }

    val initialPage = remember(videos, startVideoId) {
        videos.indexOfFirst { it.id == startVideoId }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { videos.size })
    LaunchedEffect(startVideoId, videos.size) {
        val target = videos.indexOfFirst { it.id == startVideoId }
        if (target >= 0 && target != pagerState.currentPage) pagerState.scrollToPage(target)
    }

    Box(Modifier.fillMaxSize().padding(bottom = feedBottomPadding).background(Color.Black)) {
        VerticalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 1,
        ) { page ->
            val video = videos[page]
            VideoFeedItem(
                video = video,
                viewModel = viewModel,
                isActive = pagerState.currentPage == page,
                isAppForeground = appInForeground,
                onProfile = { video.userId?.let(onProfile) },
                onProduct = onProduct,
                onComments = {
                    commentsVideoId = video.id
                    viewModel.loadVideoComments(video.id)
                },
                onReport = { reason ->
                    video.userId?.let { viewModel.reportVideo(video.id, it, reason) }
                },
                onBlock = {
                    val creatorId = video.userId
                    if (creatorId != null) {
                        viewModel.blockCreator(creatorId)
                        videos = videos.filterNot { it.userId == creatorId }
                    }
                },
                onDelete = {
                    viewModel.deleteOwnVideo(video.id)
                    videos = videos.filterNot { it.id == video.id }
                },
                onQualifiedView = {
                    if (viewedThisSession.add(video.id)) {
                        viewModel.recordVideoView(video.id)
                        if (creatorUserId == null) {
                            recommendationEngine.recordWatch(video)
                            val keepThrough = (page + 1).coerceAtMost(videos.size)
                            videos = videos.take(keepThrough) +
                                recommendationEngine.rank(videos.drop(keepThrough))
                        }
                    }
                },
                onPositiveSignal = {
                    if (creatorUserId == null) recommendationEngine.recordLike(video)
                },
            )
        }

        onBack?.let { back ->
            IconButton(
                onClick = back,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(start = 4.dp, top = 4.dp)
                    .size(42.dp),
            ) {
                Icon(
                    Icons.Default.ArrowBack,
                    "Voltar",
                    tint = Color.White,
                    modifier = Modifier.size(25.dp),
                )
            }
        }

        if (onBack == null) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Seguindo",
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.titleSmall.copy(
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.78f),
                                offset = Offset(0f, 1.5f),
                                blurRadius = 5f,
                            ),
                        ),
                    )
                    Text(
                        "Para você",
                        color = Color.White,
                        fontSize = 17.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium.copy(
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.78f),
                                offset = Offset(0f, 1.5f),
                                blurRadius = 5f,
                            ),
                        ),
                    )
                }
                Spacer(Modifier.height(5.dp))
                Box(
                    Modifier
                        .padding(start = 82.dp)
                        .width(22.dp)
                        .height(2.dp)
                        .background(Color.White, CircleShape),
                )
            }
        }

        state.moderationMessage?.let { message ->
            LaunchedEffect(message) {
                delay(3_200)
                viewModel.clearModerationMessage()
            }
            Text(
                message,
                color = Color.White,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 18.dp, start = 58.dp, end = 58.dp)
                    .background(Color.Black.copy(alpha = 0.78f), RoundedCornerShape(50))
                    .padding(horizontal = 14.dp, vertical = 9.dp),
            )
        }
    }

    commentsVideoId?.let { videoId ->
        VideoCommentsSheet(
            viewModel = viewModel,
            videoId = videoId,
            onDismiss = { commentsVideoId = null },
            onLogin = onLogin,
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoFeedItem(
    video: SocialVideo,
    viewModel: AfiliShopViewModel,
    isActive: Boolean,
    isAppForeground: Boolean,
    onProfile: () -> Unit,
    onProduct: (String) -> Unit,
    onComments: () -> Unit,
    onReport: (String) -> Unit,
    onBlock: () -> Unit,
    onDelete: () -> Unit,
    onQualifiedView: () -> Unit,
    onPositiveSignal: () -> Unit,
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val formatter = remember { NumberFormat.getCurrencyInstance(Locale("pt", "BR")) }
    val player = remember(video.videoUrl) {
        val fastStartLoadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                2_500,
                15_000,
                250,
                500,
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        ExoPlayer.Builder(context)
            .setLoadControl(fastStartLoadControl)
            .build()
            .apply {
                // Em HLS/DASH com múltiplas faixas, o Media3 adapta pela banda e
                // prioriza até 720p para equilibrar nitidez e consumo. Vídeos MP4
                // antigos com uma única faixa continuam tocando mesmo em 1080p.
                trackSelectionParameters = trackSelectionParameters
                    .buildUpon()
                    .setMaxVideoSize(1_280, 1_280)
                    .setMaxVideoBitrate(3_500_000)
                    .setExceedVideoConstraintsIfNecessary(true)
                    .build()
                setMediaItem(MediaItem.fromUri(video.videoUrl))
                repeatMode = ExoPlayer.REPEAT_MODE_ONE
                playWhenReady = isActive && isAppForeground
                prepare()
            }
    }

    var liked by remember(video.id, state.user?.id) {
        mutableStateOf(video.id in state.likedVideoIds)
    }
    var saved by remember(video.id, state.user?.id) {
        mutableStateOf(video.id in state.savedVideoIds)
    }
    var likes by remember(video.id) { mutableIntStateOf(video.likesCount ?: 0) }
    var comments by remember(video.id) { mutableIntStateOf(video.commentsCount ?: 0) }
    var saves by remember(video.id) { mutableIntStateOf(video.savesCount) }
    var shares by remember(video.id) { mutableIntStateOf(video.sharesCount) }
    var likePending by remember(video.id) { mutableStateOf(false) }
    var savePending by remember(video.id) { mutableStateOf(false) }
    var paused by remember(video.id) { mutableStateOf(false) }
    var speed by remember(video.id) { mutableStateOf(1f) }
    var heartBurst by remember(video.id) { mutableStateOf(false) }
    var menuExpanded by remember(video.id) { mutableStateOf(false) }
    var showReport by remember(video.id) { mutableStateOf(false) }
    var showBlock by remember(video.id) { mutableStateOf(false) }
    var showDelete by remember(video.id) { mutableStateOf(false) }
    var showProductCard by remember(video.id) { mutableStateOf(false) }
    var playbackError by remember(video.id) { mutableStateOf(false) }
    var captionExpanded by remember(video.id) { mutableStateOf(false) }
    val currentOnQualifiedView by androidx.compose.runtime.rememberUpdatedState(onQualifiedView)
    val isOwner = state.user?.id == video.userId
    val hasProduct = !video.productId.isNullOrBlank() || !video.productExternalUrl.isNullOrBlank()
    val productImage = video.productImage ?: video.product?.imageUrl
    val productTitle = video.productTitle ?: video.product?.title
    val productPrice = video.productPrice ?: video.product?.price
    val productDiscount = video.product?.discountPercentage?.takeIf { it > 0 }
    val currentVideo = state.videos.firstOrNull { it.id == video.id }
        ?: state.profileVideos.firstOrNull { it.id == video.id }
    val vinylTransition = rememberInfiniteTransition(label = "audio-disc-${video.id}")
    val vinylRotation by vinylTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "audio-disc-rotation",
    )
    val textShadow = Shadow(
        color = Color.Black.copy(alpha = 0.88f),
        offset = Offset(0f, 1.8f),
        blurRadius = 5f,
    )

    LaunchedEffect(
        state.likedVideoIds,
        state.savedVideoIds,
        currentVideo?.likesCount,
        currentVideo?.commentsCount,
        currentVideo?.savesCount,
        currentVideo?.sharesCount,
        likePending,
        savePending,
    ) {
        if (!likePending) {
            liked = video.id in state.likedVideoIds
            val publicLikes = currentVideo?.likesCount ?: video.likesCount ?: 0
            likes = publicLikes.coerceAtLeast(if (liked) 1 else 0)
        }
        if (!savePending) {
            saved = video.id in state.savedVideoIds
            val publicSaves = currentVideo?.savesCount ?: video.savesCount
            saves = publicSaves.coerceAtLeast(if (saved) 1 else 0)
        }
        comments = currentVideo?.commentsCount ?: video.commentsCount ?: 0
        shares = currentVideo?.sharesCount ?: video.sharesCount
    }

    LaunchedEffect(video.id, isActive) {
        while (isActive) {
            viewModel.refreshVideoInteractionCounts(video.id)
            delay(5_000)
        }
    }
    LaunchedEffect(isActive) {
        if (isActive) {
            paused = false
            player.seekTo(0)
        } else {
            player.pause()
        }
    }
    LaunchedEffect(paused, isActive, isAppForeground) {
        if (isActive && isAppForeground && !paused) player.play() else player.pause()
    }
    LaunchedEffect(video.id, isActive, isAppForeground, hasProduct) {
        showProductCard = false
        if (isActive && isAppForeground && hasProduct) {
            delay(1_000)
            showProductCard = true
        }
    }
    LaunchedEffect(video.id, isActive, isAppForeground, paused) {
        if (isActive && isAppForeground && !paused) {
            delay(2_500)
            currentOnQualifiedView()
        }
    }
    LaunchedEffect(speed) { player.setPlaybackSpeed(speed) }
    LaunchedEffect(heartBurst) {
        if (heartBurst) {
            delay(620)
            heartBurst = false
        }
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                playbackError = true
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) playbackError = false
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    if (showReport) {
        ReportReasonDialog(
            title = "Denunciar este vídeo",
            onDismiss = { showReport = false },
            onReason = {
                showReport = false
                onReport(it)
            },
        )
    }
    if (showBlock) {
        ConfirmModerationDialog(
            title = "Bloquear esta conta?",
            message = "Você deixará de ver os vídeos desta pessoa. É possível desbloquear em Configurações e privacidade.",
            confirmLabel = "Bloquear",
            onDismiss = { showBlock = false },
            onConfirm = {
                showBlock = false
                onBlock()
            },
        )
    }
    if (showDelete) {
        ConfirmModerationDialog(
            title = "Excluir este vídeo?",
            message = "A publicação será removida do seu perfil e do feed.",
            confirmLabel = "Excluir",
            onDismiss = { showDelete = false },
            onConfirm = {
                showDelete = false
                onDelete()
            },
        )
    }

    fun shareVideo() {
        val shareUrl = "${BuildConfig.API_BASE_URL.trimEnd('/')}/videos?v=${video.id}"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareUrl)
        }
        context.startActivity(Intent.createChooser(intent, "Compartilhar vídeo"))
        val previousShares = shares
        shares = previousShares + 1
        viewModel.recordVideoShare(video.id) { recorded ->
            if (!recorded) {
                shares = previousShares
                Toast.makeText(
                    context,
                    "Não foi possível registrar o compartilhamento. Tente novamente.",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    fun requestLike() {
        if (likePending) return
        val previousLiked = liked
        val previousLikes = likes
        liked = !previousLiked
        likes = (previousLikes + if (liked) 1 else -1).coerceAtLeast(0)
        likePending = true
        viewModel.toggleVideoLike(video.id) { result ->
            result.onSuccess { added ->
                liked = added
                if (added) {
                    likes = likes.coerceAtLeast(1)
                    onPositiveSignal()
                }
            }.onFailure { error ->
                liked = previousLiked
                likes = previousLikes
                val message = if (error.message.orEmpty().contains("401")) {
                    "Sua sessão expirou. Entre novamente."
                } else {
                    "Não foi possível registrar a curtida. Tente novamente."
                }
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
            likePending = false
        }
    }

    fun requestSave() {
        if (savePending) return
        val previousSaved = saved
        val previousSaves = saves
        saved = !previousSaved
        saves = (previousSaves + if (saved) 1 else -1).coerceAtLeast(0)
        savePending = true
        viewModel.toggleVideoSave(video.id) { result ->
            result.onSuccess { added ->
                saved = added
                if (added) saves = saves.coerceAtLeast(1)
            }.onFailure { error ->
                saved = previousSaved
                saves = previousSaves
                val message = if (error.message.orEmpty().contains("401")) {
                    "Sua sessão expirou. Entre novamente."
                } else {
                    "Não foi possível registrar o salvamento. Tente novamente."
                }
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
            savePending = false
        }
    }

    fun openProduct() {
        val productId = video.productId
        if (!productId.isNullOrBlank()) {
            onProduct(productId)
            return
        }
        video.productExternalUrl?.takeIf(String::isNotBlank)?.let { external ->
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(external))) }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(video.id) {
                detectTapGestures(
                    onTap = { paused = !paused },
                    onDoubleTap = {
                        if (!liked) requestLike()
                        heartBurst = true
                    },
                    onLongPress = {
                        speed = when (speed) {
                            1f -> 1.5f
                            1.5f -> 2f
                            2f -> 3f
                            else -> 1f
                        }
                    },
                )
            },
    ) {
        AsyncImage(
            model = video.thumbnailUrl ?: video.videoUrl,
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .blur(28.dp)
                .graphicsLayer {
                    scaleX = 1.12f
                    scaleY = 1.12f
                },
            contentScale = ContentScale.Crop,
        )

        // O vídeo principal usa FIT: aceita qualquer proporção sem cortar rostos,
        // textos ou produtos. A miniatura desfocada preenche apenas o fundo.
        // Marcador de regressão: AspectRatioFrameLayout.RESIZE_MODE_ZOOM não deve
        // voltar a ser usado no PlayerView principal.
        AndroidView(
            factory = {
                (LayoutInflater.from(it).inflate(R.layout.view_video_feed_player, null) as PlayerView).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    this.player = player
                    setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                }
            },
            modifier = Modifier.fillMaxSize(),
            update = {
                it.player = player
                it.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            },
        )

        Box(
            Modifier
                .fillMaxWidth()
                .height(280.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.80f)),
                    ),
                ),
        )

        if (playbackError) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Não foi possível carregar o vídeo.", color = Color.White)
                TextButton(
                    onClick = {
                        playbackError = false
                        player.prepare()
                        if (isActive && isAppForeground && !paused) player.play()
                    },
                ) { Text("Tentar novamente", color = Color.White) }
            }
        }

        AnimatedVisibility(
            visible = heartBurst,
            enter = fadeIn() + scaleIn(initialScale = 0.35f),
            exit = fadeOut() + scaleOut(targetScale = 1.3f),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Icon(
                Icons.Default.Favorite,
                contentDescription = null,
                tint = Color(0xFFFF6A00),
                modifier = Modifier.size(104.dp),
            )
        }

        if (state.user != null && !video.userId.isNullOrBlank()) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 2.dp, end = 2.dp),
            ) {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(42.dp),
                ) {
                    Icon(
                        Icons.Default.MoreVert,
                        "Mais ações",
                        tint = Color.White,
                        modifier = Modifier.size(25.dp),
                    )
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    if (isOwner) {
                        DropdownMenuItem(
                            text = { Text("Excluir vídeo") },
                            leadingIcon = { Icon(Icons.Default.Delete, null) },
                            onClick = {
                                menuExpanded = false
                                showDelete = true
                            },
                        )
                    } else {
                        DropdownMenuItem(
                            text = { Text("Denunciar vídeo") },
                            leadingIcon = { Icon(Icons.Default.Flag, null) },
                            onClick = {
                                menuExpanded = false
                                showReport = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Bloquear criador") },
                            leadingIcon = { Icon(Icons.Default.Block, null) },
                            onClick = {
                                menuExpanded = false
                                showBlock = true
                            },
                        )
                    }
                }
            }
        }

        if (speed != 1f) {
            Text(
                "${speed}x",
                color = Color.White,
                style = MaterialTheme.typography.labelMedium.copy(shadow = textShadow),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(start = 14.dp, top = 18.dp),
            )
        }
        if (paused) {
            Text(
                "Pausado",
                color = Color.White,
                style = MaterialTheme.typography.labelLarge.copy(shadow = textShadow),
                modifier = Modifier.align(Alignment.Center),
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(0.80f)
                .padding(start = 14.dp, end = 18.dp, bottom = 20.dp),
        ) {
            Text(
                video.profile?.displayName ?: "Criador AfiliShop",
                color = Color.White,
                fontSize = 16.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall.copy(shadow = textShadow),
                modifier = Modifier.clickable(
                    enabled = !video.userId.isNullOrBlank(),
                    onClick = onProfile,
                ),
            )

            val caption = video.caption.orEmpty().trim()
            if (caption.isNotBlank()) {
                Spacer(Modifier.height(7.dp))
                val shouldTruncate = caption.length > 120
                val visibleCaption = if (shouldTruncate && !captionExpanded) {
                    caption.take(116).trimEnd() + "… mais"
                } else {
                    caption
                }
                Text(
                    visibleCaption,
                    color = Color.White,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    style = MaterialTheme.typography.bodyMedium.copy(shadow = textShadow),
                    maxLines = if (captionExpanded) 6 else 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable(enabled = shouldTruncate) {
                        captionExpanded = !captionExpanded
                    },
                )
            }

            AnimatedVisibility(
                visible = showProductCard,
                enter = fadeIn(
                    animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                ) + slideInVertically(
                    animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                    initialOffsetY = { height -> height / 3 },
                ) + scaleIn(
                    animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                    initialScale = 0.95f,
                ),
                exit = fadeOut(animationSpec = tween(140)) + slideOutVertically(
                    animationSpec = tween(140),
                    targetOffsetY = { height -> height / 4 },
                ) + scaleOut(animationSpec = tween(140), targetScale = 0.98f),
            ) {
                Card(
                    onClick = ::openProduct,
                    modifier = Modifier.padding(top = 10.dp).widthIn(max = 310.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.94f)),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFFFFF2E8)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (!productImage.isNullOrBlank()) {
                                AsyncImage(
                                    model = productImage,
                                    contentDescription = productTitle ?: "Produto",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                )
                            } else {
                                Icon(Icons.Default.ShoppingBag, null, tint = Color(0xFFFF6A00))
                            }
                        }
                        Column(Modifier.weight(1f).padding(horizontal = 9.dp)) {
                            Text(
                                productTitle ?: "Ver produto",
                                color = Color(0xFF111827),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            productPrice?.takeIf { it > 0 }?.let { price ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        formatter.format(price),
                                        color = Color(0xFFFF6A00),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                    productDiscount?.let { discount ->
                                        Text(
                                            "-${discount.roundToInt()}%",
                                            color = Color(0xFF15803D),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(start = 5.dp),
                                        )
                                    }
                                }
                            }
                        }
                        Text(
                            "Ver oferta",
                            color = Color(0xFFFF6A00),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier.padding(bottom = 52.dp)
                .align(Alignment.BottomEnd)
                .padding(end = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier.size(54.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(
                            enabled = !video.userId.isNullOrBlank(),
                            onClick = onProfile,
                        )
                        .padding(2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!video.profile?.avatarUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = video.profile?.avatarUrl,
                            contentDescription = "Abrir perfil",
                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(Color(0xFF232323)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Default.Person,
                                "Abrir perfil",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFF3B30))
                        .border(1.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Add, "Abrir criador", tint = Color.White, modifier = Modifier.size(13.dp))
                }
            }

            Spacer(Modifier.height(8.dp))
            IconButton(
                onClick = ::requestLike,
                enabled = state.user != null && !likePending,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    if (liked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    "Curtir",
                    tint = if (liked) Color(0xFFFF3B30) else Color.White,
                    modifier = Modifier.size(34.dp),
                )
            }
            VideoActionCount(compactCount(likes), textShadow)

            Spacer(Modifier.height(5.dp))
            IconButton(onClick = onComments, modifier = Modifier.size(48.dp)) {
                Icon(
                    Icons.Default.ChatBubbleOutline,
                    "Comentários",
                    tint = Color.White,
                    modifier = Modifier.size(34.dp),
                )
            }
            VideoActionCount(compactCount(comments), textShadow)

            Spacer(Modifier.height(5.dp))
            IconButton(
                onClick = ::requestSave,
                enabled = state.user != null && !savePending,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    if (saved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                    "Salvar",
                    tint = if (saved) Color(0xFFFFD54F) else Color.White,
                    modifier = Modifier.size(34.dp),
                )
            }
            VideoActionCount(compactCount(saves), textShadow)

            Spacer(Modifier.height(5.dp))
            IconButton(onClick = ::shareVideo, modifier = Modifier.size(48.dp)) {
                Icon(
                    Icons.Default.Share,
                    "Compartilhar",
                    tint = Color.White,
                    modifier = Modifier.size(34.dp),
                )
            }
            VideoActionCount(compactCount(shares), textShadow)

            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier.size(40.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .graphicsLayer { rotationZ = vinylRotation }
                        .clip(CircleShape)
                        .background(Color(0xFF151515))
                        .border(2.dp, Color(0xFF4B4B4B), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.MusicNote,
                        "Áudio",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoActionCount(label: String, shadow: Shadow) {
    Text(
        label,
        color = Color.White,
        fontSize = 12.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Bold,
        style = MaterialTheme.typography.labelSmall.copy(shadow = shadow),
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun compactCount(value: Int): String = when {
    value >= 1_000_000 -> String.format(Locale("pt", "BR"), "%.1f mi", value / 1_000_000.0)
    value >= 1_000 -> String.format(Locale("pt", "BR"), "%.1f mil", value / 1_000.0)
    else -> value.toString()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VideoCommentsSheet(
    viewModel: AfiliShopViewModel,
    videoId: String,
    onDismiss: () -> Unit,
    onLogin: () -> Unit,
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var comment by remember(videoId) { mutableStateOf("") }
    var commentSending by remember(videoId) { mutableStateOf(false) }
    var menuComment by remember { mutableStateOf<VideoComment?>(null) }
    var reportComment by remember { mutableStateOf<VideoComment?>(null) }
    var replyingTo by remember(videoId) { mutableStateOf<VideoComment?>(null) }
    val focusRequester = remember(videoId) { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    LaunchedEffect(videoId) {
        delay(320)
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    reportComment?.let { selected ->
        ReportReasonDialog(
            title = "Denunciar comentário",
            onDismiss = { reportComment = null },
            onReason = { reason ->
                reportComment = null
                viewModel.reportVideoComment(selected.id, selected.userId, reason)
            },
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 340.dp, max = 680.dp)
                .navigationBarsPadding()
                .imePadding(),
        ) {
            Text(
                "Comentários • ${state.videoComments.size}",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
            )

            when {
                state.isCommentsLoading -> Box(
                    Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }

                state.videoComments.isEmpty() -> Box(
                    Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center,
                ) { Text("Seja o primeiro a comentar.", color = MaterialTheme.colorScheme.onSurfaceVariant) }

                else -> LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(state.videoComments, key = VideoComment::id) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = if (item.parentId == null) 0.dp else 28.dp,
                                    top = 7.dp,
                                    bottom = 7.dp,
                                ),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Box(
                                modifier = Modifier.size(38.dp).clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (!item.profile?.avatarUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = item.profile?.avatarUrl,
                                        contentDescription = null,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop,
                                    )
                                } else Icon(Icons.Default.Person, null, modifier = Modifier.size(22.dp))
                            }
                            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                Text(
                                    item.profile?.displayName ?: "Usuário AfiliShop",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(item.content, style = MaterialTheme.typography.bodyMedium)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        relativeTime(item.createdAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (state.user != null) {
                                        TextButton(
                                            onClick = {
                                                replyingTo = item
                                                focusRequester.requestFocus()
                                                keyboardController?.show()
                                            },
                                            contentPadding = PaddingValues(horizontal = 9.dp, vertical = 0.dp),
                                        ) {
                                            Text(
                                                "Responder",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                    }
                                }
                            }
                            if (state.user != null) {
                                Box {
                                    IconButton(onClick = { menuComment = item }, modifier = Modifier.size(36.dp)) {
                                        Icon(Icons.Default.MoreVert, "Ações do comentário")
                                    }
                                    DropdownMenu(
                                        expanded = menuComment?.id == item.id,
                                        onDismissRequest = { menuComment = null },
                                    ) {
                                        if (state.user?.id == item.userId) {
                                            DropdownMenuItem(
                                                text = { Text("Excluir") },
                                                leadingIcon = { Icon(Icons.Default.Delete, null) },
                                                onClick = {
                                                    menuComment = null
                                                    viewModel.deleteVideoComment(videoId, item.id)
                                                },
                                            )
                                        } else {
                                            DropdownMenuItem(
                                                text = { Text("Denunciar") },
                                                leadingIcon = { Icon(Icons.Default.Flag, null) },
                                                onClick = {
                                                    menuComment = null
                                                    reportComment = item
                                                },
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Bloquear conta") },
                                                leadingIcon = { Icon(Icons.Default.Block, null) },
                                                onClick = {
                                                    menuComment = null
                                                    viewModel.blockCreator(item.userId)
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                replyingTo?.let { target ->
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Respondendo a ${target.profile?.displayName ?: "Usuário AfiliShop"}",
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            IconButton(onClick = { replyingTo = null }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Default.Close, "Cancelar resposta")
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = comment,
                        onValueChange = { comment = it.take(500) },
                        modifier = Modifier.weight(1f).focusRequester(focusRequester),
                        placeholder = {
                            Text(
                                if (replyingTo == null) "Adicionar comentário" else "Escreva sua resposta",
                            )
                        },
                        maxLines = 3,
                        enabled = !commentSending,
                    )
                    IconButton(
                        onClick = {
                            val text = comment.trim()
                            if (text.isNotEmpty() && !commentSending) {
                                commentSending = true
                                val parentId = replyingTo?.id
                                viewModel.addVideoComment(videoId, text, parentId) { added ->
                                    commentSending = false
                                    if (added) {
                                        comment = ""
                                        replyingTo = null
                                    } else {
                                        Toast.makeText(
                                            context,
                                            "Não foi possível publicar o comentário. Tente novamente.",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                            }
                        },
                        enabled = comment.isNotBlank() && !commentSending,
                        modifier = Modifier.padding(start = 5.dp),
                    ) {
                        if (commentSending) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(Icons.Default.Send, "Enviar", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportReasonDialog(
    title: String,
    onDismiss: () -> Unit,
    onReason: (String) -> Unit,
) {
    val reasons = listOf("Spam ou golpe", "Conteúdo impróprio", "Assédio", "Informação enganosa", "Outro")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                reasons.forEach { reason ->
                    TextButton(onClick = { onReason(reason) }, modifier = Modifier.fillMaxWidth()) {
                        Text(reason, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
private fun ConfirmModerationDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

private fun relativeTime(raw: String?): String {
    val instant = raw?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return "Agora"
    val duration = Duration.between(instant, Instant.now()).coerceAtLeast(Duration.ZERO)
    return when {
        duration.toDays() >= 1 -> "${duration.toDays()}d"
        duration.toHours() >= 1 -> "${duration.toHours()}h"
        duration.toMinutes() >= 1 -> "${duration.toMinutes()}min"
        else -> "Agora"
    }
}
