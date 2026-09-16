package com.afilishop.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.*
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.afilishop.app.ui.AfiliShopViewModel
import com.afilishop.app.ui.PublicationStage
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UploadScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onBack: () -> Unit,
    onPublished: () -> Unit,
    onTerms: () -> Unit,
) {
    val account by viewModel.uiState.collectAsStateWithLifecycle()
    val draft by viewModel.publication.state.collectAsStateWithLifecycle()
    var showProducts by rememberSaveable { mutableStateOf(false) }
    var showExit by remember { mutableStateOf(false) }
    val chooseVideo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) {
        it?.let { uri -> viewModel.selectPublicationMedia(uri) }
    }
    val chooseCover = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) {
        it?.let { uri -> viewModel.selectPublicationMedia(uri, cover = true) }
    }
    fun close() {
        if (draft.busy || draft.video != null) showExit = true else onBack()
    }
    BackHandler { close() }
    LaunchedEffect(draft.stage) {
        if (draft.stage == PublicationStage.SUCCESS) {
            viewModel.publication.consumeSuccess()
            onPublished()
        }
    }
    if (showExit) AlertDialog(
        onDismissRequest = { showExit = false },
        title = { Text(if (draft.busy) "Publicação em andamento" else "Sair da publicação?") },
        text = { Text(if (draft.busy) "Você pode acompanhar o envio aqui. O rascunho continua no aplicativo." else "Seu rascunho será mantido para continuar depois.") },
        confirmButton = { TextButton(onClick = { showExit = false; onBack() }) { Text("Sair e manter") } },
        dismissButton = { TextButton(onClick = { showExit = false }) { Text("Continuar aqui") } },
    )

    if (draft.video == null) {
        PublicationCamera(
            modifier = Modifier.padding(padding),
            onClose = ::close,
            onGallery = { chooseVideo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
            onRecorded = { viewModel.selectPublicationMedia(it) },
            error = draft.message,
        )
        return
    }

    Scaffold(modifier = Modifier.padding(padding), topBar = {
        TopAppBar(title = { Text("Sua publicação", fontWeight = FontWeight.Bold) }, navigationIcon = {
            IconButton(onClick = ::close) { Icon(Icons.Default.ArrowBack, "Voltar") }
        })
    }) { inner ->
        Column(
            Modifier.fillMaxSize().padding(inner).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            LocalVideoPreview(draft.video!!.uri, Modifier.fillMaxWidth().height(340.dp).clip(RoundedCornerShape(22.dp)))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { chooseVideo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) }, enabled = draft.editable, modifier = Modifier.weight(1f)) { Text("Trocar vídeo") }
                TextButton(onClick = { viewModel.publication.discard() }, enabled = draft.editable, modifier = Modifier.weight(1f)) { Text("Remover vídeo") }
            }
            OutlinedTextField(
                value = draft.description,
                onValueChange = { text -> viewModel.publication.edit { it.copy(description = text.take(500)) } },
                label = { Text("Descrição") }, supportingText = { Text("${draft.description.length}/500") },
                minLines = 2, maxLines = 5, modifier = Modifier.fillMaxWidth(), enabled = draft.editable,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                draft.cover?.let {
                    AsyncImage(model = it.uri, contentDescription = "Capa selecionada", modifier = Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
                }
                TextButton(onClick = { chooseCover.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, enabled = draft.editable) {
                    Icon(Icons.Default.Image, null); Text(if (draft.cover == null) "Escolher capa" else "Trocar capa")
                }
                if (draft.cover != null) IconButton(onClick = { viewModel.publication.removeCover() }, enabled = draft.editable) { Icon(Icons.Default.Close, "Remover capa") }
            }
            OutlinedButton(onClick = { showProducts = true }, modifier = Modifier.fillMaxWidth(), enabled = draft.editable) {
                Icon(Icons.Default.ShoppingBag, null); Text(draft.product?.title?.take(40) ?: "Vincular produto", modifier = Modifier.padding(start = 8.dp))
            }
            if (draft.product != null) {
                val product = draft.product!!
                Card {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        AsyncImage(model = product.imageUrl, contentDescription = null, modifier = Modifier.size(56.dp), contentScale = ContentScale.Crop)
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            Text(product.title, fontWeight = FontWeight.Bold)
                            product.price?.let { Text(String.format(Locale.forLanguageTag("pt-BR"), "R$ %.2f", it)) }
                        }
                        IconButton(onClick = { viewModel.publication.edit { it.copy(product = null) } }, enabled = draft.editable) { Icon(Icons.Default.Close, "Desvincular produto") }
                    }
                }
            } else {
                OutlinedTextField(value = draft.externalUrl, onValueChange = { text -> viewModel.publication.edit { it.copy(externalUrl = text) } }, label = { Text("Link do produto (opcional)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = draft.editable)
                if (draft.externalUrl.isNotBlank()) {
                    OutlinedTextField(value = draft.externalTitle, onValueChange = { text -> viewModel.publication.edit { it.copy(externalTitle = text.take(150)) } }, label = { Text("Nome do produto") }, modifier = Modifier.fillMaxWidth(), enabled = draft.editable)
                    Card { Column(Modifier.fillMaxWidth().padding(12.dp)) { Text(draft.externalTitle.ifBlank { "Produto vinculado" }, fontWeight = FontWeight.Bold); Text(draft.externalUrl, maxLines = 2) } }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = draft.acceptedGuidelines, onCheckedChange = { checked -> viewModel.publication.edit { it.copy(acceptedGuidelines = checked) } }, enabled = draft.editable)
                Column { Text("Posso publicar este conteúdo."); TextButton(onClick = onTerms) { Text("Regras da comunidade e termos") } }
            }
            if (draft.busy) {
                val progress = draft.progress
                if (progress == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                else LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                Text(if (draft.stage == PublicationStage.PUBLISHING) "Confirmando publicação…" else "Enviando mídia${progress?.let { " • ${(it * 100).toInt()}%" }.orEmpty()}")
                if (draft.stage == PublicationStage.UPLOADING) TextButton(onClick = { viewModel.publication.cancelUpload() }) { Text("Cancelar envio") }
            }
            draft.message?.let { Text(it, color = if (draft.stage == PublicationStage.ERROR) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant) }
            Button(
                onClick = { viewModel.publication.publish() },
                enabled = !draft.busy && draft.acceptedGuidelines,
                modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(16.dp),
            ) { Text(if (draft.commitAttempted) "Verificar publicação" else "Publicar", fontWeight = FontWeight.Bold) }
        }
    }
    if (showProducts) ModalBottomSheet(onDismissRequest = { showProducts = false }) {
        var search by rememberSaveable { mutableStateOf("") }
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text("Vincular produto", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(value = search, onValueChange = { search = it }, label = { Text("Buscar produto") }, modifier = Modifier.fillMaxWidth())
            val products = (account.home.products + account.home.premiumProducts).distinctBy { it.id }.filter { it.title.contains(search, true) }
            androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(products.size, key = { products[it].id }) { index ->
                    val product = products[index]
                    ListItem(headlineContent = { Text(product.title, maxLines = 2) }, modifier = Modifier.clickable {
                        viewModel.publication.edit { it.copy(product = product) }; showProducts = false
                    }, leadingContent = { AsyncImage(model = product.imageUrl, contentDescription = null, modifier = Modifier.size(44.dp)) })
                }
            }
            if (products.isEmpty()) Text("Nenhum produto encontrado. Você também pode informar um link.")
        }
    }
}

