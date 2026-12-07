package com.afilishop.app.ui.screens

import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.material.icons.filled.Visibility
import com.afilishop.app.data.BannerAudience
import android.net.Uri
import android.view.LayoutInflater
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.WorkspacePremium
import com.afilishop.app.ui.components.AfiliCard as Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.afilishop.app.BuildConfig
import com.afilishop.app.R
import com.afilishop.app.model.Banner
import com.afilishop.app.util.openHttpUrl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun BannerCarousel(
    banners: List<Banner>,
    onProduct: (String) -> Unit,
    playbackAllowed: Boolean,
    showMediaFallback: Boolean,
    onActiveMediaSettled: (Boolean) -> Unit,
) {
    if (banners.isEmpty()) return
    val context = LocalContext.current
    val pagerState = rememberPagerState(pageCount = { banners.size })
    val scope = rememberCoroutineScope()
    val audience = remember(context) { BannerAudience(context.applicationContext) }
    val appInForeground = bannerAppInForeground()
    var muted by rememberSaveable { mutableStateOf(true) }
    var failedMedia by remember { mutableStateOf<Banner?>(null) }
    val activeIndex = pagerState.settledPage.coerceIn(0, banners.lastIndex)
    val activeBanner = banners[activeIndex]

    LaunchedEffect(banners.size) {
        if (pagerState.currentPage > banners.lastIndex) pagerState.scrollToPage(banners.lastIndex)
    }
    LaunchedEffect(activeBanner, activeIndex, banners.size, playbackAllowed, appInForeground, pagerState.isScrollInProgress, failedMedia) {
        if (!playbackAllowed || !appInForeground || pagerState.isScrollInProgress || banners.size < 2) return@LaunchedEffect
        if (!activeBanner.isVideo() || failedMedia == activeBanner) {
            delay(6_000L)
            pagerState.animateScrollToPage((activeIndex + 1) % banners.size)
        }
    }

    BoxWithConstraints {
        // Same mobile/desktop minimum heights and object-cover framing as PremiumHeroCarousel.
        val isWideBanner = maxWidth >= 640.dp
        val bannerHeight = if (isWideBanner) 240.dp else 220.dp
        HorizontalPager(
            state = pagerState,
            key = { banners[it].id },
            beyondViewportPageCount = 0,
            modifier = Modifier.fillMaxWidth().height(bannerHeight).testTag("home-banner-pager"),
        ) { index ->
            val banner = banners[index]
            val media = banner.resolvedMediaUrl(BuildConfig.API_BASE_URL)
            val isActive = index == pagerState.currentPage && !pagerState.isScrollInProgress
            var halfVisible by remember(banner) { mutableStateOf(false) }
            var showCount by remember(banner, isActive) { mutableStateOf(false) }
            var total by remember(banner) { mutableStateOf<Long?>(null) }
            LaunchedEffect(showCount, media) {
                if (showCount && media != null) {
                    launch { audience.count(banner.id, media, false)?.let { total = it } }
                    delay(3000)
                    showCount = false
                }
            }
            var mediaSucceeded by remember(banner) { mutableStateOf<Boolean?>(null) }
            val openBanner = {
                val link = banner.resolvedLinkUrl(BuildConfig.API_BASE_URL)
                if (link != null) {
                    val productId = Uri.parse(link).path?.takeIf { it.startsWith("/produto/") }
                        ?.removePrefix("/produto/")?.substringBefore('/')?.takeIf(String::isNotBlank)
                    if (productId != null) onProduct(productId) else context.openHttpUrl(link)
                }
                Unit
            }
            LaunchedEffect(isActive, mediaSucceeded, media) {
                if (isActive) {
                    if (media == null) mediaSucceeded = false
                    mediaSucceeded?.let { success ->
                        failedMedia = if (success) null else banner
                        onActiveMediaSettled(success)
                    }
                }
            }
            Card(
                modifier = Modifier.fillMaxSize().onGloballyPositioned { coords ->
                    val bounds = coords.boundsInWindow()
                    halfVisible = coords.size.height > 0 && bounds.height * 2 >= coords.size.height
                },
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Box(Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp))) {
                    if (media != null) {
                        if (banner.isVideo()) {
                            HomeBannerVideo(
                                url = media,
                                isActive = isActive,
                                playbackAllowed = playbackAllowed && appInForeground,
                                muted = muted,
                                visible = halfVisible,
                                onWatched = { scope.launch { audience.count(banner.id, media, true)?.let { total = it } } },
                                onMediaSettled = { mediaSucceeded = it },
                                onEnded = {
                                    if (isActive && banners.size > 1) scope.launch {
                                        pagerState.animateScrollToPage((index + 1) % banners.size)
                                    }
                                },
                            )
                        } else {
                            // The application's Coil loader already includes animated GIF/WebP decoders.
                            AsyncImage(
                                model = media,
                                contentDescription = banner.title ?: "Banner AfiliShop",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                                onSuccess = { mediaSucceeded = true },
                                onError = { mediaSucceeded = false },
                            )
                        }
                    }
                    if (mediaSucceeded == false || (showMediaFallback && mediaSucceeded != true && isActive)) {
                        Box(Modifier.fillMaxSize().background(Color(0xFF242424)), contentAlignment = Alignment.Center) {
                            Text(
                                "Não foi possível carregar este banner.",
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(20.dp),
                            )
                        }
                    }
                    // The site does not darken a media-only banner. Apply its gradient only to text banners.
                    if (!banner.title.isNullOrBlank() || !banner.subtitle.isNullOrBlank()) {
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.25f), Color.Black.copy(alpha = 0.75f)),
                        )))
                        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(if (isWideBanner) 24.dp else 20.dp)) {
                            Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.15f)) {
                                Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Default.WorkspacePremium, null, tint = Color(0xFFFDE047), modifier = Modifier.size(12.dp))
                                    Text("VITRINE DOS AFILIADOS", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                }
                            }
                            banner.title?.takeIf(String::isNotBlank)?.let {
                                Text(it, color = Color.White, fontWeight = FontWeight.Bold,
                                    fontSize = if (isWideBanner) 36.sp else 24.sp,
                                    lineHeight = if (isWideBanner) 38.sp else 25.sp,
                                    modifier = Modifier.fillMaxWidth(0.8f).padding(top = 8.dp))
                            }
                            banner.subtitle?.takeIf(String::isNotBlank)?.let {
                                Text(it, color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp, maxLines = 2,
                                    modifier = Modifier.fillMaxWidth(0.85f).padding(top = 6.dp))
                            }
                            Surface(modifier = Modifier.padding(top = 12.dp).height(36.dp), shape = CircleShape,
                                color = Color.White, contentColor = MaterialTheme.colorScheme.primary) {
                                Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Default.WorkspacePremium, null, modifier = Modifier.size(16.dp))
                                    Text("Ver mais", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    // Keep links tappable above the native video surface; audio stays in a separate button above it.
                    Box(Modifier.fillMaxSize().clickable(onClickLabel = "Abrir link do banner", onClick = openBanner))
                    if (banner.isVideo()) {
                        val corner = if (banner.title.isNullOrBlank() && banner.subtitle.isNullOrBlank()) Alignment.BottomStart else Alignment.TopStart
                        Box(Modifier.align(corner).padding(8.dp).size(if (showCount) 150.dp else 44.dp, 44.dp)
                            .clickable(onClickLabel = "Consultar visualizações") { showCount = !showCount },
                            contentAlignment = Alignment.Center) {
                            Row(Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.60f))
                                .padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Visibility, "Visualizações", tint = Color.White, modifier = Modifier.size(15.dp))
                                if (showCount) Text(total?.let { "  $it " + if (it == 1L) "pessoa" else "pessoas" } ?: "  —",
                                    color = Color.White, fontSize = 12.sp)
                            }
                        }
                        Surface(
                            modifier = Modifier.align(Alignment.TopEnd).padding(12.dp).size(36.dp),
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.35f),
                            contentColor = Color.White,
                        ) {
                            IconButton(onClick = { muted = !muted }) {
                                Icon(
                                    if (muted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                                    contentDescription = if (muted) "Ativar som do banner" else "Silenciar banner",
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        if (banners.size > 1) {
            Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                banners.indices.forEach { index ->
                    Box(Modifier.width(if (index == activeIndex) 24.dp else 6.dp).height(6.dp).clip(CircleShape)
                        .background(if (index == activeIndex) Color.White else Color.White.copy(alpha = 0.5f))
                        .clickable(onClickLabel = "Ir para banner ${index + 1}") {
                            scope.launch { pagerState.animateScrollToPage(index) }
                        })
                }
            }
        }
    }
}

@Composable
private fun bannerAppInForeground(): Boolean {
    val owner = LocalLifecycleOwner.current
    var resumed by remember(owner) { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, _ -> resumed = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    return resumed
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun HomeBannerVideo(
    url: String,
    isActive: Boolean,
    playbackAllowed: Boolean,
    muted: Boolean,
    visible: Boolean,
    onWatched: () -> Unit,
    onMediaSettled: (Boolean) -> Unit,
    onEnded: () -> Unit,
) {
    val context = LocalContext.current
    val settled by rememberUpdatedState(onMediaSettled)
    val ended by rememberUpdatedState(onEnded)
    val active by rememberUpdatedState(isActive)
    var wasActive by remember(url) { mutableStateOf(false) }
    val player = remember(url) {
        ExoPlayer.Builder(context, DefaultRenderersFactory(context).setEnableDecoderFallback(true)).build().apply {
            setMediaItem(MediaItem.fromUri(url))
            repeatMode = Player.REPEAT_MODE_OFF
            volume = 0f
            playWhenReady = false
        }
    }
    val watched by rememberUpdatedState(onWatched)
    val eligible = visible && isActive && playbackAllowed
    val currentlyEligible by rememberUpdatedState(eligible)
    var startPosition by remember(player) { mutableStateOf(0L) }
    var reported by remember(player) { mutableStateOf(false) }
    fun checkWatchTime(atEnd: Boolean) {
        val duration = player.duration
        if (!currentlyEligible || reported || duration <= 0L) return
        val position = if (atEnd) duration else player.currentPosition
        if (position - startPosition >= minOf(duration, 3000L)) {
            reported = true
            watched()
        }
    }
    LaunchedEffect(player, eligible) {
        startPosition = player.currentPosition
        if (eligible) while (!reported) {
            if (player.currentPosition < startPosition) startPosition = 0L
            if (player.isPlaying) checkWatchTime(false)
            delay(100)
        }
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() { settled(true) }
            override fun onPlayerError(error: PlaybackException) { settled(false) }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) settled(true)
                if (playbackState == Player.STATE_ENDED && active) { checkWatchTime(true); ended() }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    LaunchedEffect(player, isActive, playbackAllowed, muted) {
        try {
            player.volume = if (muted) 0f else 1f
            if (isActive && !wasActive) player.seekTo(0)
            wasActive = isActive
            // Prepare the hero while the startup gate is waiting for usable media.
            // READY releases that gate; autoplay is still restricted to the visible Home.
            if (isActive && player.playbackState == Player.STATE_IDLE) player.prepare()
            player.playWhenReady = isActive && playbackAllowed
            if (player.playWhenReady) {
                player.play()
            } else player.pause()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            settled(false)
        }
    }
    AndroidView(
        factory = {
            (LayoutInflater.from(it).inflate(R.layout.view_banner_player, null) as PlayerView).apply {
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                this.player = player
            }
        },
        update = { it.player = player },
        onRelease = { it.player = null },
        modifier = Modifier.fillMaxSize(),
    )
}

