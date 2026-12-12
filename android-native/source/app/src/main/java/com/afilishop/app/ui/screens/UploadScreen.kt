package com.afilishop.app.ui.screens

import android.Manifest
import android.content.ContentResolver
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import android.provider.Settings
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ZoomState
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.filled.ShoppingBag
import com.afilishop.app.ui.components.AfiliButton as Button
import com.afilishop.app.ui.components.AfiliCard as Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.afilishop.app.ui.components.AfiliOutlinedButton as OutlinedButton
import com.afilishop.app.ui.components.AfiliTextField as OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.afilishop.app.media.PublishMediaComposer
import com.afilishop.app.media.cameraZoomLabel
import com.afilishop.app.media.cameraZoomStops
import com.afilishop.app.media.selectedCameraZoomStop
import com.afilishop.app.model.resolvePublicationCategory
import com.afilishop.app.media.NativeCameraSession
import com.afilishop.app.media.openNativeCamera
import com.afilishop.app.media.awaitCameraResult
import com.afilishop.app.media.PhotoDraft
import com.afilishop.app.media.PhotoPreparationException
import com.afilishop.app.media.movePhoto
import com.afilishop.app.media.orderedNewPhotoSources
import com.afilishop.app.media.PhotoProcessor
import com.afilishop.app.model.PhotoAlbum
import com.afilishop.app.ui.components.PhotoCropEditor
import com.afilishop.app.ui.components.PhotoDraftPreview
import com.afilishop.app.ui.components.AfiliCreateBadge
import com.afilishop.app.ui.components.AfiliCreateIcon
import com.afilishop.app.ui.components.AfiliCreateShape
import com.afilishop.app.model.Category
import com.afilishop.app.model.Product
import com.afilishop.app.model.SocialVideo
import com.afilishop.app.ui.AfiliShopViewModel
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.afilishop.app.data.SavedAudioStore
import com.afilishop.app.model.audioKey
import com.afilishop.app.model.audioOwner
import com.afilishop.app.model.audioTitle
import com.afilishop.app.model.forAudioReuse
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.delay