@Composable
private fun LocalVideoPreview(uri: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val player = remember(uri) { ExoPlayer.Builder(context).build().apply {
        setMediaItem(MediaItem.fromUri(uri)); repeatMode = Player.REPEAT_MODE_ONE; prepare(); playWhenReady = true
    } }
    DisposableEffect(player, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) player.pause()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); player.release() }
    }
    AndroidView(factory = { PlayerView(it).apply { this.player = player; useController = true } }, update = { it.player = player }, modifier = modifier.background(Color.Black))
}

@Composable
private fun PublicationCamera(modifier: Modifier, onClose: () -> Unit, onGallery: () -> Unit, onRecorded: (Uri) -> Unit, error: String?) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val currentRecorded by rememberUpdatedState(onRecorded)
    fun granted(permission: String) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    var cameraGranted by remember { mutableStateOf(granted(Manifest.permission.CAMERA)) }
    var audioGranted by remember { mutableStateOf(granted(Manifest.permission.RECORD_AUDIO)) }
    var lens by rememberSaveable { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var capture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var recording by remember { mutableStateOf<Recording?>(null) }
    var recordingBusy by remember { mutableStateOf(false) }
    var seconds by remember { mutableLongStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    var alive by remember { mutableStateOf(true) }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        cameraGranted = granted(Manifest.permission.CAMERA); audioGranted = granted(Manifest.permission.RECORD_AUDIO)
    }
    LaunchedEffect(Unit) { if (!cameraGranted) permissions.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)) }
    DisposableEffect(cameraGranted, lens, previewView, owner) {
        var disposed = false
        var provider: ProcessCameraProvider? = null
        var boundPreview: Preview? = null
        var boundCapture: VideoCapture<Recorder>? = null
        val view = previewView
        if (cameraGranted && view != null) {
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                if (!disposed) try {
                    val cameraProvider = future.get()
                    provider = cameraProvider
                    val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
                    val recorder = Recorder.Builder().setQualitySelector(QualitySelector.fromOrderedList(listOf(Quality.HD, Quality.SD), FallbackStrategy.lowerQualityOrHigherThan(Quality.SD))).build()
                    val videoCapture = VideoCapture.withOutput(recorder)
                    val selector = CameraSelector.Builder().requireLensFacing(lens).build()
                    check(cameraProvider.hasCamera(selector))
                    cameraProvider.bindToLifecycle(owner, selector, preview, videoCapture)
                    boundPreview = preview; boundCapture = videoCapture; capture = videoCapture; message = null
                } catch (_: Exception) { capture = null; message = "Não foi possível abrir esta câmera. Troque a câmera ou use a galeria." }
            }, ContextCompat.getMainExecutor(context))
        }
        onDispose {
            disposed = true
            recording?.stop()
            boundPreview?.let { provider?.unbind(it) }
            boundCapture?.let { provider?.unbind(it) }
            capture = null
        }
    }
    DisposableEffect(Unit) { alive = true; onDispose { alive = false; recording?.stop() } }
    Box(modifier.fillMaxSize().background(Color.Black)) {
        if (cameraGranted) AndroidView(factory = { PreviewView(it).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE; scaleType = PreviewView.ScaleType.FILL_CENTER; previewView = this } }, modifier = Modifier.fillMaxSize())
        else Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Permita a câmera para gravar ou escolha um vídeo da galeria.", color = Color.White)
            Button(onClick = { permissions.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)) }) { Text("Permitir câmera") }
        }
        Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Fechar câmera", tint = Color.White) }
            Text(if (recordingBusy) String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60) else "Criar no AfiliShop", color = Color.White, fontWeight = FontWeight.Bold)
            IconButton(onClick = { lens = if (lens == CameraSelector.LENS_FACING_BACK) CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK }, enabled = !recordingBusy) { Icon(Icons.Default.Cameraswitch, "Trocar câmera", tint = Color.White) }
        }
        (message ?: error)?.let { Text(it, color = Color.White, modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 70.dp, start = 20.dp, end = 20.dp).background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(12.dp)).padding(12.dp)) }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (!audioGranted && cameraGranted) TextButton(onClick = { permissions.launch(arrayOf(Manifest.permission.RECORD_AUDIO)) }, enabled = !recordingBusy) { Text("Ativar microfone", color = Color.White) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onGallery, enabled = !recordingBusy, modifier = Modifier.size(56.dp).background(Color.White.copy(alpha = 0.16f), RoundedCornerShape(14.dp))) { Icon(Icons.Default.Collections, "Galeria", tint = Color.White) }
                val brand = MaterialTheme.colorScheme.primary
                Box(Modifier.size(84.dp).clip(CircleShape).background(Color.White).padding(7.dp).clip(if (recordingBusy) RoundedCornerShape(20.dp) else CircleShape).background(brand).clickable(enabled = capture != null) {
                    if (recordingBusy) recording?.stop()
                    else {
                        val videoCapture = capture ?: return@clickable
                        val file = File(context.cacheDir, "afilishop_record_${System.nanoTime()}.mp4")
                        recordingBusy = true; seconds = 0
                        try {
                            var prepared = videoCapture.output.prepareRecording(context, FileOutputOptions.Builder(file).setFileSizeLimit(500L * 1024 * 1024).build())
                            if (audioGranted) prepared = prepared.withAudioEnabled()
                            recording = prepared.start(ContextCompat.getMainExecutor(context)) { event ->
                                if (event is VideoRecordEvent.Status) seconds = event.recordingStats.recordedDurationNanos / 1_000_000_000
                                if (event is VideoRecordEvent.Finalize) {
                                    recording = null; recordingBusy = false
                                    if (alive && !event.hasError() && file.length() > 0) currentRecorded(Uri.fromFile(file))
                                    else { file.delete(); if (alive) message = "A gravação foi interrompida. Tente novamente." }
                                }
                            }
                        } catch (_: Exception) { recordingBusy = false; file.delete(); message = "Não foi possível gravar. Verifique a permissão da câmera e do microfone." }
                    }
                }, contentAlignment = Alignment.Center) { Icon(if (recordingBusy) Icons.Default.Stop else Icons.Default.Videocam, if (recordingBusy) "Parar gravação" else "Gravar vídeo", tint = Color.White, modifier = Modifier.size(30.dp)) }
                Spacer(Modifier.size(56.dp))
            }
            Text(if (recordingBusy) "Toque para parar" else "Toque para gravar", color = Color.White, modifier = Modifier.padding(top = 12.dp))
        }
    }
}
