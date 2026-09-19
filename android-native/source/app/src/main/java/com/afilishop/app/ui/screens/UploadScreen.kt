package com.afilishop.app.ui.screens

import android.Manifest
import android.content.ContentResolver
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.afilishop.app.media.PublishMediaComposer
import com.afilishop.app.model.Product
import com.afilishop.app.model.SocialVideo
import com.afilishop.app.ui.AfiliShopViewModel
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val MAX_VIDEO_BYTES = 500L * 1024L * 1024L
private val PublishOrange = Color(0xFFFF6A00)
private val PublishSurface = Color(0xFF16181D)

private enum class PublishStage { CAPTURE, PREVIEW, DETAILS }
private enum class CaptureMode { PHOTO, VIDEO }

@Composable
fun UploadScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    initialSound: SocialVideo? = null,
    onBack: () -> Unit,
    onPublished: () -> Unit,
    onTerms: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var stage by remember { mutableStateOf(PublishStage.CAPTURE) }
    var captureMode by remember { mutableStateOf(CaptureMode.VIDEO) }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var selectedMimeType by remember { mutableStateOf("video/mp4") }
    var description by remember { mutableStateOf("") }
    var acceptedGuidelines by remember { mutableStateOf(false) }
    var selectedSound by remember(initialSound?.id) { mutableStateOf(initialSound) }
    var selectedProduct by remember { mutableStateOf<Product?>(null) }
    var showSounds by remember { mutableStateOf(false) }
    var localMessage by remember { mutableStateOf<String?>(null) }
    var processingMedia by remember { mutableStateOf(false) }
    var waitingForVideoUpload by remember { mutableStateOf(false) }

    var cameraGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var audioGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_OFF) }
    var hasFlash by remember { mutableStateOf(false) }
    var canSwitchCamera by remember { mutableStateOf(false) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var videoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var activeRecording by remember { mutableStateOf<Recording?>(null) }
    var isRecording by remember { mutableStateOf(false) }
    var recordingSeconds by remember { mutableIntStateOf(0) }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }

    val availableSounds = remember(state.videos, initialSound?.id) {
        buildList {
            initialSound?.takeIf { it.videoUrl.isNotBlank() }?.let(::add)
            addAll(state.videos.filter { it.videoUrl.isNotBlank() })
        }.distinctBy { it.id }.take(20)
    }
    val linkableProducts = remember(
        state.home.products,
        state.home.premiumProducts,
        state.profileProducts,
        state.selectedProduct,
    ) {
        buildList {
            state.selectedProduct?.let(::add)
            addAll(state.profileProducts)
            addAll(state.home.premiumProducts)
            addAll(state.home.products)
        }.distinctBy { it.id }.take(40)
    }

    LaunchedEffect(initialSound?.id) {
        if (initialSound != null) selectedSound = initialSound
    }

    LaunchedEffect(state.selectedProduct?.id) {
        state.selectedProduct?.let { product ->
            if (selectedProduct == null || selectedProduct?.id == product.id) {
                selectedProduct = product
            }
        }
    }

    fun deleteOwnedDraftFile(uri: Uri?) {
        if (uri?.scheme != "file") return
        val file = uri.path?.let(::File) ?: return
        val ownedPrefix = file.name.startsWith("afilishop_photo_") ||
            file.name.startsWith("afilishop_record_") ||
            file.name.startsWith("afilishop_publish_")
        if (file.parentFile == context.cacheDir && ownedPrefix) {
            runCatching { file.delete() }
        }
    }

    fun clearLocalDraft() {
        deleteOwnedDraftFile(selectedUri)
        selectedUri = null
        selectedMimeType = "video/mp4"
        selectedSound = null
        selectedProduct = state.selectedProduct
        showSounds = false
        description = ""
        acceptedGuidelines = false
        localMessage = null
        stage = PublishStage.CAPTURE
        viewModel.cancelMediaUpload()
        viewModel.removeDraftVideo()
        viewModel.removeDraftCover()
    }

    fun useDraft(uri: Uri, mimeType: String) {
        if (selectedUri != uri) deleteOwnedDraftFile(selectedUri)
        selectedUri = uri
        selectedMimeType = mimeType
        showSounds = false
        localMessage = null
        stage = PublishStage.PREVIEW
    }

    val galleryPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            val type = resolvePickedMediaType(context.contentResolver, uri)
            when {
                type.startsWith("image/") -> useDraft(uri, type)
                type.startsWith("video/") -> {
                    val error = validateVideo(context.contentResolver, uri)
                    if (error == null) useDraft(uri, type)
                    else localMessage = error
                }
                else -> localMessage =
                    "Não consegui reconhecer este arquivo como vídeo. Tente abrir o vídeo pela galeria e compartilhar com o AfiliShop."
            }
        }
    }

    val permissions = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        cameraGranted = result[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        audioGranted = result[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!cameraGranted) localMessage = "Permita o acesso à câmera para criar uma publicação."
    }

    LaunchedEffect(Unit) {
        viewModel.removeDraftVideo()
        viewModel.removeDraftCover()
        if (!cameraGranted || !audioGranted) {
            permissions.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        }
    }

    LaunchedEffect(cameraGranted, lensFacing, previewView, stage, captureMode) {
        val view = previewView ?: return@LaunchedEffect
        if (!cameraGranted || stage != PublishStage.CAPTURE) return@LaunchedEffect

        val provider = runCatching {
            withContext(Dispatchers.IO) {
                ProcessCameraProvider.getInstance(context).get()
            }
        }.getOrElse {
            boundCamera = null
            videoCapture = null
            imageCapture = null
            canSwitchCamera = false
            localMessage = "Não foi possível iniciar a câmera neste aparelho."
            return@LaunchedEffect
        }

        val hasBackCamera = runCatching {
            provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
        }.getOrDefault(false)
        val hasFrontCamera = runCatching {
            provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
        }.getOrDefault(false)
        canSwitchCamera = hasBackCamera && hasFrontCamera

        val requestedSelector = if (lensFacing == CameraSelector.LENS_FACING_FRONT) {
            CameraSelector.DEFAULT_FRONT_CAMERA
        } else {
            CameraSelector.DEFAULT_BACK_CAMERA
        }
        val selector = when {
            runCatching { provider.hasCamera(requestedSelector) }.getOrDefault(false) -> requestedSelector
            hasBackCamera -> CameraSelector.DEFAULT_BACK_CAMERA
            hasFrontCamera -> CameraSelector.DEFAULT_FRONT_CAMERA
            else -> {
                boundCamera = null
                videoCapture = null
                imageCapture = null
                localMessage = "Este aparelho não disponibilizou uma câmera compatível."
                return@LaunchedEffect
            }
        }

        val selectedLens = if (selector == CameraSelector.DEFAULT_FRONT_CAMERA) {
            CameraSelector.LENS_FACING_FRONT
        } else {
            CameraSelector.LENS_FACING_BACK
        }
        if (selectedLens != lensFacing) {
            lensFacing = selectedLens
            return@LaunchedEffect
        }

        val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
        val photo = if (captureMode == CaptureMode.PHOTO) {
            ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .build()
        } else {
            null
        }
        val video = if (captureMode == CaptureMode.VIDEO) {
            val recorder = Recorder.Builder()
                .setQualitySelector(
                    QualitySelector.from(
                        Quality.HD,
                        FallbackStrategy.lowerQualityOrHigherThan(Quality.HD),
                    ),
                )
                .build()
            VideoCapture.withOutput(recorder)
        } else {
            null
        }

        runCatching {
            provider.unbindAll()
            val camera = when (captureMode) {
                CaptureMode.PHOTO -> provider.bindToLifecycle(
                    lifecycleOwner,
                    selector,
                    preview,
                    requireNotNull(photo),
                )
                CaptureMode.VIDEO -> provider.bindToLifecycle(
                    lifecycleOwner,
                    selector,
                    preview,
                    requireNotNull(video),
                )
            }
            boundCamera = camera
            hasFlash = camera.cameraInfo.hasFlashUnit()
            if (!hasFlash) flashMode = ImageCapture.FLASH_MODE_OFF
            photo?.flashMode = if (hasFlash) flashMode else ImageCapture.FLASH_MODE_OFF
            videoCapture = video
            imageCapture = photo
            localMessage = null
        }.onFailure {
            boundCamera = null
            videoCapture = null
            imageCapture = null
            hasFlash = false
            flashMode = ImageCapture.FLASH_MODE_OFF
            localMessage = "Não foi possível iniciar este modo da câmera neste aparelho."
        }
    }

    LaunchedEffect(boundCamera, imageCapture, flashMode, captureMode, hasFlash) {
        val camera = boundCamera
        val photo = imageCapture
        if (camera == null || photo == null || !hasFlash) {
            runCatching { camera?.cameraControl?.enableTorch(false) }
            return@LaunchedEffect
        }
        photo.flashMode = flashMode
        val torchEnabled = captureMode == CaptureMode.VIDEO && flashMode == ImageCapture.FLASH_MODE_ON
        runCatching { camera.cameraControl.enableTorch(torchEnabled) }
    }

    LaunchedEffect(isRecording) {
        recordingSeconds = 0
        while (isRecording) {
            delay(1_000)
            recordingSeconds += 1
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { activeRecording?.stop() }
            runCatching { boundCamera?.cameraControl?.enableTorch(false) }
            activeRecording = null
        }
    }

    LaunchedEffect(state.uploadedVideoUrl, waitingForVideoUpload) {
        if (waitingForVideoUpload && !state.uploadedVideoUrl.isNullOrBlank()) {
            waitingForVideoUpload = false
            viewModel.publishVideo(description.trim(), selectedProduct)
        }
    }

    LaunchedEffect(state.publishMessage) {
        if (state.publishMessage == "Publicação criada.") {
            deleteOwnedDraftFile(selectedUri)
            selectedUri = null
            delay(450)
            onPublished()
        }
    }

    when (stage) {
        PublishStage.CAPTURE -> CaptureStage(
            padding = padding,
            cameraGranted = cameraGranted,
            previewViewChanged = { previewView = it },
            captureMode = captureMode,
            onCaptureMode = { captureMode = it },
            flashMode = flashMode,
            hasFlash = hasFlash,
            canSwitchCamera = canSwitchCamera,
            onFlashMode = {
                if (!isRecording && hasFlash) {
                    flashMode = when (captureMode) {
                        CaptureMode.VIDEO -> if (flashMode == ImageCapture.FLASH_MODE_ON) {
                            ImageCapture.FLASH_MODE_OFF
                        } else {
                            ImageCapture.FLASH_MODE_ON
                        }
                        CaptureMode.PHOTO -> when (flashMode) {
                            ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_AUTO
                            ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
                            else -> ImageCapture.FLASH_MODE_OFF
                        }
                    }
                }
            },
            isRecording = isRecording,
            recordingSeconds = recordingSeconds,
            localMessage = localMessage,
            selectedSound = selectedSound,
            selectedProduct = selectedProduct,
            sounds = availableSounds,
            showSounds = showSounds,
            onToggleSounds = { showSounds = !showSounds },
            onSound = {
                selectedSound = it
                showSounds = false
            },
            onClose = {
                if (isRecording) activeRecording?.stop() else onBack()
            },
            onSwitchCamera = {
                if (!isRecording && canSwitchCamera) {
                    runCatching { boundCamera?.cameraControl?.enableTorch(false) }
                    lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                        CameraSelector.LENS_FACING_FRONT
                    } else CameraSelector.LENS_FACING_BACK
                }
            },
            onGallery = {
                if (!isRecording) {
                    galleryPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
                    )
                }
            },
            onCapture = {
                if (!cameraGranted) {
                    permissions.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                    return@CaptureStage
                }
                if (captureMode == CaptureMode.PHOTO) {
                    val capture = imageCapture ?: return@CaptureStage
                    capture.flashMode = if (hasFlash) flashMode else ImageCapture.FLASH_MODE_OFF
                    val file = File(context.cacheDir, "afilishop_photo_${System.currentTimeMillis()}.jpg")
                    val output = ImageCapture.OutputFileOptions.Builder(file).build()
                    capture.takePicture(
                        output,
                        ContextCompat.getMainExecutor(context),
                        object : ImageCapture.OnImageSavedCallback {
                            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                useDraft(Uri.fromFile(file), "image/jpeg")
                            }

                            override fun onError(exception: ImageCaptureException) {
                                runCatching { file.delete() }
                                localMessage = "Não foi possível tirar a foto. Tente novamente."
                            }
                        },
                    )
                } else if (isRecording) {
                    activeRecording?.stop()
                    activeRecording = null
                    isRecording = false
                } else {
                    val capture = videoCapture ?: return@CaptureStage
                    val file = File(context.cacheDir, "afilishop_record_${System.currentTimeMillis()}.mp4")
                    var prepared = capture.output.prepareRecording(
                        context,
                        FileOutputOptions.Builder(file).build(),
                    )
                    if (audioGranted) prepared = prepared.withAudioEnabled()
                    activeRecording = prepared.start(ContextCompat.getMainExecutor(context)) { event ->
                        when (event) {
                            is VideoRecordEvent.Start -> isRecording = true
                            is VideoRecordEvent.Finalize -> {
                                activeRecording = null
                                isRecording = false
                                if (!event.hasError()) {
                                    useDraft(Uri.fromFile(file), "video/mp4")
                                } else {
                                    runCatching { file.delete() }
                                    localMessage = "A gravação não pôde ser concluída. Tente novamente."
                                }
                            }
                        }
                    }
                }
            },
        )

        PublishStage.PREVIEW -> {
            val uri = selectedUri
            if (uri == null) {
                stage = PublishStage.CAPTURE
                return
            }
            PreviewStage(
                padding = padding,
                uri = uri,
                mimeType = selectedMimeType,
                selectedSound = selectedSound,
                selectedProduct = selectedProduct,
                sounds = availableSounds,
                showSounds = showSounds,
                onToggleSounds = { showSounds = !showSounds },
                onSound = {
                    selectedSound = it
                    showSounds = false
                },
                onBack = { stage = PublishStage.CAPTURE },
                onDelete = { clearLocalDraft() },
                onNext = { stage = PublishStage.DETAILS },
            )
        }

        PublishStage.DETAILS -> {
            val uri = selectedUri
            if (uri == null) {
                stage = PublishStage.CAPTURE
                return
            }
            DetailsStage(
                padding = padding,
                uri = uri,
                mimeType = selectedMimeType,
                selectedSound = selectedSound,
                description = description,
                onDescription = { description = it.take(500) },
                products = linkableProducts,
                selectedProduct = selectedProduct,
                onProduct = { selectedProduct = it },
                acceptedGuidelines = acceptedGuidelines,
                onAcceptedGuidelines = { acceptedGuidelines = it },
                message = localMessage ?: state.publishMessage,
                busy = processingMedia || state.isUploading || waitingForVideoUpload,
                onBack = { stage = PublishStage.PREVIEW },
                onRemove = { clearLocalDraft() },
                onCancelUpload = {
                    waitingForVideoUpload = false
                    processingMedia = false
                    viewModel.cancelMediaUpload()
                    localMessage = "Envio cancelado."
                },
                onTerms = onTerms,
                onPublish = {
                    val userId = state.user?.id
                    if (userId.isNullOrBlank()) {
                        localMessage = "Entre na sua conta para publicar."
                        return@DetailsStage
                    }
                    processingMedia = true
                    localMessage = when {
                        selectedSound != null -> "Preparando vídeo com o som escolhido…"
                        selectedMimeType.startsWith("image/") -> "Preparando sua foto…"
                        else -> "Preparando publicação…"
                    }

                    PublishMediaComposer.prepare(
                        context = context,
                        sourceUri = uri,
                        sourceMimeType = selectedMimeType,
                        reusedAudioVideoUrl = selectedSound?.videoUrl,
                    ) { result ->
                        result.onSuccess { finalUri ->
                            processingMedia = false
                            val uploadError = prepareVideoUpload(
                                resolver = context.contentResolver,
                                uri = finalUri,
                                userId = userId,
                                viewModel = viewModel,
                            )
                            if (uploadError == null) {
                                waitingForVideoUpload = true
                                localMessage = "Enviando publicação…"
                            } else {
                                localMessage = uploadError
                            }
                        }.onFailure {
                            processingMedia = false
                            localMessage = "Não foi possível preparar esta mídia. Tente outro vídeo, foto ou som."
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun CaptureStage(
    padding: PaddingValues,
    cameraGranted: Boolean,
    previewViewChanged: (PreviewView) -> Unit,
    captureMode: CaptureMode,
    onCaptureMode: (CaptureMode) -> Unit,
    flashMode: Int,
    hasFlash: Boolean,
    canSwitchCamera: Boolean,
    onFlashMode: () -> Unit,
    isRecording: Boolean,
    recordingSeconds: Int,
    localMessage: String?,
    selectedSound: SocialVideo?,
    selectedProduct: Product?,
    sounds: List<SocialVideo>,
    showSounds: Boolean,
    onToggleSounds: () -> Unit,
    onSound: (SocialVideo) -> Unit,
    onClose: () -> Unit,
    onSwitchCamera: () -> Unit,
    onGallery: () -> Unit,
    onCapture: () -> Unit,
) {
    Scaffold(modifier = Modifier.padding(padding)) { inner ->
        Box(Modifier.fillMaxSize().padding(inner).background(Color.Black)) {
            if (cameraGranted) {
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            previewViewChanged(this)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Fechar", tint = Color.White) }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.55f),
                    modifier = Modifier.clickable(enabled = !isRecording, onClick = onToggleSounds),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.MusicNote, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Text(
                            selectedSound?.profile?.displayName?.let { "Som de $it" } ?: "Adicionar som",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 6.dp),
                            maxLines = 1,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onFlashMode,
                        enabled = hasFlash && !isRecording,
                    ) {
                        Icon(
                            imageVector = when (flashMode) {
                                ImageCapture.FLASH_MODE_ON -> Icons.Default.FlashOn
                                ImageCapture.FLASH_MODE_AUTO -> Icons.Default.FlashAuto
                                else -> Icons.Default.FlashOff
                            },
                            contentDescription = when (flashMode) {
                                ImageCapture.FLASH_MODE_ON -> "Flash ligado"
                                ImageCapture.FLASH_MODE_AUTO -> "Flash automático"
                                else -> "Flash desligado"
                            },
                            tint = if (hasFlash) {
                                if (flashMode == ImageCapture.FLASH_MODE_OFF) Color.White else PublishOrange
                            } else Color.White.copy(alpha = 0.35f),
                        )
                    }
                    IconButton(onClick = onSwitchCamera, enabled = canSwitchCamera && !isRecording) {
                        Icon(Icons.Default.Cameraswitch, "Trocar câmera", tint = Color.White)
                    }
                }
            }

            selectedProduct?.let { product ->
                ProductComposerPill(
                    product = product,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 58.dp),
                )
            }

            if (isRecording) {
                Text(
                    formatRecordingTime(recordingSeconds),
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = if (selectedProduct == null) 58.dp else 102.dp)
                        .background(Color(0xFFD91C3F), RoundedCornerShape(50))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }

            localMessage?.let {
                Text(
                    it,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 24.dp)
                        .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                        .padding(12.dp),
                )
            }

            if (showSounds && sounds.isNotEmpty() && !isRecording) {
                SoundPicker(
                    sounds = sounds,
                    selected = selectedSound,
                    onSound = onSound,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 166.dp),
                )
            }

            Column(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 30.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    CaptureSideButton(Icons.Default.Collections, "Galeria", onGallery)
                    Box(
                        modifier = Modifier
                            .size(88.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable(enabled = cameraGranted, onClick = onCapture),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (captureMode == CaptureMode.PHOTO) {
                            Box(Modifier.size(70.dp).clip(CircleShape).background(Color.White))
                        } else {
                            Box(
                                Modifier
                                    .size(if (isRecording) 34.dp else 68.dp)
                                    .clip(if (isRecording) RoundedCornerShape(10.dp) else CircleShape)
                                    .background(Color(0xFFFF2D55)),
                            )
                        }
                    }
                    Spacer(Modifier.size(52.dp))
                }

                Row(
                    modifier = Modifier.padding(top = 13.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    ModeText("Foto", captureMode == CaptureMode.PHOTO && !isRecording) {
                        if (!isRecording) onCaptureMode(CaptureMode.PHOTO)
                    }
                    ModeText("Vídeo", captureMode == CaptureMode.VIDEO) {
                        if (!isRecording) onCaptureMode(CaptureMode.VIDEO)
                    }
                    ModeText("Galeria", false) {
                        if (!isRecording) onGallery()
                    }
                }
            }
        }
    }
}

@Composable
private fun ProductComposerPill(product: Product, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = Color.Black.copy(alpha = 0.72f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.ShoppingBag, null, tint = PublishOrange, modifier = Modifier.size(17.dp))
            Text(
                product.title,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 6.dp),
            )
        }
    }
}

