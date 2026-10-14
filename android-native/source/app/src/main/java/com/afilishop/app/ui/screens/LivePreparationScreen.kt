package com.afilishop.app.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraState
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.FlipCameraAndroid
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.afilishop.app.media.LiveCameraPreviewSession
import com.afilishop.app.media.openLiveCameraPreview
import com.afilishop.app.model.LiveBroadcastSettings
import com.afilishop.app.model.LiveVideoQuality
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LivePreparationScreen(
    title: String, onTitle: (String) -> Unit,
    settings: LiveBroadcastSettings, onSettings: (LiveBroadcastSettings) -> Unit,
    canHost: Boolean, busy: Boolean, error: String?, padding: PaddingValues,
    onStart: (String, LiveBroadcastSettings) -> Unit, onBack: () -> Unit,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val lifecycle = owner.lifecycle
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val currentSettings by rememberUpdatedState(settings)
    val changeSettings by rememberUpdatedState(onSettings)
    fun granted(permission: String) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    var cameraGranted by remember { mutableStateOf(granted(Manifest.permission.CAMERA)) }
    var audioGranted by remember { mutableStateOf(granted(Manifest.permission.RECORD_AUDIO)) }
    var foreground by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    var requestedPermissions by rememberSaveable { mutableStateOf(false) }
    var handingOff by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var previewError by remember { mutableStateOf<String?>(null) }
    var startError by remember { mutableStateOf<String?>(null) }
    var session by remember { mutableStateOf<LiveCameraPreviewSession?>(null) }
    var streaming by remember { mutableStateOf(false) }
    var showQuality by rememberSaveable { mutableStateOf(false) }
    val locked = busy || handingOff
    val view = remember(context) { PreviewView(context).apply {
        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        scaleType = PreviewView.ScaleType.FILL_CENTER
    } }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        cameraGranted = granted(Manifest.permission.CAMERA)
        audioGranted = granted(Manifest.permission.RECORD_AUDIO)
        if (!audioGranted) changeSettings(currentSettings.copy(micOn = false))
        retry++
        // Granting permissions never starts a transmission. The creator must tap Start.
    }
    LaunchedEffect(Unit) {
        if (!requestedPermissions) {
            requestedPermissions = true
            val missing = buildList {
                if (!cameraGranted) add(Manifest.permission.CAMERA)
                if (settings.micOn && !audioGranted) add(Manifest.permission.RECORD_AUDIO)
            }
            if (missing.isNotEmpty()) launcher.launch(missing.toTypedArray())
        }
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            foreground = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            if (event == Lifecycle.Event.ON_RESUME) {
                cameraGranted = granted(Manifest.permission.CAMERA)
                val allowed = granted(Manifest.permission.RECORD_AUDIO)
                if (audioGranted && !allowed) changeSettings(currentSettings.copy(micOn = false))
                audioGranted = allowed
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    DisposableEffect(view, owner) {
        val observer = Observer<PreviewView.StreamState> {
            streaming = it == PreviewView.StreamState.STREAMING
            if (streaming) previewError = null
        }
        view.previewStreamState.observe(owner, observer)
        onDispose { view.previewStreamState.removeObserver(observer) }
    }
    DisposableEffect(session, owner) {
        val opened = session
        val observer = Observer<CameraState> {
            if (it.error != null) previewError = "A câmera não está disponível agora. Tente novamente."
        }
        opened?.cameraState?.observe(owner, observer)
        onDispose { opened?.cameraState?.removeObserver(observer) }
    }
    LaunchedEffect(cameraGranted, foreground, settings.frontCamera, locked, retry) {
        if (!cameraGranted || !foreground || locked) return@LaunchedEffect
        previewError = null
        streaming = false
        var opened: LiveCameraPreviewSession? = null
        try {
            opened = openLiveCameraPreview(context, owner, view, settings.frontCamera)
            session = opened
            if (opened.frontCamera != currentSettings.frontCamera) changeSettings(currentSettings.copy(frontCamera = opened.frontCamera))
            awaitCancellation()
        } catch (cancelled: CancellationException) { throw cancelled
        } catch (_: Exception) {
            previewError = "Não foi possível abrir a câmera. Feche outros aplicativos que estejam usando ela e tente novamente."
        } finally {
            if (session === opened) session = null
            runCatching { opened?.close() }
        }
    }
    BackHandler { if (!locked) onBack() }
    Scaffold(modifier = Modifier.padding(padding), containerColor = LiveEntryBackground, contentColor = Color.White,
        topBar = { LiveEntryTopBar("Preparar live", onBack, enabled = !locked) },
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)) { inner ->
        Box(Modifier.fillMaxSize().padding(inner).consumeWindowInsets(inner).imePadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.fillMaxWidth().aspectRatio(1.22f).clip(RoundedCornerShape(20.dp)).background(LiveEntrySurface)) {
                    if (cameraGranted && !locked) AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
                    if (!streaming || !cameraGranted || locked) Column(Modifier.align(Alignment.Center).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (cameraGranted && previewError == null) CircularProgressIndicator(color = LiveEntryOrange, modifier = Modifier.size(28.dp))
                        else Icon(Icons.Default.Videocam, null, Modifier.size(42.dp), tint = LiveEntryOrange)
                        Text(when {
                            locked -> "Preparando transmissão…"
                            !cameraGranted -> "Permita a câmera para ver sua prévia"
                            previewError != null -> "Câmera indisponível"
                            else -> "Abrindo câmera…"
                        }, color = LiveEntrySecondary, style = MaterialTheme.typography.bodyMedium)
                    }
                    Surface(Modifier.align(Alignment.TopStart).padding(12.dp), shape = RoundedCornerShape(20.dp), color = Color.Black.copy(alpha = .6f)) {
                        Text("Prévia da câmera", Modifier.padding(horizontal = 12.dp, vertical = 7.dp), color = Color.White, style = MaterialTheme.typography.labelMedium)
                    }
                    FilledIconButton(onClick = { onSettings(settings.copy(frontCamera = !settings.frontCamera)) },
                        enabled = !locked && session?.canSwitchCamera == true,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp).size(48.dp),
                        shape = CircleShape, colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color(0xE61C2024), contentColor = Color.White)) {
                        Icon(Icons.Default.FlipCameraAndroid, "Alternar câmera", Modifier.size(24.dp))
                    }
                }
                if (!cameraGranted) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { launcher.launch(arrayOf(Manifest.permission.CAMERA)) }) { Text("Permitir câmera", color = LiveEntryOrange) }
                        TextButton(onClick = {
                            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                        }) { Text("Configurações", color = LiveEntrySecondary) }
                    }
                }
                previewError?.let {
                    Text(it, color = Color(0xFFFFB5A3), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { retry++ }, enabled = !locked) { Text("Tentar câmera novamente", color = LiveEntryOrange) }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Título da live", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    OutlinedTextField(value = title, onValueChange = { onTitle(it.take(120)) }, enabled = !locked,
                        modifier = Modifier.fillMaxWidth(), placeholder = { Text("O que vamos compartilhar hoje?") },
                        shape = RoundedCornerShape(14.dp), maxLines = 3,
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                            cursorColor = LiveEntryOrange, focusedBorderColor = LiveEntryOrange, unfocusedBorderColor = LiveEntryBorder,
                            focusedPlaceholderColor = LiveEntrySecondary, unfocusedPlaceholderColor = LiveEntrySecondary))
                    Text("Um bom título ajuda as pessoas a encontrar você. Opcional.", color = LiveEntrySecondary, style = MaterialTheme.typography.bodySmall)
                }
                Surface(shape = RoundedCornerShape(16.dp), color = LiveEntrySurface, border = BorderStroke(1.dp, LiveEntryBorder)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Default.Mic, null, tint = Color.White)
                        Text("Microfone", Modifier.weight(1f), color = Color.White)
                        Switch(checked = settings.micOn, enabled = !locked, modifier = Modifier.semantics { contentDescription = "Microfone" }, onCheckedChange = { enabled ->
                            if (enabled && !granted(Manifest.permission.RECORD_AUDIO)) launcher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                            onSettings(settings.copy(micOn = enabled))
                        }, colors = SwitchDefaults.colors(checkedTrackColor = LiveEntryOrange, checkedThumbColor = Color.White))
                    }
                }
                if (!settings.micOn) Text("Sua live vai começar sem áudio. Você poderá ativar o microfone durante a transmissão.",
                    color = LiveEntrySecondary, style = MaterialTheme.typography.bodySmall)
                if (!audioGranted && !settings.micOn) TextButton(onClick = {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                }, enabled = !locked) { Text("Permitir microfone nas configurações", color = LiveEntryOrange) }
                Surface(shape = RoundedCornerShape(16.dp), color = LiveEntrySurface, border = BorderStroke(1.dp, LiveEntryBorder)) {
                    Row(Modifier.fillMaxWidth().clickable(enabled = !locked) { showQuality = true }.heightIn(min = 58.dp)
                        .padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Default.Videocam, null, tint = Color.White)
                        Text("Qualidade", Modifier.weight(1f), color = Color.White)
                        Text(settings.quality.title, Modifier.widthIn(max = 140.dp), color = LiveEntrySecondary, style = MaterialTheme.typography.bodyMedium)
                        Icon(Icons.Default.ChevronRight, null, tint = LiveEntrySecondary)
                    }
                }
                error?.let { Text(it, color = Color(0xFFFFB5A3), style = MaterialTheme.typography.bodyMedium) }
                startError?.let { Text(it, color = Color(0xFFFFB5A3), style = MaterialTheme.typography.bodyMedium) }
                if (!canHost) Text("Sua liberação para transmitir precisa ser confirmada. Volte e atualize as lives.", color = LiveEntrySecondary)
                LiveOrangeButton(if (locked) "Preparando…" else "Iniciar transmissão", onClick = {
                    if (handingOff || busy) return@LiveOrangeButton
                    val ready = session ?: return@LiveOrangeButton
                    if (!granted(Manifest.permission.CAMERA) || (settings.micOn && !granted(Manifest.permission.RECORD_AUDIO))) {
                        launcher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                        return@LiveOrangeButton
                    }
                    focus.clearFocus()
                    startError = null
                    handingOff = true
                    val selected = settings.copy(frontCamera = ready.frontCamera)
                    scope.launch {
                        try {
                            ready.releaseForBroadcast()
                            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) onStart(title.trim(), selected)
                            else startError = "A transmissão não começou. Toque novamente quando estiver pronto."
                        } catch (_: TimeoutCancellationException) {
                            startError = "A câmera está terminando a prévia. Tente iniciar novamente."
                        } catch (cancelled: CancellationException) { throw cancelled
                        } catch (_: Exception) {
                            startError = "Não foi possível preparar a câmera. Tente novamente."
                        } finally { handingOff = false; retry++ }
                    }
                }, modifier = Modifier.fillMaxWidth(), busy = locked,
                    enabled = !locked && canHost && cameraGranted && session != null && streaming && foreground && (!settings.micOn || audioGranted))
                Text("Sua live começa quando você tocar no botão.", Modifier.align(Alignment.CenterHorizontally),
                    color = LiveEntrySecondary, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(4.dp))
            }
        }
    }
    if (showQuality) ModalBottomSheet(onDismissRequest = { showQuality = false }, containerColor = LiveEntrySurface, contentColor = Color.White) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Text("Qualidade da transmissão", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            LiveVideoQuality.entries.forEach { option ->
                Row(Modifier.fillMaxWidth().clickable(enabled = !locked) { onSettings(settings.copy(quality = option)); showQuality = false }
                    .padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = settings.quality == option, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = LiveEntryOrange))
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(option.title, color = Color.White)
                        Text(option.detail, color = LiveEntrySecondary, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