private const val MAX_SOURCE_VIDEO_BYTES = 500L * 1024L * 1024L
private const val MAX_UPLOAD_VIDEO_BYTES = 40L * 1024L * 1024L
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
    val scope = rememberCoroutineScope()

    var stage by rememberSaveable { mutableStateOf(PublishStage.CAPTURE) }
    var captureMode by remember { mutableStateOf(CaptureMode.VIDEO) }
    var selectedUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var selectedMimeType by rememberSaveable { mutableStateOf("video/mp4") }
    var description by rememberSaveable { mutableStateOf("") }
    var selectedCategoryId by rememberSaveable { mutableStateOf<String?>(null) }
    var madeForKids by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var acceptedGuidelines by remember { mutableStateOf(false) }
    var selectedSound by remember(initialSound?.id) { mutableStateOf(initialSound?.forAudioReuse()) }
    var selectedProduct by remember { mutableStateOf<Product?>(null) }
    var showSounds by remember { mutableStateOf(false) }
    var localMessage by remember { mutableStateOf<String?>(null) }
    var processingMedia by remember { mutableStateOf(false) }
    var waitingForVideoUpload by remember { mutableStateOf(false) }
    var publishingPost by remember { mutableStateOf(false) }
    var draftInitialized by rememberSaveable { mutableStateOf(false) }
    var photos by rememberSaveable(stateSaver = listSaver<List<PhotoDraft>, String>(
        save = { list -> list.map { Json.encodeToString(it) } },
        restore = { list -> list.map { Json.decodeFromString<PhotoDraft>(it) } },
    )) { mutableStateOf(emptyList()) }
    var editingPhotoId by remember { mutableStateOf<String?>(null) }
    var processingPhotos by remember { mutableStateOf(false) }
    var photoPreparationLabel by remember { mutableStateOf("Preparando fotos…") }
    var photoOperation by remember { mutableStateOf<Job?>(null) }
    var cropError by remember { mutableStateOf<String?>(null) }
    var cancelPreparation by remember { mutableStateOf<(() -> Unit)?>(null) }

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
    var cameraSession by remember { mutableStateOf<NativeCameraSession?>(null) }
    var cameraReady by remember { mutableStateOf(false) }
    var cameraStarting by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var cameraRetry by remember { mutableIntStateOf(0) }
    var captureBusy by remember { mutableStateOf(false) }
    var zoomRatio by remember { mutableFloatStateOf(1f) }
    var zoomTarget by remember { mutableFloatStateOf(1f) }
    var minZoom by remember { mutableFloatStateOf(1f) }
    var maxZoom by remember { mutableFloatStateOf(1f) }
    var externalCameraActive by rememberSaveable { mutableStateOf(false) }
    var externalCapturePath by rememberSaveable { mutableStateOf<String?>(null) }

    val savedAudioStore = remember(state.user?.id) { SavedAudioStore(context, state.user?.id) }
    var savedAudio by remember(state.user?.id) { mutableStateOf<List<SocialVideo>>(emptyList()) }
    LaunchedEffect(savedAudioStore) {
        try {
            savedAudioStore.observe().collect { savedAudio = it }
        } catch (cancelled: CancellationException) { throw cancelled
        } catch (_: Exception) { localMessage = "Não foi possível carregar os áudios salvos neste aparelho." }
    }
    val availableSounds = remember(state.videos, initialSound, savedAudio) {
        buildList {
            initialSound?.takeIf { it.videoUrl.isNotBlank() }?.let(::add)
            addAll(savedAudio)
            addAll(state.videos.filter { it.videoUrl.isNotBlank() }.take(20))
        }.distinctBy { it.audioKey() }.map { it.forAudioReuse() }
    }
    val publishCategories = remember(state.home.categories) {
        state.home.categories.filter { it.id.isNotBlank() && it.name.isNotBlank() }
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
        if (initialSound != null) selectedSound = initialSound.forAudioReuse()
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
        if (file.parentFile in listOf(context.cacheDir, File(context.cacheDir, "captures")) && ownedPrefix) {
            runCatching { file.delete() }
        }
    }

    fun clearLocalDraft() {
        photoOperation?.cancel()
        cancelPreparation?.invoke()
        processingMedia = false
        waitingForVideoUpload = false
        photos.forEach { deleteOwnedDraftFile(Uri.parse(it.sourceUri)); deleteOwnedDraftFile(Uri.parse(it.frameUri)) }
        photos = emptyList()
        deleteOwnedDraftFile(selectedUri)
        selectedUri = null
        selectedMimeType = "video/mp4"
        selectedSound = null
        selectedProduct = null
        viewModel.clearSelectedProduct()
        showSounds = false
        description = ""
        selectedCategoryId = null
        madeForKids = null
        acceptedGuidelines = false
        localMessage = null
        stage = PublishStage.CAPTURE
        viewModel.cancelMediaUpload()
        viewModel.removeDraftVideo()
        viewModel.removeDraftCover()
    }

    fun importPhotos(uris: List<Uri>, append: Boolean) {
        if (processingPhotos || uris.isEmpty()) return
        val existing = if (append) photos else emptyList()
        val incoming = try {
            orderedNewPhotoSources(existing, uris.map(Uri::toString), PhotoAlbum.MAX_PHOTOS).map(Uri::parse)
        } catch (_: IllegalArgumentException) {
            localMessage = "Você pode publicar até ${PhotoAlbum.MAX_PHOTOS} fotos. Adicione no máximo ${PhotoAlbum.MAX_PHOTOS - existing.size} agora."
            return
        }
        if (incoming.isEmpty()) return
        localMessage = null
        processingPhotos = true
        photoOperation = scope.launch {
            val prepared = mutableListOf<PhotoDraft>()
            var applied = false
            try {
                incoming.forEachIndexed { index, uri ->
                    photoPreparationLabel = "Preparando foto ${index + 1} de ${incoming.size}…"
                    prepared += withContext(Dispatchers.IO) {
                        runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                        PhotoProcessor.prepare(context, uri)
                    }
                }
                if (!append) {
                    photos.forEach { deleteOwnedDraftFile(Uri.parse(it.sourceUri)); deleteOwnedDraftFile(Uri.parse(it.frameUri)) }
                    deleteOwnedDraftFile(selectedUri)
                }
                photos = existing + prepared
                selectedUri = Uri.parse(photos.first().frameUri)
                selectedMimeType = "image/jpeg"
                showSounds = false
                viewModel.removeDraftVideo()
                viewModel.removeDraftCover()
                stage = PublishStage.PREVIEW
                applied = true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                localMessage = (failure as? PhotoPreparationException)?.message
                    ?: "Não foi possível abrir uma das fotos. Escolha outra imagem e tente novamente."
            } finally {
                if (!applied) prepared.forEach { deleteOwnedDraftFile(Uri.parse(it.frameUri)) }
                processingPhotos = false
                photoOperation = null
            }
        }
    }

    fun useDraft(uri: Uri, mimeType: String) {
        if (mimeType.startsWith("image/")) {
            importPhotos(listOf(uri), append = photos.isNotEmpty())
            return
        }
        photos.forEach { deleteOwnedDraftFile(Uri.parse(it.sourceUri)); deleteOwnedDraftFile(Uri.parse(it.frameUri)) }
        photos = emptyList()
        if (selectedUri != uri) deleteOwnedDraftFile(selectedUri)
        viewModel.removeDraftVideo()
        viewModel.removeDraftCover()
        selectedUri = uri
        selectedMimeType = mimeType
        showSounds = false
        localMessage = null
        stage = PublishStage.PREVIEW
    }

    fun stopRecording() {
        if (captureBusy) return
        val recording = activeRecording ?: return
        captureBusy = true
        try {
            recording.stop()
            // Keep mode/lens changes disabled until CameraX finishes writing the file.
        } catch (_: Exception) {
            activeRecording = null
            isRecording = false
            captureBusy = false
            localMessage = "Não foi possível finalizar a gravação. Tente novamente."
        }
    }

    fun finishExternalCapture(success: Boolean, mimeType: String) {
        val file = externalCapturePath?.let(::File)
        externalCapturePath = null
        externalCameraActive = false
        if (success && file != null && file.exists() && file.length() > 0L) {
            if (mimeType.startsWith("video/") && file.length() > MAX_SOURCE_VIDEO_BYTES) {
                deleteOwnedDraftFile(Uri.fromFile(file))
                localMessage = "O vídeo ultrapassa o limite de 500 MB. Grave um vídeo menor."
            } else useDraft(Uri.fromFile(file), mimeType)
        } else {
            file?.let { deleteOwnedDraftFile(Uri.fromFile(it)) }
        }
    }

    fun handleGallerySelection(uris: List<Uri>, append: Boolean) {
        if (processingPhotos || uris.isEmpty()) return
        if (uris.size > PhotoAlbum.MAX_PHOTOS) {
            localMessage = "Selecione até ${PhotoAlbum.MAX_PHOTOS} fotos."
            return
        }
        processingPhotos = true
        photoPreparationLabel = "Abrindo seleção…"
        photoOperation = scope.launch {
            val thisJob = coroutineContext[Job]
            try {
                // Document/cloud providers may block on metadata; keep them off
                // the UI thread, just like decoding and writing the JPEGs.
                val types = withContext(Dispatchers.IO) {
                    uris.map { resolvePickedMediaType(context.contentResolver, it) }
                }
                val videoError = if (!append && uris.size == 1 && types.single().startsWith("video/")) {
                    withContext(Dispatchers.IO) { validateSourceVideo(context.contentResolver, uris.single()) }
                } else null
                processingPhotos = false
                when {
                    types.all { it.startsWith("image/") } -> importPhotos(uris, append)
                    !append && uris.size == 1 && types.single().startsWith("video/") -> {
                        if (videoError == null) useDraft(uris.single(), types.single())
                        else localMessage = videoError
                    }
                    append -> localMessage = "Escolha somente fotos para adicionar à sequência."
                    else -> localMessage = "Escolha até ${PhotoAlbum.MAX_PHOTOS} fotos ou um único vídeo para esta publicação."
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                localMessage = "Não foi possível abrir a seleção. Tente novamente."
            } finally {
                // importPhotos may have taken over this slot with its own job.
                if (photoOperation === thisJob) {
                    processingPhotos = false
                    photoOperation = null
                }
            }
        }
    }

    val devicePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) {
        finishExternalCapture(it, "image/jpeg")
    }
    val deviceVideo = rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()) {
        finishExternalCapture(it, "video/mp4")
    }

    val galleryPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(PhotoAlbum.MAX_PHOTOS),
    ) { uris -> handleGallerySelection(uris, append = false) }

    val addPhotoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(PhotoAlbum.MAX_PHOTOS),
    ) { uris -> handleGallerySelection(uris, append = true) }

    // ACTION_OPEN_DOCUMENT does not promise multi-selection tap order. Devices
    // without a Photo Picker add one photo at a time instead of silently sorting
    // a batch; the preview's + action builds the same ordered carousel.
    val singleGalleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { handleGallerySelection(listOf(it), append = false) }
    }
    val singleAddPhotoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { handleGallerySelection(listOf(it), append = true) }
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
        if (!draftInitialized) {
            viewModel.removeDraftVideo()
            viewModel.removeDraftCover()
            draftInitialized = true
        }
        if (stage == PublishStage.CAPTURE && (!cameraGranted || !audioGranted)) {
            permissions.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        }
    }

    // Returning from permissions/settings rechecks the real Android grant.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                cameraGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                audioGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(cameraGranted, lensFacing, previewView, stage, captureMode, cameraRetry, externalCameraActive, processingPhotos) {
        val view = previewView ?: return@LaunchedEffect
        if (!cameraGranted || stage != PublishStage.CAPTURE || externalCameraActive || processingPhotos) return@LaunchedEffect
        cameraSession?.close()
        cameraSession = null
        boundCamera = null
        imageCapture = null
        videoCapture = null
        cameraError = null
        localMessage = null
        cameraStarting = true
        cameraReady = false
        minZoom = 1f
        maxZoom = 1f
        zoomRatio = 1f
        var opened: NativeCameraSession? = null
        try {
            opened = withTimeoutOrNull(15_000L) {
                openNativeCamera(context, lifecycleOwner, view, lensFacing, captureMode == CaptureMode.PHOTO)
            } ?: error("A câmera demorou para responder.")
            cameraSession = opened
            boundCamera = opened.camera
            imageCapture = opened.imageCapture
            videoCapture = opened.videoCapture
            canSwitchCamera = opened.canSwitchCamera
            hasFlash = opened.camera.cameraInfo.hasFlashUnit()
            if (!hasFlash || (captureMode == CaptureMode.VIDEO && flashMode == ImageCapture.FLASH_MODE_AUTO)) {
                flashMode = ImageCapture.FLASH_MODE_OFF
            }
            opened.camera.cameraInfo.zoomState.value?.let { zoom ->
                minZoom = zoom.minZoomRatio
                maxZoom = zoom.maxZoomRatio
                zoomRatio = zoom.zoomRatio
            }
            zoomTarget = 1f.coerceIn(minZoom, maxZoom)
            awaitCancellation()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            cameraError = "Não foi possível abrir a câmera agora. Tente novamente ou use a câmera do aparelho."
            cameraStarting = false
        } finally {
            opened?.close()
            if (cameraSession === opened) {
                cameraSession = null
                boundCamera = null
                imageCapture = null
                videoCapture = null
                cameraReady = false
                cameraStarting = false
                hasFlash = false
                canSwitchCamera = false
            }
        }
    }

    DisposableEffect(boundCamera, lifecycleOwner) {
        val camera = boundCamera
        val stateObserver = Observer<CameraState> { current ->
            if (boundCamera !== camera) return@Observer
            cameraReady = current.type == CameraState.Type.OPEN && current.error == null
            if (cameraReady) {
                cameraStarting = false
                cameraError = null
            }
            current.error?.let { error ->
                cameraStarting = false
                cameraError = when (error.code) {
                    CameraState.ERROR_CAMERA_IN_USE, CameraState.ERROR_MAX_CAMERAS_IN_USE ->
                        "A câmera está ocupada. Feche o outro aplicativo e tente novamente."
                    CameraState.ERROR_CAMERA_DISABLED ->
                        "O Android bloqueou o acesso à câmera. Confira as permissões e os controles de privacidade."
                    else -> "A câmera não abriu neste modo. Tente novamente ou use a câmera do aparelho."
                }
            }
        }
        val zoomObserver = Observer<ZoomState> { zoom ->
            if (boundCamera !== camera) return@Observer
            zoomRatio = zoom.zoomRatio
            minZoom = zoom.minZoomRatio
            maxZoom = zoom.maxZoomRatio
        }
        camera?.cameraInfo?.cameraState?.observe(lifecycleOwner, stateObserver)
        camera?.cameraInfo?.zoomState?.observe(lifecycleOwner, zoomObserver)
        onDispose {
            camera?.cameraInfo?.cameraState?.removeObserver(stateObserver)
            camera?.cameraInfo?.zoomState?.removeObserver(zoomObserver)
        }
    }

    LaunchedEffect(boundCamera, cameraReady) {
        if (boundCamera != null && !cameraReady) {
            delay(12_000L)
            if (!cameraReady && cameraError == null) {
                cameraStarting = false
                cameraError = "A câmera demorou para abrir. Tente novamente ou use a câmera do aparelho."
            }
        }
    }

    LaunchedEffect(boundCamera, cameraReady, imageCapture, flashMode, captureMode, hasFlash) {
        val camera = boundCamera ?: return@LaunchedEffect
        if (!cameraReady || !hasFlash) return@LaunchedEffect
        try {
            imageCapture?.flashMode = flashMode
            // Video uses the torch; it does not have (or need) an ImageCapture use case.
            camera.cameraControl.enableTorch(
                captureMode == CaptureMode.VIDEO && flashMode == ImageCapture.FLASH_MODE_ON,
            ).awaitCameraResult()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            flashMode = ImageCapture.FLASH_MODE_OFF
            localMessage = "Não foi possível alterar a luz da câmera agora."
        }
    }

    LaunchedEffect(boundCamera, cameraReady, zoomTarget) {
        val camera = boundCamera ?: return@LaunchedEffect
        if (!cameraReady) return@LaunchedEffect
        val limits = camera.cameraInfo.zoomState.value ?: return@LaunchedEffect
        try {
            camera.cameraControl.setZoomRatio(zoomTarget.coerceIn(limits.minZoomRatio, limits.maxZoomRatio))
                .awaitCameraResult()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // CameraX can cancel an older zoom request while switching/rebinding cameras.
        }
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
            cancelPreparation?.invoke()
            photoOperation?.cancel()
            if (waitingForVideoUpload && !publishingPost) viewModel.cancelMediaUpload()
            runCatching { activeRecording?.stop() }
            runCatching { boundCamera?.cameraControl?.enableTorch(false) }
            activeRecording = null
        }
    }

    LaunchedEffect(state.uploadedVideoUrl, waitingForVideoUpload) {
        if (waitingForVideoUpload && !state.uploadedVideoUrl.isNullOrBlank()) {
            waitingForVideoUpload = false
            publishingPost = viewModel.publishVideo(description.trim(), selectedProduct, selectedCategoryId, madeForKids)
            if (!publishingPost) localMessage = "Confira a situação da sua conta para publicar."
        }
    }

    LaunchedEffect(state.isUploading, state.publishMessage, waitingForVideoUpload) {
        if (waitingForVideoUpload && !state.isUploading && state.uploadedVideoUrl == null && state.publishMessage != null) {
            waitingForVideoUpload = false
            localMessage = state.publishMessage
        }
    }

    LaunchedEffect(state.user?.id) { viewModel.resumeMediaPublication() }

    LaunchedEffect(state.mediaPublication) {
        if (state.mediaPublication?.status in listOf("pending", "rejected")) publishingPost = false
    }

    LaunchedEffect(state.publishMessage) {
        if (state.publishMessage == "Não foi possível criar a publicação.") publishingPost = false
        if (state.publishMessage == "Publicação criada.") {
            publishingPost = false
            photos.forEach { deleteOwnedDraftFile(Uri.parse(it.sourceUri)); deleteOwnedDraftFile(Uri.parse(it.frameUri)) }
            photos = emptyList()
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
            cameraReady = cameraReady,
            cameraStarting = cameraStarting,
            cameraError = cameraError,
            captureBusy = captureBusy,
            zoomRatio = zoomRatio,
            minZoom = minZoom,
            maxZoom = maxZoom,
            onZoomBy = { factor ->
                if (cameraReady && factor.isFinite() && factor > 0f) {
                    zoomTarget = (zoomTarget * factor).coerceIn(minZoom, maxZoom)
                }
            },
            onZoomTo = { zoomTarget = it.coerceIn(minZoom, maxZoom) },
            onRetryCamera = {
                if (!cameraGranted) permissions.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                else cameraRetry++
            },
            onCameraSettings = {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                }
            },
            onDeviceCamera = {
                if (externalCameraActive || isRecording || captureBusy) return@CaptureStage
                val photo = captureMode == CaptureMode.PHOTO
                val directory = File(context.cacheDir, "captures").apply { mkdirs() }
                val file = File(directory, if (photo) "afilishop_photo_${UUID.randomUUID()}.jpg" else "afilishop_record_${UUID.randomUUID()}.mp4")
                try {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    cameraSession?.close()
                    cameraSession = null
                    boundCamera = null
                    cameraReady = false
                    externalCapturePath = file.absolutePath
                    externalCameraActive = true
                    if (photo) devicePhoto.launch(uri) else deviceVideo.launch(uri)
                } catch (_: Exception) {
                    externalCapturePath = null
                    externalCameraActive = false
                    deleteOwnedDraftFile(Uri.fromFile(file))
                    localMessage = "Não foi possível abrir a câmera do aparelho. Você pode escolher um vídeo na Galeria."
                    cameraError = localMessage
                }
            },
            previewViewChanged = { previewView = it },
            captureMode = captureMode,
            onCaptureMode = { if (!isRecording && !captureBusy) captureMode = it },
            flashMode = flashMode,
            hasFlash = hasFlash,
            canSwitchCamera = canSwitchCamera,
            onFlashMode = {
                if (hasFlash && !captureBusy && (captureMode == CaptureMode.VIDEO || !isRecording)) {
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
                viewModel.removeDraftVideo()
                viewModel.removeDraftCover()
                selectedSound = it
                showSounds = false
            },
            onClose = {
                if (isRecording) stopRecording()
                else if (selectedUri != null) stage = PublishStage.PREVIEW
                else onBack()
            },
            onSwitchCamera = {
                if (!isRecording && !captureBusy && canSwitchCamera) {
                    runCatching { boundCamera?.cameraControl?.enableTorch(false) }
                    val currentLens = runCatching { boundCamera?.cameraInfo?.lensFacing }.getOrNull() ?: lensFacing
                    lensFacing = if (currentLens == CameraSelector.LENS_FACING_BACK) {
                        CameraSelector.LENS_FACING_FRONT
                    } else CameraSelector.LENS_FACING_BACK
                    cameraRetry++
                }
            },
            onGallery = {
                if (!isRecording && !captureBusy) {
                    val request = PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        .setOrderedSelection(true)
                        .build()
                    if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context)) galleryPicker.launch(request)
                    else singleGalleryPicker.launch(request)
                }
            },
            onCapture = {
                if (captureBusy) return@CaptureStage
                if (!cameraGranted) {
                    permissions.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                    return@CaptureStage
                }
                if (captureMode == CaptureMode.PHOTO) {
                    if (photos.size >= PhotoAlbum.MAX_PHOTOS) {
                        localMessage = "Você já selecionou ${PhotoAlbum.MAX_PHOTOS} fotos. Remova uma para acrescentar outra."
                        stage = PublishStage.PREVIEW
                        return@CaptureStage
                    }
                    val capture = imageCapture ?: return@CaptureStage
                    if (!cameraReady) return@CaptureStage
                    captureBusy = true
                    val file = File(context.cacheDir, "afilishop_photo_${System.currentTimeMillis()}.jpg")
                    try {
                        capture.flashMode = if (hasFlash) flashMode else ImageCapture.FLASH_MODE_OFF
                        previewView?.display?.rotation?.let { capture.targetRotation = it }
                        val output = ImageCapture.OutputFileOptions.Builder(file).build()
                        capture.takePicture(
                            output,
                            ContextCompat.getMainExecutor(context),
                            object : ImageCapture.OnImageSavedCallback {
                                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                    captureBusy = false
                                    useDraft(Uri.fromFile(file), "image/jpeg")
                                }

                                override fun onError(exception: ImageCaptureException) {
                                    captureBusy = false
                                    runCatching { file.delete() }
                                    localMessage = "Não foi possível tirar a foto. Tente novamente."
                                }
                            },
                        )
                    } catch (_: Exception) {
                        captureBusy = false
                        runCatching { file.delete() }
                        localMessage = "Não foi possível tirar a foto. Tente novamente."
                    }
                } else if (isRecording) {
                    stopRecording()
                } else {
                    val capture = videoCapture ?: return@CaptureStage
                    if (!cameraReady) return@CaptureStage
                    val file = File(context.cacheDir, "afilishop_record_${System.currentTimeMillis()}.mp4")
                    isRecording = true
                    try {
                        previewView?.display?.rotation?.let { capture.targetRotation = it }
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
                                    captureBusy = false
                                    if (!event.hasError()) {
                                        useDraft(Uri.fromFile(file), "video/mp4")
                                    } else {
                                        runCatching { file.delete() }
                                        localMessage = "A gravação não pôde ser concluída. Tente novamente."
                                    }
                                }
                            }
                        }
                    } catch (_: Exception) {
                        activeRecording = null
                        isRecording = false
                        captureBusy = false
                        runCatching { file.delete() }
                        localMessage = "Não foi possível iniciar a gravação. Tente novamente."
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
                photos = photos,
                message = localMessage,
                onCropPhoto = { editingPhotoId = it; cropError = null },
                onRemovePhoto = { id ->
                    viewModel.removeDraftVideo()
                    viewModel.removeDraftCover()
                    photos.firstOrNull { it.id == id }?.let {
                        deleteOwnedDraftFile(Uri.parse(it.sourceUri))
                        deleteOwnedDraftFile(Uri.parse(it.frameUri))
                    }
                    photos = photos.filterNot { it.id == id }
                    if (photos.isEmpty()) clearLocalDraft()
                    else selectedUri = Uri.parse(photos.first().frameUri)
                },
                onMovePhoto = { id, offset ->
                    val reordered = photos.movePhoto(id, offset)
                    if (reordered !== photos) {
                        viewModel.removeDraftVideo()
                        viewModel.removeDraftCover()
                        photos = reordered
                        selectedUri = Uri.parse(photos.first().frameUri)
                    }
                },
                onAddPhotos = {
                    val request = PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        .setMaxItems((PhotoAlbum.MAX_PHOTOS - photos.size).coerceAtLeast(2))
                        .setOrderedSelection(true)
                        .build()
                    if (PhotoAlbum.MAX_PHOTOS - photos.size == 1 ||
                        !ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context)) singleAddPhotoPicker.launch(request)
                    else addPhotoPicker.launch(request)
                },
                selectedSound = selectedSound,
                selectedProduct = selectedProduct,
                sounds = availableSounds,
                showSounds = showSounds,
                onToggleSounds = { showSounds = !showSounds },
                onSound = {
                    viewModel.removeDraftVideo()
                    viewModel.removeDraftCover()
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
                photos = photos,
                selectedSound = selectedSound,
                description = description,
                onDescription = { description = it.take(500) },
                categories = publishCategories,
                selectedCategoryId = resolvePublicationCategory(
                    description, publishCategories, selectedProduct?.categoryId, selectedCategoryId, selectedProduct != null,
                ),
                onCategory = { selectedCategoryId = it },
                madeForKids = madeForKids,
                onMadeForKids = { madeForKids = it },
                products = linkableProducts,
                selectedProduct = selectedProduct,
                onProduct = {
                    selectedCategoryId = null
                    selectedProduct = it
                    if (it == null) viewModel.clearSelectedProduct()
                },
                acceptedGuidelines = acceptedGuidelines,
                onAcceptedGuidelines = { acceptedGuidelines = it },
                message = localMessage ?: state.publishMessage,
                busy = processingMedia || state.isUploading || waitingForVideoUpload || publishingPost,
                uploadProgress = if (state.isUploading) state.uploadProgress else null,
                publishing = publishingPost,
                onBack = { stage = PublishStage.PREVIEW },
                onRemove = { clearLocalDraft() },
                onCancelUpload = {
                    if (publishingPost) return@DetailsStage
                    cancelPreparation?.invoke()
                    cancelPreparation = null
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
                    if (photos.isEmpty() && description.isBlank()) {
                        localMessage = "Escreva uma descrição para o vídeo antes de publicar."
                        return@DetailsStage
                    }
                    if (selectedProduct != null && resolvePublicationCategory(
                            description, publishCategories, selectedProduct?.categoryId, selectedCategoryId, true,
                        ).isNullOrBlank()) {
                        localMessage = "Escolha uma categoria para o produto."
                        return@DetailsStage
                    }
                    if (madeForKids == null) {
                        localMessage = "Informe se o conteúdo foi feito para crianças."
                        return@DetailsStage
                    }
                    if (!state.uploadedVideoUrl.isNullOrBlank()) {
                        localMessage = null
                        publishingPost = viewModel.publishVideo(description.trim(), selectedProduct, selectedCategoryId, madeForKids)
                        if (!publishingPost) localMessage = "Confira a situação da sua conta para publicar."
                        return@DetailsStage
                    }
                    processingMedia = true
                    val photoFrames = photos.map { Uri.parse(it.frameUri) }
                    localMessage = when {
                        selectedMimeType.startsWith("image/") -> "Preparando ${photos.size} foto(s)…"
                        selectedSound != null -> "Preparando vídeo com o som escolhido…"
                        else -> "Preparando publicação…"
                    }

                    cancelPreparation = PublishMediaComposer.prepare(
                        context = context,
                        sourceUri = uri,
                        sourceMimeType = selectedMimeType,
                        reusedAudioVideoUrl = selectedSound?.videoUrl,
                        photoUris = photoFrames,
                    ) { result ->
                        result.onSuccess { finalUri ->
                            processingMedia = false
                            val uploadError = prepareVideoUpload(
                                resolver = context.contentResolver,
                                uri = finalUri,
                                userId = userId,
                                viewModel = viewModel,
                                photoFrames = photoFrames,
                                moderationText = description,
                            )
                            if (uploadError == null) {
                                waitingForVideoUpload = true
                                localMessage = if (photoFrames.isNotEmpty()) null else "Estamos recebendo seu vídeo…"
                            } else {
                                deleteOwnedDraftFile(finalUri)
                                localMessage = uploadError
                            }
                        }.onFailure {
                            processingMedia = false
                            localMessage = if (it is IllegalArgumentException &&
                                it.message?.let { msg -> msg.contains("40 MB") || msg.startsWith("Não foi possível preservar a qualidade HD") ||
                                    msg.startsWith("Não foi possível identificar a resolução") } == true) it.message
                            else "Não foi possível preparar esta mídia. Tente outro vídeo, foto ou som."
                        }
                    }
                },
            )
        }
    }

    photos.firstOrNull { it.id == editingPhotoId }?.let { photo ->
        PhotoCropEditor(
            photo = photo,
            busy = processingPhotos,
            error = cropError,
            onDismiss = { if (!processingPhotos) editingPhotoId = null },
            onConfirm = { crop ->
                processingPhotos = true
                cropError = null
                photoOperation = scope.launch {
                    try {
                        val updated = PhotoProcessor.prepare(context, Uri.parse(photo.sourceUri), crop, photo.id)
                        viewModel.removeDraftVideo()
                        viewModel.removeDraftCover()
                        photos = photos.map { if (it.id == photo.id) updated else it }
                        selectedUri = Uri.parse(photos.first().frameUri)
                        deleteOwnedDraftFile(Uri.parse(photo.frameUri))
                        editingPhotoId = null
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        cropError = "Não foi possível aplicar o recorte. Tente novamente."
                    } finally {
                        processingPhotos = false
                        photoOperation = null
                    }
                }
            },
        )
    }
    if (processingPhotos && editingPhotoId == null) {
        Dialog(onDismissRequest = { photoOperation?.cancel() }) {
            Surface(shape = RoundedCornerShape(20.dp), color = PublishSurface) {
                Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = PublishOrange)
                    Text(photoPreparationLabel, color = Color.White, modifier = Modifier.padding(top = 16.dp))
                    TextButton(onClick = { photoOperation?.cancel() }) { Text("Cancelar") }
                }
            }
        }
    }
}