@Composable
private fun CaptureSideButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, label, tint = Color.White)
        }
        Text(label, color = Color.White, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun ModeText(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text,
        color = if (selected) Color.White else Color.White.copy(alpha = 0.62f),
        fontWeight = if (selected) FontWeight.Black else FontWeight.SemiBold,
        modifier = Modifier.clickable(onClick = onClick).padding(6.dp),
    )
}

@Composable
private fun SoundPicker(
    sounds: List<SocialVideo>,
    selected: SocialVideo?,
    onSound: (SocialVideo) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Black.copy(alpha = 0.82f)),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(Modifier.padding(vertical = 12.dp)) {
            Text(
                "Sons dos criadores",
                color = Color.White,
                fontWeight = FontWeight.Black,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(sounds, key = { it.id }) { sound ->
                    val chosen = selected?.id == sound.id
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (chosen) PublishOrange else PublishSurface,
                        modifier = Modifier.clickable { onSound(sound) },
                    ) {
                        Column(Modifier.padding(10.dp).size(width = 128.dp, height = 52.dp)) {
                            Text(
                                sound.profile?.displayName ?: "Criador AfiliShop",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                sound.soundTitle?.takeIf { it.isNotBlank() }
                                    ?: sound.caption?.takeIf { it.isNotBlank() }
                                    ?: "Som original",
                                color = Color.White.copy(alpha = 0.72f),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewStage(
    padding: PaddingValues,
    uri: Uri,
    mimeType: String,
    selectedSound: SocialVideo?,
    selectedProduct: Product?,
    sounds: List<SocialVideo>,
    showSounds: Boolean,
    onToggleSounds: () -> Unit,
    onSound: (SocialVideo) -> Unit,
    onBack: () -> Unit,
    onDelete: () -> Unit,
    onNext: () -> Unit,
) {
    Scaffold(modifier = Modifier.padding(padding), containerColor = Color.Black) { inner ->
        Box(Modifier.fillMaxSize().padding(inner).background(Color.Black)) {
            DraftMediaPreview(uri, mimeType, selectedSound)

            Row(
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Voltar", tint = Color.White) }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.55f),
                    modifier = Modifier.clickable(onClick = onToggleSounds),
                ) {
                    Row(
                        Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.MusicNote, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Text(
                            selectedSound?.profile?.displayName?.let { "Som de $it" } ?: "Adicionar som",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.DeleteOutline, "Remover vídeo", tint = Color.White)
                }
            }

            selectedProduct?.let {
                ProductComposerPill(
                    product = it,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 58.dp),
                )
            }

            if (showSounds && sounds.isNotEmpty()) {
                SoundPicker(
                    sounds = sounds,
                    selected = selectedSound,
                    onSound = onSound,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 88.dp),
                )
            }

            Button(
                onClick = onNext,
                modifier = Modifier.align(Alignment.BottomEnd).padding(18.dp),
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = PublishOrange),
                shape = RoundedCornerShape(50),
            ) {
                Text("Avançar", fontWeight = FontWeight.Black)
            }
        }
    }
}

@Composable
private fun DraftMediaPreview(uri: Uri, mimeType: String, selectedSound: SocialVideo?) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (mimeType.startsWith("image/")) {
            AsyncImage(
                model = uri,
                contentDescription = "Prévia da foto",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
            )
        } else {
            DraftVideoPlayer(uri = uri, muted = selectedSound != null)
        }
        selectedSound?.let { DraftSoundPlayer(it.videoUrl) }
    }
}

