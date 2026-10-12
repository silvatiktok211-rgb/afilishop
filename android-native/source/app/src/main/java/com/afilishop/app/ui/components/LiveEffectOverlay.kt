package com.afilishop.app.ui.components

import android.graphics.Color as AndroidColor
import android.view.LayoutInflater
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.afilishop.app.R
import com.afilishop.app.model.LiveEffect
import kotlinx.coroutines.delay

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun LiveEffectOverlay(effect: LiveEffect, onFinished: () -> Unit, soundOn: Boolean = true) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val finished by rememberUpdatedState(onFinished)
    LaunchedEffect(effect.id) { delay(if (effect.videoUrl != null) 8_000 else 4_500); finished() }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val video = effect.videoUrl?.takeIf { it.startsWith("https://") }
        if (video != null) {
            val player = remember(effect.id) { ExoPlayer.Builder(context).build() }
            DisposableEffect(player, lifecycle) {
                val listener = object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) { if (playbackState == Player.STATE_ENDED) finished() }
                    override fun onPlayerError(error: androidx.media3.common.PlaybackException) { finished() }
                }
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_STOP) player.pause()
                    if (event == Lifecycle.Event.ON_START) player.play()
                }
                player.addListener(listener)
                player.volume = if (!soundOn) 0f else if (effect.welcome) 1f else .7f
                player.setMediaItem(MediaItem.fromUri(video)); player.prepare()
                player.playWhenReady = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                lifecycle.addObserver(observer)
                onDispose { lifecycle.removeObserver(observer); player.removeListener(listener); player.release() }
            }
            LaunchedEffect(player, soundOn) { player.volume = if (!soundOn) 0f else if (effect.welcome) 1f else .7f }
            AndroidView(factory = { LayoutInflater.from(it).inflate(R.layout.afilishop_live_effect_player, null) as PlayerView }, update = { it.player = player; it.setShutterBackgroundColor(AndroidColor.TRANSPARENT) }, modifier = Modifier.fillMaxWidth().fillMaxHeight(.65f))
        } else if (effect.imageUrl != null) AsyncImage(effect.imageUrl, null, Modifier.size(if (effect.welcome) 100.dp else 180.dp), contentScale = ContentScale.Fit)
        else Text(effect.emoji ?: "✨", fontSize = 90.sp)
        Text(effect.text, color = Color.White, modifier = Modifier.align(Alignment.Center).padding(top = 220.dp, start = 20.dp, end = 20.dp).background(Color.Black.copy(alpha = .65f), RoundedCornerShape(18.dp)).padding(12.dp))
    }
}
