package com.afilishop.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import coil3.compose.AsyncImage
import com.afilishop.app.BuildConfig
import com.afilishop.app.data.SavedAudioStore
import com.afilishop.app.data.VideoAudioRepository
import com.afilishop.app.model.*
import com.afilishop.app.util.sharePlainText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val AudioOrange = Color(0xFFFF6A00)
private val AudioSurface = Color(0xFF121417)
private val AudioMuted = Color(0xFFADB0BB)

/** Audio actions live here; feed interactions and video bookmarks remain independent. */
@OptIn(ExperimentalMaterial3Api::class, UnstableApi::class)
@Composable
internal fun AudioDetailsSheet(
    video: SocialVideo,
    userId: String?,
    onDismiss: () -> Unit,
    onUseAudio: () -> Unit,
    onOpenVideo: (SocialVideo) -> Unit,
    onRequireLogin: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    val store = remember(userId) { SavedAudioStore(context, userId) }
    val repository = remember { VideoAudioRepository() }
    val soundId = video.soundId?.takeIf(String::isNotBlank) ?: video.sound?.id
    var saved by remember(video.audioKey(), userId) { mutableStateOf(false) }
    var saveReady by remember(userId) { mutableStateOf(false) }
    var saveBusy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var videos by remember(video.id) {
        mutableStateOf((listOf(video).filter { it.isActive } + repository.cachedVideos(soundId)).distinctBy { it.id })
    }
    var loading by remember { mutableStateOf(false) }
    var relatedError by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    var nextOffset by remember { mutableIntStateOf(0) }
    var hasMore by remember { mutableStateOf(false) }
    val avatar = video.sound?.ownerAvatarUrl
        ?: video.profile?.takeIf { it.displayName == video.audioOwner() }?.avatarUrl
    val player = remember(video.audioSource()) {
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true).setConnectTimeoutMs(15_000).setReadTimeoutMs(20_000)))
            .build().apply {
                trackSelectionParameters = trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true).build()
                setAudioAttributes(AudioAttributes.DEFAULT, true)
                setHandleAudioBecomingNoisy(true)
                setMediaItem(MediaItem.fromUri(video.audioSource()))
                playWhenReady = false
                prepare()
            }
    }
    var playing by remember { mutableStateOf(false) }
    var requestedPlay by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(false) }
    var duration by remember { mutableLongStateOf(0) }
    var position by remember { mutableLongStateOf(0) }
    var seekable by remember { mutableStateOf(false) }
    var previewError by remember { mutableStateOf<String?>(null) }
    var scrub by remember { mutableStateOf<Float?>(null) }

    DisposableEffect(player, lifecycle) {
        val listener = object : Player.Listener {
            override fun onEvents(p: Player, events: Player.Events) {
                playing = p.isPlaying
                requestedPlay = p.playWhenReady && p.playbackState != Player.STATE_ENDED
                buffering = p.playbackState == Player.STATE_BUFFERING
                duration = p.duration.takeIf { it > 0 && it != C.TIME_UNSET } ?: 0
                position = p.currentPosition.coerceAtLeast(0)
                seekable = p.isCurrentMediaItemSeekable
                if (p.playbackState == Player.STATE_READY && !p.currentTracks.isTypeSelected(C.TRACK_TYPE_AUDIO)) {
                    previewError = "Esta publicação não tem uma faixa de áudio disponível."
                    p.pause()
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                previewError = "Não foi possível ouvir agora. Toque para tentar novamente."
            }
        }
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) player.pause() }
        player.addListener(listener)
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); player.removeListener(listener); player.release() }
    }
    DisposableEffect(repository) { onDispose { repository.close() } }
    LaunchedEffect(player, playing) {
        while (playing) { position = player.currentPosition.coerceAtLeast(0); delay(200) }
    }
    LaunchedEffect(store, video.audioKey()) {
        try {
            store.observe().collect { rows -> saved = rows.any { it.audioKey() == video.audioKey() }; saveReady = true }
        } catch (cancelled: CancellationException) { throw cancelled
        } catch (_: Exception) { message = "Não foi possível ler seus áudios salvos neste aparelho." }
    }
    suspend fun loadRelated() {
        if (soundId.isNullOrBlank() || loading) return
        loading = true
        relatedError = false
        try {
            val page = repository.videos(soundId, nextOffset)
            videos = (videos + page).distinctBy { it.id }
            nextOffset += page.size
            hasMore = page.size == 30
        } catch (cancelled: CancellationException) { throw cancelled
        } catch (_: Exception) { relatedError = true
        } finally { loading = false }
    }
    LaunchedEffect(soundId) { loadRelated() }
    fun leave(action: () -> Unit) { player.pause(); action() }

    ModalBottomSheet(
        onDismissRequest = { leave(onDismiss) },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AudioSurface,
        contentColor = Color.White,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(Modifier.padding(top = 12.dp, bottom = 8.dp).size(32.dp, 4.dp)
                .clip(CircleShape).background(AudioMuted))
        },
    ) {
        Column(Modifier.fillMaxWidth().height((LocalConfiguration.current.screenHeightDp * .73f).dp)) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Áudio", fontSize = 25.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        IconButton(onClick = { leave(onDismiss) }) { Icon(Icons.Default.Close, "Fechar áudio", tint = AudioMuted, modifier = Modifier.size(25.dp)) }
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Box(Modifier.size(78.dp).border(1.5.dp, AudioOrange, CircleShape).padding(11.dp)
                            .clip(CircleShape).background(Color(0xFF25272A)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.MusicNote, null, tint = AudioMuted)
                            AsyncImage(avatar, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(video.audioTitle(), fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                AsyncImage(avatar, null, Modifier.size(21.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                                Text(video.audioOwner(), fontSize = 14.sp, color = AudioMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text("Áudio desta publicação", fontSize = 12.sp, color = AudioMuted)
                        }
                        OutlinedIconButton(
                            onClick = {
                                player.pause()
                                val id = video.sound?.sourceVideoId ?: video.id
                                if (!context.sharePlainText("${video.audioTitle()} • ${video.audioOwner()}\n${BuildConfig.API_BASE_URL.trimEnd('/')}/videos?v=${android.net.Uri.encode(id)}", "Compartilhar áudio")) {
                                    message = "Não foi possível abrir o compartilhamento agora."
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(48.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, AudioMuted.copy(alpha = .6f)),
                        ) { Icon(Icons.Default.IosShare, "Compartilhar áudio", tint = Color.White) }
                    }
                }
                item {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF1A1C20)).border(1.dp, Color.White.copy(alpha = .07f), RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        FilledIconButton(
                            onClick = {
                                if (requestedPlay) player.pause() else {
                                    if (previewError != null) { previewError = null; player.prepare() }
                                    if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
                                    player.play()
                                }
                            },
                            modifier = Modifier.padding(top = 1.dp).size(46.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(containerColor = AudioOrange, contentColor = Color.White),
                        ) {
                            if (buffering && requestedPlay) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
                            else Icon(if (requestedPlay) Icons.Default.Pause else Icons.Default.PlayArrow, if (requestedPlay) "Pausar prévia" else "Ouvir prévia", Modifier.size(29.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            val fraction = scrub ?: if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
                            AudioTimeline(fraction, seekable && duration > 0,
                                onChange = { scrub = it },
                                onFinish = { scrub?.let { player.seekTo((it * duration).toLong()); position = (it * duration).toLong() }; scrub = null })
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(audioTime(scrub?.let { (it * duration).toLong() } ?: position), fontSize = 12.sp)
                                Text(if (duration > 0) audioTime(duration) else "--:--", fontSize = 12.sp, color = AudioMuted)
                            }
                            Text(previewError ?: if (requestedPlay) "Pausar prévia" else "Ouvir prévia",
                                fontSize = 11.sp, color = AudioMuted, modifier = Modifier.padding(top = 3.dp))
                        }
                    }
                }
                item {
                    OutlinedButton(
                        onClick = {
                            if (userId.isNullOrBlank()) leave(onRequireLogin)
                            else scope.launch {
                                saveBusy = true
                                try {
                                    val saving = !saved
                                    store.setSaved(video, saving)
                                    saved = saving
                                    message = null
                                    Toast.makeText(context, if (saving) "Áudio salvo nesta conta e neste aparelho" else "Áudio removido dos salvos", Toast.LENGTH_SHORT).show()
                                } catch (cancelled: CancellationException) { throw cancelled
                                } catch (failure: Exception) { message = failure.message ?: "Não foi possível salvar agora."
                                } finally { saveBusy = false }
                            }
                        },
                        enabled = !saveBusy && (saveReady || userId.isNullOrBlank()),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = RoundedCornerShape(11.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, if (saved) AudioOrange else AudioMuted),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = if (saved) AudioOrange else Color.White),
                    ) {
                        Icon(if (saved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder, null, Modifier.size(21.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(if (saveBusy) "Salvando…" else if (saved) "Áudio salvo" else "Salvar áudio", fontSize = 15.sp)
                    }
                    message?.let { Text(it, color = AudioMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
                }
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Vídeos com este áudio", Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        if (videos.size > 3 || hasMore) TextButton(onClick = { expanded = !expanded }, contentPadding = PaddingValues(start = 8.dp)) {
                            Text(if (expanded) "Ver menos" else "Ver todos", color = AudioMuted, fontSize = 12.sp)
                            Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ChevronRight, null, tint = AudioMuted, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                val visible = if (expanded) videos else videos.take(3)
                items((visible.size + 2) / 3) { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        repeat(3) { column ->
                            val item = visible.getOrNull(row * 3 + column)
                            if (item == null) Spacer(Modifier.weight(1f))
                            else AudioVideoThumbnail(item, Modifier.weight(1f)) { leave { onOpenVideo(item) } }
                        }
                    }
                }
                if (loading) item { Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(20.dp), color = AudioOrange, strokeWidth = 2.dp) } }
                if (relatedError) item {
                    TextButton(onClick = { scope.launch { loadRelated() } }) { Text("Não foi possível carregar. Tentar novamente", color = AudioMuted) }
                }
                if (expanded && hasMore && !loading && !relatedError) item {
                    TextButton(onClick = { scope.launch { loadRelated() } }, modifier = Modifier.fillMaxWidth()) { Text("Carregar mais", color = AudioOrange) }
                }
            }
            HorizontalDivider(color = Color.White.copy(alpha = .08f))
            Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Button(
                    onClick = { leave(onUseAudio) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AudioOrange, contentColor = Color.White),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    AudioCreateIcon()
                    Spacer(Modifier.width(14.dp))
                    Text("Usar este áudio", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
                Text("Crie seu vídeo com este som", color = AudioMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

/** Stylized progress bars, not a claim of decoded waveform amplitudes. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AudioTimeline(progress: Float, enabled: Boolean, onChange: (Float) -> Unit, onFinish: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(40.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxWidth().height(30.dp).padding(horizontal = 10.dp)) {
            val bars = 62
            repeat(bars) { i ->
                val height = size.height * (.18f + ((i * 17 + i * i * 3) % 29) / 38f)
                val x = i * size.width / (bars - 1)
                drawLine(if (i.toFloat() / (bars - 1) <= progress) AudioOrange else AudioMuted.copy(alpha = .38f),
                    Offset(x, (size.height - height) / 2), Offset(x, (size.height + height) / 2), 1.7.dp.toPx(), StrokeCap.Round)
            }
        }
        Slider(value = progress, onValueChange = onChange, onValueChangeFinished = onFinish, enabled = enabled,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Posição da prévia de áudio" },
            thumb = {
                Canvas(Modifier.size(10.dp, 40.dp)) {
                    drawLine(Color.White, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height - 4.dp.toPx()), 1.2.dp.toPx())
                    drawCircle(Color.White, 3.5.dp.toPx(), Offset(size.width / 2, size.height - 4.dp.toPx()))
                }
            },
            track = {},
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.Transparent,
                inactiveTrackColor = Color.Transparent, disabledActiveTrackColor = Color.Transparent, disabledInactiveTrackColor = Color.Transparent))
    }
}

@Composable
private fun AudioVideoThumbnail(video: SocialVideo, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.aspectRatio(.67f).clip(RoundedCornerShape(10.dp)).background(Color(0xFF25272A))
        .border(1.dp, Color.White.copy(alpha = .16f), RoundedCornerShape(10.dp)).clickable(onClick = onClick)
        .semantics { contentDescription = "Abrir vídeo, ${formatVideoViews(video.viewsCount)} visualizações" }) {
        Icon(Icons.Default.PlayCircle, null, Modifier.align(Alignment.Center), tint = AudioMuted)
        AsyncImage(video.coverUrl ?: video.thumbnailUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxWidth().height(45.dp).align(Alignment.BottomCenter)
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .8f)))))
        Row(Modifier.align(Alignment.BottomStart).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.PlayArrow, null, Modifier.size(15.dp), tint = Color.White)
            Spacer(Modifier.width(3.dp))
            Text(formatVideoViews(video.viewsCount), color = Color.White, fontSize = 11.sp)
        }
    }
}

@Composable
private fun AudioCreateIcon() {
    Canvas(Modifier.size(28.dp)) {
        val unit = size.width / 28
        for ((x, height) in listOf(3f to 5f, 9f to 14f, 15f to 22f, 21f to 12f)) {
            drawLine(Color.White, Offset(x * unit, (13 - height / 2) * unit), Offset(x * unit, (13 + height / 2) * unit), 2.6f * unit, StrokeCap.Round)
        }
        drawLine(Color.White, Offset(21 * unit, 20 * unit), Offset(21 * unit, 27 * unit), 2 * unit, StrokeCap.Round)
        drawLine(Color.White, Offset(17.5f * unit, 23.5f * unit), Offset(24.5f * unit, 23.5f * unit), 2 * unit, StrokeCap.Round)
    }
}