@Composable
private fun CaptureStage(
    padding: PaddingValues,
    cameraGranted: Boolean,
    cameraReady: Boolean,
    cameraStarting: Boolean,
    cameraError: String?,
    captureBusy: Boolean,
    zoomRatio: Float,
    minZoom: Float,
    maxZoom: Float,
    onZoomBy: (Float) -> Unit,
    onZoomTo: (Float) -> Unit,
    onRetryCamera: () -> Unit,
    onCameraSettings: () -> Unit,
    onDeviceCamera: () -> Unit,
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
    val zoomGesture = rememberTransformableState { zoom, _, _ -> onZoomBy(zoom) }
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

            Box(
                Modifier.fillMaxSize().transformable(
                    state = zoomGesture,
                    canPan = { false },
                    enabled = cameraReady && !captureBusy,
                ),
            )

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
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        .clickable(enabled = !isRecording, onClick = onToggleSounds),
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
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onFlashMode,
                        enabled = cameraReady && hasFlash && !captureBusy && (captureMode == CaptureMode.VIDEO || !isRecording),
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
                    IconButton(onClick = onSwitchCamera, enabled = canSwitchCamera && !isRecording && !captureBusy) {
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
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = if (selectedProduct == null) 58.dp else 102.dp)
                        .background(Color(0xFFD91C3F), RoundedCornerShape(50))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }

            if (cameraStarting || cameraError != null || localMessage != null || !cameraGranted) {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 24.dp)
                        .background(Color.Black.copy(alpha = 0.78f), RoundedCornerShape(14.dp)).padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (cameraStarting) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
                        Text("Abrindo câmera…", color = Color.White)
                    } else {
                        Text(
                            if (!cameraGranted) "Permita o acesso à câmera para gravar ou tirar uma foto."
                            else cameraError ?: localMessage.orEmpty(),
                            color = Color.White,
                        )
                    }
                    if (!cameraGranted) {
                        Button(onClick = onRetryCamera) { Text("Permitir câmera") }
                        TextButton(onClick = onCameraSettings) { Text("Configurações do aparelho", color = Color.White) }
                    } else if (cameraError != null && !isRecording && !captureBusy) {
                        Button(onClick = onRetryCamera) { Text("Tentar novamente") }
                        OutlinedButton(onClick = onDeviceCamera) { Text("Usar câmera do aparelho", color = Color.White) }
                    }
                }
            }

            if (showSounds && sounds.isNotEmpty() && !isRecording) {
                SoundPicker(
                    sounds = sounds,
                    selected = selectedSound,
                    onSound = onSound,
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .padding(bottom = if (cameraReady && maxZoom > minZoom) 216.dp else 166.dp),
                )
            }

            Column(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (cameraReady && maxZoom > minZoom) {
                    CameraZoomSelector(
                        ratio = zoomRatio,
                        minZoom = minZoom,
                        maxZoom = maxZoom,
                        enabled = !captureBusy,
                        onZoomTo = onZoomTo,
                        modifier = Modifier.padding(bottom = 14.dp),
                    )
                }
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
                            .background(Color.Black.copy(alpha = .5f))
                            .border(2.dp, if (isRecording) Color.White else PublishOrange, CircleShape)
                            .clickable(enabled = !captureBusy && (!cameraGranted || cameraReady || isRecording), onClick = onCapture),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (captureMode == CaptureMode.PHOTO) {
                            Box(Modifier.size(70.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                                Icon(AfiliCreateIcon, null, Modifier.size(34.dp), tint = Color(0xFF24160C))
                            }
                        } else {
                            Box(
                                Modifier
                                    .size(if (isRecording) 34.dp else 68.dp)
                                    .clip(if (isRecording) RoundedCornerShape(10.dp) else CircleShape)
                                    .background(if (isRecording) Color(0xFFFF453A) else PublishOrange),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (!isRecording) Icon(AfiliCreateIcon, null, Modifier.size(34.dp), tint = Color(0xFF24160C))
                            }
                        }
                    }
                    Spacer(Modifier.size(52.dp))
                }

                Row(
                    modifier = Modifier.padding(top = 13.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    ModeText("Foto", captureMode == CaptureMode.PHOTO && !isRecording) {
                        if (!isRecording && !captureBusy) onCaptureMode(CaptureMode.PHOTO)
                    }
                    ModeText("Vídeo", captureMode == CaptureMode.VIDEO) {
                        if (!isRecording && !captureBusy) onCaptureMode(CaptureMode.VIDEO)
                    }
                    ModeText("Galeria", false) {
                        if (!isRecording && !captureBusy) onGallery()
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraZoomSelector(
    ratio: Float,
    minZoom: Float,
    maxZoom: Float,
    enabled: Boolean,
    onZoomTo: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val stops = remember(minZoom, maxZoom) { cameraZoomStops(minZoom, maxZoom) }
    val selectedStop = selectedCameraZoomStop(stops, ratio)
    Surface(
        modifier = modifier,
        color = Color(0xFF16181D).copy(alpha = 0.88f),
        shape = RoundedCornerShape(50),
    ) {
        Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            stops.forEach { stop ->
                val active = stop == selectedStop
                // Reflect the observed hardware value, including intermediate pinch zoom.
                val label = cameraZoomLabel(if (active) ratio else stop)
                Box(
                    modifier = Modifier.size(48.dp)
                        .clip(CircleShape)
                        .semantics {
                            selected = active
                            contentDescription = "Zoom $label"
                        }
                        .clickable(enabled = enabled, role = Role.Button) { onZoomTo(stop) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier.size(36.dp)
                            .then(if (active) Modifier.border(1.5.dp, PublishOrange, CircleShape) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            color = if (active) PublishOrange else Color.White.copy(alpha = 0.9f),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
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
        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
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
                "Seus sons e áudios salvos",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(sounds, key = { it.audioKey() }) { sound ->
                    val chosen = selected?.audioKey() == sound.audioKey()
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (chosen) PublishOrange else PublishSurface,
                        modifier = Modifier.clickable { onSound(sound) },
                    ) {
                        Column(Modifier.padding(10.dp).size(width = 128.dp, height = 52.dp)) {
                            Text(
                                sound.audioOwner(),
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                sound.audioTitle(),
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
    photos: List<PhotoDraft>,
    message: String?,
    onCropPhoto: (String) -> Unit,
    onRemovePhoto: (String) -> Unit,
    onMovePhoto: (String, Int) -> Unit,
    onAddPhotos: () -> Unit,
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
            if (photos.isNotEmpty()) {
                PhotoDraftPreview(photos, editable = true, onCrop = onCropPhoto, onRemove = onRemovePhoto, onMove = onMovePhoto, onAdd = onAddPhotos)
                selectedSound?.let { DraftSoundPlayer(it.videoUrl) }
            } else DraftMediaPreview(uri, mimeType, selectedSound)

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
                    Icon(Icons.Default.DeleteOutline, "Descartar publicação", tint = Color.White)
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
                Text("Avançar", fontWeight = FontWeight.Bold)
            }
            message?.let {
                Text(it, color = Color.White, modifier = Modifier.align(Alignment.Center)
                    .background(Color.Black.copy(alpha = 0.8f)).padding(16.dp))
            }
        }
    }
}

@Composable
private fun DraftMediaPreview(uri: Uri, mimeType: String, selectedSound: SocialVideo?, photos: List<PhotoDraft> = emptyList()) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (photos.isNotEmpty()) {
            PhotoDraftPreview(photos)
        } else if (mimeType.startsWith("image/")) {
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
    photos: List<PhotoDraft>,
    selectedSound: SocialVideo?,
    description: String,
    onDescription: (String) -> Unit,
    categories: List<Category>,
    selectedCategoryId: String?,
    onCategory: (String) -> Unit,
    madeForKids: Boolean?,
    onMadeForKids: (Boolean) -> Unit,
    products: List<Product>,
    selectedProduct: Product?,
    onProduct: (Product?) -> Unit,
    acceptedGuidelines: Boolean,
    onAcceptedGuidelines: (Boolean) -> Unit,
    message: String?,
    busy: Boolean,
    uploadProgress: Int?,
    publishing: Boolean,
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = onBack, enabled = !busy) { Icon(Icons.Default.ArrowBack, "Voltar", tint = Color.White) }
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AfiliCreateBadge(Modifier.size(40.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Estúdio AfiliShop", style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold, color = Color.White)
                        Text("Nova publicação", style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFC0C5CE))
                    }
                }
                IconButton(onClick = onRemove, enabled = !busy) {
                    Icon(Icons.Default.DeleteOutline, if (photos.isNotEmpty()) "Descartar fotos" else "Remover vídeo", tint = Color.White)
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth().height(210.dp),
                shape = RoundedCornerShape(20.dp),
            ) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    DraftMediaPreview(uri, mimeType, selectedSound, photos)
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

            if (selectedProduct != null) {
                Text(
                    "Categoria *",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                )
                if (categories.isEmpty()) {
                    Text(
                        "Categorias indisponíveis no momento.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(categories, key = { it.id }) { category ->
                            val selected = selectedCategoryId == category.id
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) PublishOrange else PublishSurface,
                                modifier = Modifier.clickable(enabled = !busy && selectedProduct.categoryId.isNullOrBlank()) { onCategory(category.id) },
                            ) {
                                Text(
                                    category.name,
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                                    color = Color.White,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }

                if (!selectedProduct.categoryId.isNullOrBlank()) {
                    Text("Categoria definida pelo produto.", color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall)
                }
            }

            OutlinedTextField(
                value = description,
                onValueChange = onDescription,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(if (photos.isEmpty()) "Descrição do vídeo (obrigatória)" else "Descrição (opcional)") },
                placeholder = { Text("Conte algo sobre esta publicação…") },
                supportingText = {
                    Text(if (photos.isEmpty() && description.isBlank())
                        "Escreva uma descrição sobre o conteúdo para publicar. • ${description.length}/500"
                    else "A descrição ajuda sua publicação a chegar a pessoas interessadas • ${description.length}/500")
                },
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
                                fontWeight = FontWeight.Bold,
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
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Este vídeo foi feito para crianças? *", color = Color.White, fontWeight = FontWeight.Bold)
                listOf(true to "Sim, foi feito para crianças", false to "Não, não foi feito para crianças").forEach { (value, label) ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable(enabled = !busy) { onMadeForKids(value) }) {
                        androidx.compose.material3.RadioButton(selected = madeForKids == value, onClick = { onMadeForKids(value) }, enabled = !busy)
                        Text(label, color = Color.White)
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
            uploadProgress?.let { progress ->
                val safeProgress = progress.coerceIn(0, 100)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Estamos recebendo seu vídeo", fontWeight = FontWeight.Bold)
                        Text(
                            "$safeProgress%",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { safeProgress / 100f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))

            if (busy && !publishing) {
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
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                enabled = acceptedGuidelines && madeForKids != null && !busy &&
                    (photos.isNotEmpty() || description.isNotBlank()) &&
                    (selectedProduct == null || !selectedCategoryId.isNullOrBlank()),
                shape = AfiliCreateShape,
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = PublishOrange, contentColor = Color(0xFF24160C)),
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = Color.White,
                    )
                } else {
                    Icon(AfiliCreateIcon, null, Modifier.size(26.dp))
                }
                Text(
                    when {
                        publishing -> "Publicando…"
                        uploadProgress != null -> "Enviando ${uploadProgress.coerceIn(0, 100)}%"
                        busy -> "Preparando…"
                        else -> "Publicar agora"
                    },
                    modifier = Modifier.padding(start = 8.dp),
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

private val COMMON_VIDEO_EXTENSIONS = setOf(
    "mp4", "m4v", "mov", "webm", "mkv", "3gp", "3g2", "ts", "mts", "m2ts",
)

private fun resolvePickedMediaType(resolver: ContentResolver, uri: Uri): String {
    val reported = runCatching { resolver.getType(uri) }.getOrNull().orEmpty().lowercase()
    if (reported.startsWith("video/") || reported.startsWith("image/")) return reported

    val displayName = runCatching { resolver.query(
        uri,
        arrayOf(OpenableColumns.DISPLAY_NAME),
        null,
        null,
        null,
    )?.use { cursor ->
        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
    } }.getOrNull().orEmpty()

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
    if (extension in setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "avif", "bmp", "gif")) {
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
            ?.takeIf { it.startsWith("image/") } ?: "image/jpeg"
    }

    return reported
}

private fun videoSize(resolver: ContentResolver, uri: Uri): Long? {
    if (uri.scheme == "file") {
        return uri.path?.let(::File)?.length()?.takeIf { it >= 0 }
    }
    val queried = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (index >= 0 && cursor.moveToFirst()) cursor.getLong(index).takeIf { it >= 0 } else null
        }
    }.getOrNull()
    if (queried != null) return queried
    return runCatching {
        resolver.openAssetFileDescriptor(uri, "r")?.use { descriptor ->
            descriptor.length.takeIf { it >= 0 }
        }
    }.getOrNull()
}

private fun validateSourceVideo(resolver: ContentResolver, uri: Uri): String? {
    val size = videoSize(resolver, uri)
    if (size != null && size > MAX_SOURCE_VIDEO_BYTES) {
        return "Escolha um vídeo de até 500 MB. O AfiliShop vai otimizar antes do envio."
    }
    return null
}

private fun validateUploadVideo(resolver: ContentResolver, uri: Uri): String? {
    val size = videoSize(resolver, uri)
    if (size != null && size > MAX_UPLOAD_VIDEO_BYTES) {
        return "Não foi possível reduzir este vídeo abaixo de 40 MB. Tente um vídeo mais curto."
    }
    return null
}

private fun prepareVideoUpload(
    resolver: ContentResolver,
    uri: Uri,
    userId: String,
    viewModel: AfiliShopViewModel,
    photoFrames: List<Uri> = emptyList(),
    moderationText: String = "",
): String? {
    val validation = validateUploadVideo(resolver, uri)
    if (validation != null) return validation
    if (userId != viewModel.uiState.value.user?.id) return "Entre novamente para publicar."

    // PublishMediaComposer always produces a compatibility MP4 (H.264/AAC).
    val contentType = "video/mp4"
    val extension = MimeTypeMap.getSingleton()
        .getExtensionFromMimeType(contentType)
        ?.takeIf { it.matches(Regex("[a-z0-9]{2,5}")) }
        ?: "mp4"
    val path = "$userId/posts/${UUID.randomUUID()}.$extension"
    if (photoFrames.isNotEmpty()) viewModel.uploadPhotoAlbum(photoFrames, uri, moderationText)
    else viewModel.uploadMedia("videos", path, uri, contentType, "video", moderationText)
    return null
}

private fun formatRecordingTime(seconds: Int): String {
    val minutes = seconds / 60
    val remaining = seconds % 60
    return String.format("%02d:%02d", minutes, remaining)
}