@Composable
private fun DraftVideoPlayer(uri: Uri, muted: Boolean) {
    val context = LocalContext.current
    val player = remember(uri) {
        val renderersFactory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)
        ExoPlayer.Builder(context, renderersFactory).build().apply {
            setMediaItem(MediaItem.fromUri(uri))
            repeatMode = Player.REPEAT_MODE_ONE
            playWhenReady = true
            prepare()
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(muted) { player.volume = if (muted) 0f else 1f }
    DisposableEffect(player, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> player.play()
                Lifecycle.Event.ON_STOP -> player.pause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            player.release()
        }
    }
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                setShutterBackgroundColor(android.graphics.Color.BLACK)
                this.player = player
            }
        },
        update = { it.player = player },
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun DraftSoundPlayer(url: String) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val player = remember(url) {
        val renderersFactory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)
        ExoPlayer.Builder(context, renderersFactory).build().apply {
            setMediaItem(MediaItem.fromUri(url))
            repeatMode = Player.REPEAT_MODE_ONE
            playWhenReady = true
            prepare()
        }
    }
    DisposableEffect(player, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> player.play()
                Lifecycle.Event.ON_STOP -> player.pause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            player.release()
        }
    }
}

@Composable
private fun DetailsStage(
    padding: PaddingValues,
    uri: Uri,
    mimeType: String,
    selectedSound: SocialVideo?,
    description: String,
    onDescription: (String) -> Unit,
    products: List<Product>,
    selectedProduct: Product?,
    onProduct: (Product?) -> Unit,
    acceptedGuidelines: Boolean,
    onAcceptedGuidelines: (Boolean) -> Unit,
    message: String?,
    busy: Boolean,
    onBack: () -> Unit,
    onRemove: () -> Unit,
    onCancelUpload: () -> Unit,
    onTerms: () -> Unit,
    onPublish: () -> Unit,
) {
    Scaffold(modifier = Modifier.padding(padding), containerColor = Color.Black) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .background(Color.Black)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = onBack, enabled = !busy) { Icon(Icons.Default.ArrowBack, "Voltar", tint = Color.White) }
                Text(
                    "Nova publicação",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                    color = Color.White,
                )
                IconButton(onClick = onRemove, enabled = !busy) {
                    Icon(Icons.Default.DeleteOutline, "Remover vídeo", tint = Color.White)
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth().height(210.dp),
                shape = RoundedCornerShape(20.dp),
            ) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    DraftMediaPreview(uri, mimeType, selectedSound)
                    selectedSound?.let {
                        Surface(
                            modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
                            color = Color.Black.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(50),
                        ) {
                            Row(
                                Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Default.MusicNote, null, tint = Color.White, modifier = Modifier.size(15.dp))
                                Text(
                                    "Som de ${it.profile?.displayName ?: "criador"}",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(start = 4.dp),
                                )
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = description,
                onValueChange = onDescription,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Descrição") },
                placeholder = { Text("Conte algo sobre esta publicação…") },
                supportingText = { Text("${description.length}/500") },
                maxLines = 3,
                enabled = !busy,
                shape = RoundedCornerShape(18.dp),
            )

            if (products.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.ShoppingBag, null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        "Vincular produto",
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 7.dp),
                    )
                    Spacer(Modifier.weight(1f))
                    selectedProduct?.let {
                        TextButton(onClick = { onProduct(null) }, enabled = !busy) { Text("Remover") }
                    }
                }
                selectedProduct?.let { selected ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (!selected.imageUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = selected.imageUrl,
                                    contentDescription = selected.title,
                                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)),
                                    contentScale = ContentScale.Crop,
                                )
                            } else {
                                Box(
                                    Modifier.size(48.dp).clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Default.ShoppingBag, null)
                                }
                            }
                            Text(
                                selected.title,
                                modifier = Modifier.weight(1f).padding(start = 10.dp),
                                fontWeight = FontWeight.Black,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(products, key = { it.id }) { product ->
                        val selected = selectedProduct?.id == product.id
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.clickable(enabled = !busy) { onProduct(product) },
                        ) {
                            Text(
                                product.title,
                                modifier = Modifier
                                    .padding(horizontal = 12.dp, vertical = 9.dp)
                                    .size(width = 130.dp, height = 20.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (selected) FontWeight.Black else FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = acceptedGuidelines,
                    onCheckedChange = onAcceptedGuidelines,
                    enabled = !busy,
                )
                Column(Modifier.weight(1f)) {
                    Text("Posso publicar este conteúdo.", color = Color.White)
                    TextButton(onClick = onTerms, enabled = !busy, contentPadding = PaddingValues(0.dp)) {
                        Text("Regras da comunidade e termos")
                    }
                }
            }

            message?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Spacer(Modifier.weight(1f))

            if (busy) {
                OutlinedButton(
                    onClick = onCancelUpload,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Text("Cancelar envio")
                }
            }

            Button(
                onClick = onPublish,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                enabled = acceptedGuidelines && !busy,
                shape = RoundedCornerShape(18.dp),
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = PublishOrange),
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = Color.White,
                    )
                } else {
                    Icon(Icons.Default.Send, null)
                }
                Text(
                    if (busy) "Preparando…" else "Publicar agora",
                    modifier = Modifier.padding(start = 8.dp),
                    fontWeight = FontWeight.Black,
                )
            }
        }
    }
}

