package com.afilishop.app.ui.components

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.view.TextureView
import android.widget.FrameLayout
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.afilishop.app.data.CachedGift
import com.afilishop.app.model.cinematicGiftOpacity
import kotlinx.coroutines.delay

/**
 * Hardware-composited texture: mask only the video layer, never the Agora camera.
 * No per-frame bitmap copies, chroma-key or brightness-based transparency.
 */
private class FeatheredGiftView(context: Context) : FrameLayout(context) {
    val texture = TextureView(context).apply { isOpaque = false }
    private val topMask = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }
    private val sideMask = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }
    init {
        setBackgroundColor(Color.TRANSPARENT)
        setLayerType(LAYER_TYPE_HARDWARE, null)
        addView(texture, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        // Top 15/65 of the gift viewport fades into the live; below that RGB is untouched.
        topMask.shader = LinearGradient(0f, 0f, 0f, h * (15f / 65f),
            intArrayOf(0x00000000, 0x18000000, 0x78000000, 0xE5000000.toInt(), Color.BLACK),
            floatArrayOf(0f, .25f, .5f, .8f, 1f), Shader.TileMode.CLAMP)
        sideMask.shader = LinearGradient(0f, 0f, w.toFloat(), 0f,
            intArrayOf(Color.TRANSPARENT, Color.BLACK, Color.BLACK, Color.TRANSPARENT),
            floatArrayOf(0f, .025f, .975f, 1f), Shader.TileMode.CLAMP)
    }
    override fun dispatchDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) return
        val layer = canvas.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null)
        super.dispatchDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), topMask)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), sideMask)
        canvas.restoreToCount(layer)
    }
}

@Composable
internal fun CinematicMp4Gift(gift: CachedGift, sound: Boolean, onPeak: (Boolean) -> Unit,
    onVisible: (Boolean) -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val player = remember(gift.animation) { ExoPlayer.Builder(context).build() }
    val view = remember(player) { FeatheredGiftView(context).apply { alpha = 0f } }
    val done by rememberUpdatedState(onDone)
    val visible by rememberUpdatedState(onVisible)
    val peak by rememberUpdatedState(onPeak)
    var firstFrame by remember(player) { mutableStateOf(false) }

    DisposableEffect(player, lifecycle) {
        var active = true
        var finished = false
        fun finish() {
            if (!active || finished) return
            finished = true
            view.alpha = 0f
            player.pause()
            peak(false)
            visible(false)
            done()
        }
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                if (active && !finished && !firstFrame) {
                    firstFrame = true
                    visible(true)
                }
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) finish()
            }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) { finish() }
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) finish()
        }
        player.addListener(listener)
        player.repeatMode = Player.REPEAT_MODE_OFF
        player.volume = if (sound && gift.config.hasAudio) .7f else 0f
        player.setVideoTextureView(view.texture)
        player.setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(requireNotNull(gift.animation))))
        player.prepare()
        player.playWhenReady = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        lifecycle.addObserver(observer)
        onDispose {
            active = false
            lifecycle.removeObserver(observer)
            player.removeListener(listener)
            player.clearVideoTextureView(view.texture)
            player.release()
            view.alpha = 0f
            peak(false)
            visible(false)
        }
    }
    LaunchedEffect(player, sound) {
        player.volume = if (sound && gift.config.hasAudio) .7f else 0f
    }
    LaunchedEffect(player, firstFrame) {
        if (!firstFrame) return@LaunchedEffect
        var lastPeak = false
        while (true) {
            val position = player.currentPosition
            val duration = player.duration.takeIf { it > 0 } ?: gift.config.durationMs
            view.alpha = cinematicGiftOpacity(position, duration)
            val atPeak = player.isPlaying && position >= gift.config.peakStart && position < gift.config.peakEnd
            if (atPeak != lastPeak) { lastPeak = atPeak; peak(atPeak) }
            if (player.playbackState == Player.STATE_ENDED) break
            delay(16)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        // Contain, not stretch/crop. In tall phones 3:4 assets may have narrow side margins.
        val ratio = gift.config.canvas.width.toFloat() / gift.config.canvas.height
        val videoWidth = minOf(maxWidth, maxHeight * ratio)
        val videoHeight = videoWidth / ratio
        AndroidView(factory = { view }, modifier = Modifier.width(videoWidth).height(videoHeight))
    }
}
