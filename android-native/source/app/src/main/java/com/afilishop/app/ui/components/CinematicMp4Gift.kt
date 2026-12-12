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
import com.afilishop.app.model.cinematicScaleX
import com.afilishop.app.model.cinematicStalled
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/**
 * Hardware-composited texture: mask only the video layer, never the Agora camera.
 * No per-frame bitmap copies, chroma-key or brightness-based transparency.
 */
private class FeatheredGiftView(context: Context, private val aspect: Float, private val fadeFraction: Float) : FrameLayout(context) {
    val texture = TextureView(context).apply { isOpaque = false }
    private val topMask = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }
    private val sideMask = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }
    init {
        setBackgroundColor(Color.TRANSPARENT)
        addView(texture, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        texture.setTransform(android.graphics.Matrix().apply {
            setScale(cinematicScaleX(w, h, aspect), 1f, w / 2f, h / 2f)
        })
        // Only feather the upper strip. Preserve dark fur and violet highlights.
        topMask.shader = LinearGradient(0f, 0f, 0f, h * fadeFraction,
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
    val aspect = gift.config.canvas.width.toFloat() / gift.config.canvas.height
    val fadeFraction = if (gift.config.id in setOf("cervo-celestial", "31b9be22-bae2-457c-b9c7-11d082206888")) 10f / 65f else 15f / 65f
    val view = remember(context, gift.animation, lifecycle, fadeFraction) {
        FeatheredGiftView(context, aspect, fadeFraction).apply { alpha = 0f }
    }
    val done by rememberUpdatedState(onDone)
    val visible by rememberUpdatedState(onVisible)
    val peak by rememberUpdatedState(onPeak)
    val soundEnabled by rememberUpdatedState(sound && gift.config.hasAudio)
    DisposableEffect(view, lifecycle) {
        val handler = Handler(Looper.getMainLooper())
        var player: ExoPlayer? = null
        var finished = false
        var rendered = false
        var lastPosition = -1L
        var lastProgress = SystemClock.elapsedRealtime()
        var inPeak = false
        var lastVolume = -1f
        lateinit var listener: Player.Listener
        lateinit var tick: Runnable
        fun finish(notify: Boolean = true) {
            if (finished) return
            finished = true
            handler.removeCallbacks(tick)
            view.alpha = 0f
            peak(false)
            visible(false)
            val old = player
            player = null
            if (old != null) {
                runCatching { old.removeListener(listener) }
                runCatching { old.clearVideoTextureView(view.texture) }
                runCatching { old.release() }
            }
            if (notify) done()
        }
        fun requestFinish() {
            // Release outside Media3 callbacks, including synchronous setup errors.
            handler.post { finish() }
        }
        listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                if (finished || rendered) return
                rendered = true
                lastProgress = SystemClock.elapsedRealtime()
                visible(true)
                handler.removeCallbacks(tick)
                handler.post(tick)
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) requestFinish()
            }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) = requestFinish()
        }
        tick = Runnable {
            val current = player ?: return@Runnable
            if (finished) return@Runnable
            val now = SystemClock.elapsedRealtime()
            val position = current.currentPosition
            if (rendered && position > lastPosition) {
                lastPosition = position
                lastProgress = now
            }
            if (current.playbackState == Player.STATE_ENDED || cinematicStalled(now, lastProgress, rendered)) {
                finish()
                return@Runnable
            }
            val volume = if (soundEnabled) .7f else 0f
            if (lastVolume != volume) {
                current.volume = volume
                lastVolume = volume
            }
            val duration = current.duration.takeIf { it > 0 } ?: gift.config.durationMs
            val stalled = now - lastProgress > 750L
            val opacity = if (rendered && !stalled) cinematicGiftOpacity(position, duration) else 0f
            if (view.alpha != opacity) view.alpha = opacity
            val atPeak = rendered && current.isPlaying && !stalled &&
                position >= gift.config.peakStart && position < gift.config.peakEnd
            if (atPeak != inPeak) { inPeak = atPeak; peak(atPeak) }
            val fading = rendered && (position < 300L || duration - position <= 400L)
            if (!finished) handler.postDelayed(tick, if (fading) 32L else 80L)
        }
        fun start() {
            if (finished || player != null) return
            try {
                lastProgress = SystemClock.elapsedRealtime()
                val current = ExoPlayer.Builder(context).build()
                player = current
                current.addListener(listener)
                current.repeatMode = Player.REPEAT_MODE_OFF
                current.volume = if (soundEnabled) .7f else 0f
                current.setVideoTextureView(view.texture)
                current.setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(requireNotNull(gift.animation))))
                current.prepare()
                current.playWhenReady = true
                handler.post(tick)
            } catch (_: Exception) {
                requestFinish()
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> start()
                Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY -> finish()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) start()
        onDispose {
            lifecycle.removeObserver(observer)
            finish(notify = false)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        val width = minOf(maxWidth, maxHeight * aspect)
        key(view) {
            AndroidView(factory = { view }, modifier = Modifier.width(width).fillMaxHeight())
        }
    }
}
