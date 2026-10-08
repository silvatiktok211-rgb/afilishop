package com.afilishop.app.ui.components

import android.view.LayoutInflater
import android.view.TextureView
import android.graphics.Bitmap
import kotlinx.coroutines.delay
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import com.afilishop.app.R
import com.afilishop.app.data.profileCoverAudioAllowed

/** A cover loops visually; its first-visit audio stops after one pass, on scrolling, or on backgrounding. */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun ProfileCoverVideo(
    url: String,
    ownerId: String?,
    viewerId: String?,
    serverAudioEnabled: Boolean,
    visible: Boolean,
    claimFirstAudio: suspend () -> Boolean,
    modifier: Modifier = Modifier,
    onError: (Boolean) -> Unit = {},
    onPlayerCreated: (ExoPlayer) -> Unit = {},
    onReflectionFrame: ((Bitmap?) -> Unit)? = null,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val claim by rememberUpdatedState(claimFirstAudio)
    val reportError by rememberUpdatedState(onError)
    val playerCreated by rememberUpdatedState(onPlayerCreated)
    val reflect by rememberUpdatedState(onReflectionFrame)
    var playerView by remember(url, ownerId, viewerId) { mutableStateOf<AfiliVideoPlayerView?>(null) }
    val canPlayAudio = profileCoverAudioAllowed(ownerId, serverAudioEnabled) && ownerId != viewerId
    var resumed by remember(lifecycle) { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    var ready by remember(url, viewerId) { mutableStateOf(false) }
    var hasAudio by remember(url, viewerId) { mutableStateOf(false) }
    var attemptedAudio by remember(url, viewerId) { mutableStateOf(false) }
    var audible by remember(url, viewerId) { mutableStateOf(false) }
    val player = remember(url, ownerId, viewerId) {
        ExoPlayer.Builder(context).build().apply {
            setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            setHandleAudioBecomingNoisy(true)
            repeatMode = Player.REPEAT_MODE_ONE
            volume = 0f
            setMediaItem(MediaItem.fromUri(url))
        }
    }
    DisposableEffect(player, lifecycle) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) { ready = state == Player.STATE_READY }
            override fun onTracksChanged(tracks: Tracks) { hasAudio = tracks.isTypeSelected(C.TRACK_TYPE_AUDIO) }
            override fun onVolumeChanged(volume: Float) { audible = volume > 0f }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) player.volume = 0f
            }
            override fun onPlayerError(error: PlaybackException) {
                player.volume = 0f
                player.pause()
                reportError(true)
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            resumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                player.volume = 0f
                player.pause()
            }
        }
        player.addListener(listener)
        lifecycle.addObserver(observer)
        reportError(false)
        playerCreated(player)
        player.prepare()
        onDispose {
            lifecycle.removeObserver(observer)
            player.removeListener(listener)
            player.volume = 0f
            player.release()
        }
    }
    LaunchedEffect(player, visible, resumed, ready, hasAudio, canPlayAudio) {
        if (!visible || !resumed) {
            player.volume = 0f
            player.pause()
            return@LaunchedEffect
        }
        if (!canPlayAudio) player.volume = 0f
        player.play()
        if (ready && hasAudio && canPlayAudio && !attemptedAudio) {
            attemptedAudio = true
            if (claim()) {
                // The effect is cancelled if this cover leaves the screen while the claim is in flight.
                player.seekTo(0)
                player.volume = 1f
                player.play()
            }
        }
    }
    // Sample the existing TextureView, never create a second player or audio stream.
    LaunchedEffect(player, playerView, visible, resumed, ready) {
        if (reflect == null || !visible || !resumed || !ready) return@LaunchedEffect
        val texture = playerView?.videoSurfaceView as? TextureView ?: return@LaunchedEffect
        while (true) {
            if (texture.isAvailable) {
                runCatching {
                    texture.getBitmap(16, 6)?.let { sample ->
                        try { Bitmap.createScaledBitmap(sample, 128, 48, true) }
                        finally { sample.recycle() }
                    }
                }.getOrNull()?.let { reflect?.invoke(it) }
            }
            delay(500)
        }
    }
    Box(modifier.clipToBounds()) {
        AndroidView(
            factory = { (LayoutInflater.from(it).inflate(R.layout.afilishop_profile_cover_player, null, false) as AfiliVideoPlayerView).apply {
                this.player = player
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                clipChildren = true
                clipToPadding = true
                playerView = this
            } },
            update = { it.player = player },
            modifier = Modifier.fillMaxSize(),
        )
        if (audible) {
            IconButton(
                onClick = { player.volume = 0f },
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = 36.dp).size(48.dp),
            ) {
                Box(Modifier.size(32.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.VolumeOff, "Silenciar capa", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

