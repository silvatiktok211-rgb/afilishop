package com.afilishop.app.ui.components

import android.os.Handler
import android.os.Looper
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.view.TextureView
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.agora.rtc2.ChannelMediaOptions
import io.agora.rtc2.Constants
import io.agora.rtc2.IRtcEngineEventHandler
import io.agora.rtc2.RtcEngine
import io.agora.rtc2.video.VideoCanvas
import io.agora.rtc2.video.VideoEncoderConfiguration
import io.agora.rtc2.video.CameraCapturerConfiguration
import com.afilishop.app.model.LiveVideoQuality
import com.afilishop.app.model.liveQualityForConnection
import com.afilishop.app.model.liveFrontCamera

/** TextureView keeps Compose chat, gifts and buttons above the video on every device. */
@Composable
fun AgoraLiveView(
    appId: String,
    token: String?,
    channel: String,
    uid: Int,
    isBroadcaster: Boolean,
    modifier: Modifier = Modifier,
    micOn: Boolean = true,
    cameraOn: Boolean = true,
    cameraSwitch: Int = 0,
    onStatus: (String?) -> Unit = {},
    initialFrontCamera: Boolean = true,
    giftAudioDuck: Boolean = false,
) {
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val renderer = remember(appId, channel, uid) { TextureView(context) }
    var engine by remember(appId, channel, uid) { mutableStateOf<RtcEngine?>(null) }
    var foreground by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
    val status by rememberUpdatedState(onStatus)
    val main = remember { Handler(Looper.getMainLooper()) }
    val resolvedQuality = rememberLiveQuality(foreground, isBroadcaster)
    val desiredFrontCamera = liveFrontCamera(initialFrontCamera, cameraSwitch)
    var appliedFrontCamera by remember(appId, channel, uid) { mutableStateOf<Boolean?>(null) }

    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) foreground = true
            if (event == Lifecycle.Event.ON_STOP) foreground = false
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    DisposableEffect(appId, channel, uid, isBroadcaster) {
        var alive = true
        var rtc: RtcEngine? = null
        fun report(message: String?) { main.post { if (alive) status(message) } }
        status("Conectando à live…")
        try {
            rtc = RtcEngine.create(context, appId, object : IRtcEngineEventHandler() {
                override fun onJoinChannelSuccess(channel: String?, uid: Int, elapsed: Int) {
                    report(if (isBroadcaster) null else "Aguardando o vídeo do criador…")
                }
                override fun onUserJoined(remoteUid: Int, elapsed: Int) {
                    main.post { if (alive) rtc?.setupRemoteVideo(VideoCanvas(renderer, VideoCanvas.RENDER_MODE_HIDDEN, remoteUid)) }
                }
                override fun onFirstRemoteVideoDecoded(uid: Int, width: Int, height: Int, elapsed: Int) { report(null) }
                override fun onRemoteVideoStateChanged(uid: Int, state: Int, reason: Int, elapsed: Int) {
                    if (state == Constants.REMOTE_VIDEO_STATE_DECODING) report(null)
                }
                override fun onUserOffline(uid: Int, reason: Int) { report("Aguardando o criador reconectar…") }
                override fun onConnectionStateChanged(state: Int, reason: Int) {
                    when (state) {
                        Constants.CONNECTION_STATE_RECONNECTING -> report("Reconectando à live…")
                        Constants.CONNECTION_STATE_CONNECTED -> if (isBroadcaster) report(null)
                        Constants.CONNECTION_STATE_FAILED -> report("A conexão falhou. Saia da live e tente novamente.")
                    }
                }
                override fun onError(err: Int) { report("Não foi possível conectar à transmissão (código $err).") }
                override fun onRequestToken() { report("A sessão da transmissão expirou. Entre novamente na live.") }
            })
            engine = rtc
            rtc.enableVideo()
            // Each viewer falls back independently; one slow viewer does not lower everyone else's stream.
            check(rtc.setRemoteSubscribeFallbackOption(Constants.StreamFallbackOptions.STREAM_FALLBACK_OPTION_VIDEO_STREAM_LOW) >= 0)
            if (isBroadcaster) {
                rtc.enableLocalAudio(micOn && foreground)
                rtc.muteLocalAudioStream(!micOn || !foreground)
                check(rtc.setVideoEncoderConfiguration(resolvedQuality.encoderConfiguration()) >= 0)
                // Audience clients need an available low stream for automatic download adaptation.
                check(rtc.setDualStreamMode(Constants.SimulcastStreamMode.ENABLE_SIMULCAST_STREAM) >= 0)
                val result = rtc.setCameraCapturerConfiguration(cameraConfiguration(desiredFrontCamera))
                if (result < 0) error("Não foi possível selecionar a câmera.")
                appliedFrontCamera = desiredFrontCamera
                rtc.setupLocalVideo(VideoCanvas(renderer, VideoCanvas.RENDER_MODE_HIDDEN, uid))
                rtc.startPreview()
            }
            val options = ChannelMediaOptions().apply {
                channelProfile = Constants.CHANNEL_PROFILE_LIVE_BROADCASTING
                clientRoleType = if (isBroadcaster) Constants.CLIENT_ROLE_BROADCASTER else Constants.CLIENT_ROLE_AUDIENCE
                publishCameraTrack = isBroadcaster && cameraOn && foreground
                publishMicrophoneTrack = isBroadcaster && micOn && foreground
                autoSubscribeVideo = true
                autoSubscribeAudio = true
            }
            val result = rtc.joinChannel(token, channel, uid, options)
            if (result < 0) report("Não foi possível entrar na transmissão (código $result).")
        } catch (_: Exception) { report("Não foi possível abrir câmera e transmissão. Confira as permissões.") }
        onDispose {
            alive = false
            engine = null
            runCatching { rtc?.stopPreview() }
            runCatching { rtc?.leaveChannel() }
            runCatching { RtcEngine.destroy() }
        }
    }
    LaunchedEffect(engine, micOn, cameraOn, foreground) {
        engine?.let { rtc ->
            if (isBroadcaster) {
                rtc.updateChannelMediaOptions(ChannelMediaOptions().apply {
                    publishCameraTrack = cameraOn && foreground
                    publishMicrophoneTrack = micOn && foreground
                })
                rtc.enableLocalAudio(micOn && foreground)
                rtc.enableLocalVideo(cameraOn && foreground)
                rtc.muteLocalAudioStream(!micOn || !foreground)
                rtc.muteLocalVideoStream(!cameraOn || !foreground)
            }
            rtc.muteAllRemoteAudioStreams(!foreground)
            rtc.muteAllRemoteVideoStreams(!foreground)
        }
    }
    var playbackLevel by remember(engine) { mutableStateOf(100) }
    LaunchedEffect(engine, giftAudioDuck, foreground) {
        val rtc = engine ?: return@LaunchedEffect
        val target = if (giftAudioDuck && foreground) 70 else 100
        while (playbackLevel != target) {
            playbackLevel += (target - playbackLevel).coerceIn(-5, 5)
            rtc.adjustPlaybackSignalVolume(playbackLevel)
            kotlinx.coroutines.delay(20)
        }
    }
    LaunchedEffect(engine, resolvedQuality) {
        if (isBroadcaster) engine?.let { rtc ->
            val result = rtc.setVideoEncoderConfiguration(resolvedQuality.encoderConfiguration())
            if (result < 0) status("Não foi possível ajustar a qualidade da live.")
        }
    }
    LaunchedEffect(engine, desiredFrontCamera) {
        if (isBroadcaster && desiredFrontCamera != appliedFrontCamera && engine != null) {
            val result = engine?.setCameraCapturerConfiguration(cameraConfiguration(desiredFrontCamera))
            if (result == 0) appliedFrontCamera = desiredFrontCamera
            else status("Não foi possível alternar a câmera.")
        }
    }
    AndroidView(factory = { renderer }, modifier = modifier)
}

