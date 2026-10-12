package com.afilishop.app.ui.components

import android.os.Handler
import android.os.Looper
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
import com.afilishop.app.model.LiveVideoQuality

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
    quality: LiveVideoQuality = LiveVideoQuality.BALANCED,
) {
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val renderer = remember(appId, channel, uid) { TextureView(context) }
    var engine by remember(appId, channel, uid) { mutableStateOf<RtcEngine?>(null) }
    var foreground by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
    val status by rememberUpdatedState(onStatus)
    val main = remember { Handler(Looper.getMainLooper()) }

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
            if (isBroadcaster) {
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
    LaunchedEffect(engine, quality) {
        if (isBroadcaster) engine?.let { rtc ->
            val result = rtc.setVideoEncoderConfiguration(VideoEncoderConfiguration(
                quality.width, quality.height,
                when (quality.fps) {
                    15 -> VideoEncoderConfiguration.FRAME_RATE.FRAME_RATE_FPS_15
                    24 -> VideoEncoderConfiguration.FRAME_RATE.FRAME_RATE_FPS_24
                    else -> VideoEncoderConfiguration.FRAME_RATE.FRAME_RATE_FPS_30
                },
                VideoEncoderConfiguration.STANDARD_BITRATE,
                VideoEncoderConfiguration.ORIENTATION_MODE.ORIENTATION_MODE_FIXED_PORTRAIT,
            ))
            if (result < 0) status("Não foi possível aplicar essa qualidade de vídeo.")
        }
    }
    var appliedCameraSwitch by remember(appId, channel, uid) { mutableIntStateOf(0) }
    LaunchedEffect(engine, cameraSwitch) {
        if (isBroadcaster && cameraSwitch != appliedCameraSwitch && engine != null) {
            engine?.switchCamera()
            appliedCameraSwitch = cameraSwitch
        }
    }
    AndroidView(factory = { renderer }, modifier = modifier)
}