private val COMMON_VIDEO_EXTENSIONS = setOf(
    "mp4", "m4v", "mov", "webm", "mkv", "3gp", "3g2", "ts", "mts", "m2ts",
)

private fun resolvePickedMediaType(resolver: ContentResolver, uri: Uri): String {
    val reported = resolver.getType(uri).orEmpty().lowercase()
    if (reported.startsWith("video/") || reported.startsWith("image/")) return reported

    val displayName = resolver.query(
        uri,
        arrayOf(OpenableColumns.DISPLAY_NAME),
        null,
        null,
        null,
    )?.use { cursor ->
        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
    }.orEmpty()

    val extension = displayName
        .substringAfterLast('.', "")
        .lowercase()
        .takeIf(String::isNotBlank)
        ?: uri.lastPathSegment
            ?.substringAfterLast('.', "")
            ?.lowercase()
            .orEmpty()

    if (extension in COMMON_VIDEO_EXTENSIONS) {
        return MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(extension)
            ?.takeIf { it.startsWith("video/") }
            ?: "video/mp4"
    }

    return reported
}

private fun validateVideo(resolver: ContentResolver, uri: Uri): String? {
    val size = resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
        val index = cursor.getColumnIndex(OpenableColumns.SIZE)
        if (index >= 0 && cursor.moveToFirst()) cursor.getLong(index) else null
    }
    if (size != null && size > MAX_VIDEO_BYTES) return "O vídeo pode ter no máximo 500 MB."
    return null
}

private fun prepareVideoUpload(
    resolver: ContentResolver,
    uri: Uri,
    userId: String,
    viewModel: AfiliShopViewModel,
): String? {
    val validation = validateVideo(resolver, uri)
    if (validation != null) return validation

    // PublishMediaComposer always produces a compatibility MP4 (H.264/AAC).
    val contentType = "video/mp4"
    val extension = MimeTypeMap.getSingleton()
        .getExtensionFromMimeType(contentType)
        ?.takeIf { it.matches(Regex("[a-z0-9]{2,5}")) }
        ?: "mp4"
    val path = "$userId/posts/${UUID.randomUUID()}.$extension"
    viewModel.uploadMedia("videos", path, uri, contentType, "video")
    return null
}

private fun formatRecordingTime(seconds: Int): String {
    val minutes = seconds / 60
    val remaining = seconds % 60
    return String.format("%02d:%02d", minutes, remaining)
}
