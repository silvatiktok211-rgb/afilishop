package com.afilishop.app.ui.components

import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import com.afilishop.app.data.CachedGift
import com.afilishop.app.data.GiftPackageCache
import com.afilishop.app.model.LiveEffect
import com.opensource.svgaplayer.SVGACallback
import com.opensource.svgaplayer.SVGAImageView
import com.opensource.svgaplayer.SVGAParser
import com.opensource.svgaplayer.SVGASoundManager
import com.opensource.svgaplayer.SVGAVideoEntity
import com.tencent.qgame.animplayer.AnimConfig
import com.tencent.qgame.animplayer.AnimView
import com.tencent.qgame.animplayer.inter.IAnimListener
import com.tencent.qgame.animplayer.util.ScaleType
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

@Composable
fun PackagedLiveGift(effect: LiveEffect, soundOn: Boolean, onPeak: (Boolean) -> Unit, onFinished: () -> Unit,
    onCinematic: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val cache = remember(context) { GiftPackageCache(context) }
    val finishCallback by rememberUpdatedState(onFinished)
    val done = remember(effect.id) {
        val completed = java.util.concurrent.atomic.AtomicBoolean(false)
        val complete: () -> Unit = { if (completed.compareAndSet(false, true)) finishCallback() }
        complete
    }
    val peak by rememberUpdatedState(onPeak)
    var asset by remember(effect.id) { mutableStateOf<CachedGift?>(null) }
    var inPeak by remember(effect.id) { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, effect.id) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) done() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); peak(false) }
    }

    LaunchedEffect(effect.id) {
        val url = effect.videoUrl
        if (GiftPackageCache.isManifest(url) && effect.giftId != null) {
            try {
                asset = kotlinx.coroutines.withTimeoutOrNull(45_000L) {
                    cache.get(requireNotNull(url), effect.giftId, effect.priceCoins)
                } ?: run { done(); return@LaunchedEffect }
            }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { delay(2300); done(); return@LaunchedEffect }
        }
        val config = asset?.config
        if (config == null || config.small) { delay(2300); done() }
        else if (!config.cinematicVideo) { delay(config.durationMs + 8000); done() }
    }
    LaunchedEffect(inPeak, soundOn, asset) {
        peak(inPeak && soundOn && asset?.config?.hasAudio == true)
    }
    Box(Modifier.fillMaxSize()) {
        val gift = asset
        if (gift != null && !gift.config.small && gift.animation != null) {
            Box(Modifier.align(if (gift.config.area == "centro") Alignment.Center else Alignment.BottomCenter)
                .fillMaxWidth().fillMaxHeight(if (gift.config.cinematicVideo) gift.config.heightFractionCinematic else gift.config.heightFraction)
                .then(if (gift.config.cinematicVideo) Modifier else Modifier.clickable { done() }), contentAlignment = Alignment.BottomCenter) {
                when {
                    gift.config.cinematicVideo -> CinematicMp4Gift(gift, soundOn, { inPeak = it }, onCinematic, done)
                    // Authored-alpha gifts are never masked by the new mode.
                    gift.animation.name.endsWith(".svga") -> SvgaGift(gift, soundOn, { inPeak = it }, done)
                    else -> VapGift(gift, soundOn, { inPeak = it }, done)
                }
            }
        }
    }
}

@Composable
private fun VapGift(gift: CachedGift, sound: Boolean, onPeak: (Boolean) -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val view = remember(gift.animation) { AnimView(context) }
    val done by rememberUpdatedState(onDone)
    val peak by rememberUpdatedState(onPeak)
    DisposableEffect(view) {
        var active = true
        val main = Handler(Looper.getMainLooper())
        fun finish() { main.post { if (active) { active = false; done() } } }
        view.setLoop(1)
        view.setScaleType(ScaleType.FIT_CENTER)
        view.setBackgroundColor(android.graphics.Color.TRANSPARENT)
        val lastPeak = AtomicBoolean(false)
        view.setMute(!sound || !gift.config.hasAudio)
        view.setAnimListener(object : IAnimListener {
            override fun onVideoConfigReady(config: AnimConfig): Boolean = !config.isDefaultConfig
            override fun onVideoStart() = Unit
            override fun onVideoRender(frameIndex: Int, config: AnimConfig?) {
                val frames = config?.totalFrames ?: return
                if (frames <= 0) return
                val time = frameIndex.toLong() * gift.config.durationMs / frames
                val current = time >= gift.config.peakStart && time < gift.config.peakEnd
                if (lastPeak.getAndSet(current) != current) main.post { if (active) peak(current) }
            }
            override fun onVideoComplete() { finish() }
            override fun onVideoDestroy() { finish() }
            override fun onFailed(errorType: Int, errorMsg: String?) { finish() }
        })
        view.post { if (active) runCatching { view.startPlay(requireNotNull(gift.animation)) }.onFailure { finish() } }
        onDispose { active = false; view.setAnimListener(null); view.setLoop(0); view.stopPlay(); main.removeCallbacksAndMessages(null) }
    }
    val initialSound = remember(view) { sound }
    LaunchedEffect(view, sound) {
        // VAP 2.0.28 checks mute when starting audio; it cannot reliably mute
        // the already-running track. Dismiss locally instead of restarting.
        if (initialSound && !sound && gift.config.hasAudio) done()
        else view.setMute(!sound || !gift.config.hasAudio)
    }
    AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
}