private fun cameraConfiguration(front: Boolean) = CameraCapturerConfiguration(
    if (front) CameraCapturerConfiguration.CAMERA_DIRECTION.CAMERA_FRONT else CameraCapturerConfiguration.CAMERA_DIRECTION.CAMERA_REAR,
)

private fun LiveVideoQuality.encoderConfiguration() = VideoEncoderConfiguration(
    width, height,
    when (fps) {
        15 -> VideoEncoderConfiguration.FRAME_RATE.FRAME_RATE_FPS_15
        24 -> VideoEncoderConfiguration.FRAME_RATE.FRAME_RATE_FPS_24
        else -> VideoEncoderConfiguration.FRAME_RATE.FRAME_RATE_FPS_30
    },
    VideoEncoderConfiguration.STANDARD_BITRATE,
    VideoEncoderConfiguration.ORIENTATION_MODE.ORIENTATION_MODE_FIXED_PORTRAIT,
).apply {
    // Real bandwidth adaptation belongs to the RTC congestion controller, not Wi-Fi/mobile guesses.
    // STANDARD_BITRATE remains adaptive; never pin a minimum bitrate or disable degradation.
    degradationPrefer = VideoEncoderConfiguration.DEGRADATION_PREFERENCE.MAINTAIN_BALANCED
}

@Composable
private fun rememberLiveQuality(foreground: Boolean, host: Boolean): LiveVideoQuality {
    val context = LocalContext.current.applicationContext
    val manager = remember(context) { context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager }
    fun resolve() = liveQualityForConnection(
        metered = runCatching { manager?.isActiveNetworkMetered ?: true }.getOrDefault(true),
        dataSaver = runCatching { manager?.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED }.getOrDefault(false),
    )
    var resolved by remember(manager) { mutableStateOf(resolve()) }
    DisposableEffect(manager, foreground, host) {
        val main = Handler(Looper.getMainLooper())
        var alive = true
        fun refresh() { main.post { if (alive) resolved = resolve() } }
        resolved = resolve()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) = refresh()
            override fun onLost(network: Network) = refresh()
        }
        val registered = host && foreground && manager != null &&
            runCatching { manager.registerDefaultNetworkCallback(callback); true }.getOrDefault(false)
        onDispose {
            alive = false
            if (registered) runCatching { manager?.unregisterNetworkCallback(callback) }
            main.removeCallbacksAndMessages(null)
        }
    }
    return resolved
}