@Composable
private fun SvgaGift(gift: CachedGift, sound: Boolean, onPeak: (Boolean) -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val view = remember(gift.animation) { SVGAImageView(context).apply {
        loops = 1
        fillMode = SVGAImageView.FillMode.Clear
        scaleType = ImageView.ScaleType.FIT_CENTER
        clearsAfterDetached = true
        setBackgroundColor(android.graphics.Color.TRANSPARENT)
    } }
    val done by rememberUpdatedState(onDone)
    val peak by rememberUpdatedState(onPeak)
    val muted by rememberUpdatedState(!sound || !gift.config.hasAudio)
    var entity by remember(view) { mutableStateOf<SVGAVideoEntity?>(null) }
    DisposableEffect(view) {
        var active = true
        SVGASoundManager.init()
        SVGASoundManager.setVolume(if (muted) 0f else 1f)
        view.callback = object : SVGACallback {
            override fun onFinished() { if (active) done() }
            override fun onPause() = Unit
            override fun onRepeat() = Unit
            override fun onStep(frame: Int, percentage: Double) {
                val time = (percentage * gift.config.durationMs).toLong()
                peak(time >= gift.config.peakStart && time < gift.config.peakEnd)
            }
        }
        try {
            val file = requireNotNull(gift.animation)
            SVGAParser(context).decodeFromInputStream(file.inputStream(), file.absolutePath,
                object : SVGAParser.ParseCompletion {
                    override fun onComplete(videoItem: SVGAVideoEntity) {
                        if (!active) { videoItem.clear(); return }
                        val duration = videoItem.frames * 1000.0 / videoItem.FPS.coerceAtLeast(1)
                        if (videoItem.FPS !in 12..60 || videoItem.frames !in 1..1800 || kotlin.math.abs(duration - gift.config.durationMs) > 200) {
                            videoItem.clear(); done(); return
                        }
                        entity = videoItem
                        SVGASoundManager.setVolume(if (muted) 0f else 1f)
                        view.setVideoItem(videoItem)
                        view.startAnimation()
                    }
                    override fun onError() { if (active) done() }
                }, true)
        } catch (_: Exception) { view.post { if (active) done() } }
        onDispose { active = false; view.callback = null; view.stopAnimation(true); view.clear(); SVGASoundManager.setVolume(1f) }
    }
    LaunchedEffect(entity, sound) { SVGASoundManager.setVolume(if (muted) 0f else 1f); entity?.let { SVGASoundManager.setVolume(if (muted) 0f else 1f, it) } }
    AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
}

@Composable
fun LiveGiftSenderBanner(effect: LiveEffect, onDismiss: () -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(22.dp)).background(Color.Black.copy(alpha = .64f))
        .clickable(onClick = onDismiss).padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        AsyncImage(effect.senderAvatar, null, Modifier.size(30.dp).clip(CircleShape), contentScale = ContentScale.Crop)
        Column(Modifier.widthIn(max = 130.dp)) {
            Text(effect.senderName ?: "Visitante", color = Color.White, fontSize = 12.sp, maxLines = 1)
            Text(effect.giftName ?: "Presente", color = Color.White, fontSize = 11.sp, maxLines = 1)
        }
        if (!effect.imageUrl.isNullOrBlank()) AsyncImage(effect.imageUrl, null, Modifier.size(32.dp))
        else Text(effect.emoji ?: "🎁", fontSize = 23.sp)
        Text("×${effect.quantity}", color = Color(0xFFFFC46C), fontSize = 19.sp)
    }
}
