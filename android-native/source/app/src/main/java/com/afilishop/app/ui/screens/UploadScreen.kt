package com.afilishop.app.ui.screens

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.VideoCameraBack
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.afilishop.app.model.Product
import com.afilishop.app.ui.AfiliShopViewModel
import java.io.File
import java.text.NumberFormat
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.delay

private const val MAX_VIDEO_BYTES = 500L * 1024L * 1024L
private const val MAX_IMAGE_BYTES = 25L * 1024L * 1024L
private val AfiliOrange = Color(0xFFFF6A00)

private enum class CaptureKind { VIDEO, PHOTO }

/**
 * Solicita ao aplicativo de câmera a melhor qualidade disponível no aparelho.
 * O Android define EXTRA_VIDEO_QUALITY=1 como alta qualidade; EXTRA_OUTPUT e
 * ClipData garantem que o arquivo completo, e não uma miniatura, seja gravado.
 */
private class CaptureHighQualityVideo : ActivityResultContract<Uri, Boolean>() {
    override fun createIntent(context: Context, input: Uri): Intent =
        Intent(MediaStore.ACTION_VIDEO_CAPTURE).apply {
            putExtra(MediaStore.EXTRA_OUTPUT, input)
            putExtra(MediaStore.EXTRA_VIDEO_QUALITY, 1)
            putExtra(MediaStore.EXTRA_SIZE_LIMIT, MAX_VIDEO_BYTES)
            clipData = ClipData.newRawUri("AfiliShop vídeo", input)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }

    override fun parseResult(resultCode: Int, intent: Intent?): Boolean =
        resultCode == Activity.RESULT_OK
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UploadScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onBack: () -> Unit,
    onPublished: (String) -> Unit,
    onTerms: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var selectedMode by remember { mutableStateOf(CaptureKind.VIDEO) }
    var description by remember { mutableStateOf("") }
    var localMessage by remember { mutableStateOf<String?>(null) }
    var pendingCapture by remember { mutableStateOf<CaptureKind?>(null) }
    var pendingVideoUri by remember { mutableStateOf<Uri?>(null) }
    var pendingPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var acceptedGuidelines by remember { mutableStateOf(false) }
    var publishRequested by remember { mutableStateOf(false) }
    var selectedProductId by remember { mutableStateOf<String?>(null) }
    var showProductPicker by remember { mutableStateOf(false) }
    val selectedProduct = state.composerProducts.firstOrNull { it.id == selectedProductId }

    fun upload(uri: Uri, mediaType: String) {
        localMessage = prepareUpload(
            resolver = context.contentResolver,
            uri = uri,
            mediaType = mediaType,
            userId = state.user?.id,
            viewModel = viewModel,
        )
    }

    val galleryVideo = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        uri?.let {
            localMessage = null
            upload(it, "video")
        }
    }
    val galleryImage = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        uri?.let {
            localMessage = null
            upload(it, "image")
            selectedMode = CaptureKind.VIDEO
        }
    }
    val recordVideo = rememberLauncherForActivityResult(
        CaptureHighQualityVideo(),
    ) { recorded ->
        val uri = pendingVideoUri
        pendingVideoUri = null
        if (recorded && uri != null) {
            localMessage = null
            upload(uri, "video")
        } else {
            localMessage = "Gravação cancelada. Nenhum vídeo foi alterado."
        }
    }
    val takePhoto = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture(),
    ) { captured ->
        val uri = pendingPhotoUri
        pendingPhotoUri = null
        if (captured && uri != null) {
            localMessage = null
            upload(uri, "image")
            selectedMode = CaptureKind.VIDEO
        } else {
            localMessage = "Foto cancelada. Nenhuma capa foi alterada."
        }
    }

    fun openCamera(kind: CaptureKind) {
        localMessage = null
        runCatching {
            when (kind) {
                CaptureKind.VIDEO -> {
                    val uri = createCaptureUri(context, "video", "mp4")
                    pendingVideoUri = uri
                    recordVideo.launch(uri)
                }
                CaptureKind.PHOTO -> {
                    val uri = createCaptureUri(context, "photo", "jpg")
                    pendingPhotoUri = uri
                    takePhoto.launch(uri)
                }
            }
        }.onFailure {
            pendingVideoUri = null
            pendingPhotoUri = null
            localMessage = "Não foi possível abrir a câmera deste aparelho."
        }
    }

    val cameraPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { permissions ->
        val kind = pendingCapture
        pendingCapture = null
        val cameraGranted = permissions[Manifest.permission.CAMERA] == true
        val audioGranted = kind != CaptureKind.VIDEO ||
            permissions[Manifest.permission.RECORD_AUDIO] == true
        if (cameraGranted && audioGranted && kind != null) {
            openCamera(kind)
        } else {
            localMessage = if (kind == CaptureKind.VIDEO && !audioGranted) {
                "Permita câmera e microfone para gravar com som."
            } else {
                "Permita o acesso à câmera para continuar."
            }
        }
    }

    fun requestCamera(kind: CaptureKind) {
        val cameraGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED
        val audioGranted = kind != CaptureKind.VIDEO || ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED

        if (cameraGranted && audioGranted) {
            openCamera(kind)
        } else {
            pendingCapture = kind
            cameraPermission.launch(
                if (kind == CaptureKind.VIDEO) {
                    arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                } else {
                    arrayOf(Manifest.permission.CAMERA)
                },
            )
        }
    }

    fun openGallery(kind: CaptureKind) {
        localMessage = null
        runCatching {
            if (kind == CaptureKind.VIDEO) {
                galleryVideo.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly),
                )
            } else {
                galleryImage.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
            }
        }.onFailure {
            localMessage = "Não foi possível abrir a galeria deste aparelho."
        }
    }

    LaunchedEffect(state.user?.id) {
        // Uma confirmação antiga não pode expulsar o usuário ao reabrir Postar.
        viewModel.clearPublishMessage()
        if (state.user != null) viewModel.prepareVideoComposer()
    }

    LaunchedEffect(state.videoDraftSavedAt) {
        if (state.videoDraftSavedAt != null) {
            description = state.videoDraftDescription
            selectedProductId = state.videoDraftProductId
        }
    }

    LaunchedEffect(state.publishMessage, state.isUploading, publishRequested) {
        if (!publishRequested || state.isUploading) return@LaunchedEffect
        when (state.publishMessage) {
            "Publicação criada." -> {
                publishRequested = false
                delay(650)
                state.lastPublishedVideoId?.let(onPublished)
            }
            null -> Unit
            else -> publishRequested = false
        }
    }

    val videoReady = !state.uploadedVideoUrl.isNullOrBlank()
    val coverReady = !state.uploadedImageUrl.isNullOrBlank()
    val bottomPadding = padding.calculateBottomPadding()

    if (showProductPicker) {
        ProductPickerDialog(
            products = state.composerProducts,
            selectedProductId = selectedProductId,
            onDismiss = { showProductPicker = false },
            onSelect = { product ->
                selectedProductId = product?.id
                showProductPicker = false
            },
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(bottom = bottomPadding),
    ) {
        if (!videoReady) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFF181818), Color.Black),
                        ),
                    ),
            ) {
                if (coverReady) {
                    AsyncImage(
                        model = state.uploadedImageUrl,
                        contentDescription = "Capa selecionada",
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = 176.dp),
                        contentScale = ContentScale.Crop,
                        alpha = 0.50f,
                    )
                    Box(
                        Modifier
                            .fillMaxSize()
                            .padding(bottom = 176.dp)
                            .background(Color.Black.copy(alpha = 0.32f)),
                    )
                }

                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(start = 8.dp, top = 6.dp)
                        .size(48.dp),
                ) {
                    Icon(Icons.Default.Close, "Fechar", tint = Color.White, modifier = Modifier.size(30.dp))
                }

                Text(
                    "Criar",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 19.dp),
                )

                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(bottom = 96.dp, start = 34.dp, end = 34.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        if (selectedMode == CaptureKind.VIDEO) {
                            Icons.Default.VideoCameraBack
                        } else {
                            Icons.Default.PhotoCamera
                        },
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.size(48.dp),
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        if (selectedMode == CaptureKind.VIDEO) {
                            "Grave agora ou escolha um vídeo"
                        } else {
                            "Tire uma foto para usar como capa"
                        },
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (coverReady) {
                            "Capa pronta. Agora adicione o vídeo."
                        } else {
                            "720p e 1080p em qualidade original • até 500 MB"
                        },
                        color = Color.White.copy(alpha = 0.68f),
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                    )
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (state.isUploading) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 14.dp),
                            color = AfiliOrange,
                            trackColor = Color.White.copy(alpha = 0.18f),
                        )
                        TextButton(
                            onClick = {
                                localMessage = null
                                viewModel.cancelMediaUpload()
                            },
                        ) {
                            Text("Cancelar envio", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }

                    val statusMessage = localMessage ?: state.publishMessage
                    if (!statusMessage.isNullOrBlank()) {
                        Text(
                            statusMessage,
                            color = Color.White,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(bottom = 10.dp),
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CaptureModeTab(
                            label = "VÍDEO",
                            selected = selectedMode == CaptureKind.VIDEO,
                            enabled = !state.isUploading,
                        ) { selectedMode = CaptureKind.VIDEO }
                        CaptureModeTab(
                            label = "FOTO",
                            selected = selectedMode == CaptureKind.PHOTO,
                            enabled = !state.isUploading,
                        ) { selectedMode = CaptureKind.PHOTO }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GalleryShortcut(
                            kind = selectedMode,
                            enabled = !state.isUploading,
                            onClick = { openGallery(selectedMode) },
                        )
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center,
                        ) {
                            CaptureShutter(
                                kind = selectedMode,
                                enabled = !state.isUploading,
                                onClick = { requestCamera(selectedMode) },
                            )
                        }
                        Spacer(Modifier.width(68.dp))
                    }
                }

                if (state.isUploading) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(70.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.72f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = AfiliOrange)
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.size(46.dp)) {
                        Icon(Icons.Default.ArrowBack, "Voltar", tint = Color.White)
                    }
                    Text(
                        "Nova publicação",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = {
                            if (viewModel.saveVideoDraft(description, selectedProductId)) {
                                onBack()
                            } else {
                                localMessage = "Não foi possível salvar o rascunho."
                            }
                        },
                        enabled = !state.isUploading,
                    ) {
                        Text("Rascunho", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    IconButton(
                        onClick = {
                            acceptedGuidelines = false
                            description = ""
                            selectedProductId = null
                            localMessage = null
                            viewModel.removeDraftVideo()
                        },
                        enabled = !state.isUploading,
                    ) {
                        Icon(Icons.Default.DeleteOutline, "Remover vídeo", tint = AfiliOrange)
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(9f / 12f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF151515)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (coverReady) {
                        AsyncImage(
                            model = state.uploadedImageUrl,
                            contentDescription = "Prévia da publicação",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Default.VideoCameraBack,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(46.dp),
                            )
                            Spacer(Modifier.height(9.dp))
                            Text(
                                "Vídeo pronto",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.70f))
                            .padding(horizontal = 11.dp, vertical = 7.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                "Vídeo carregado",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 5.dp),
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it.take(500) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Legenda e hashtags") },
                    placeholder = { Text("Conte o que está acontecendo…") },
                    supportingText = {
                        Text(
                            "${description.length}/500",
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.End,
                        )
                    },
                    maxLines = 4,
                    shape = RoundedCornerShape(16.dp),
                    enabled = !state.isUploading,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = AfiliOrange,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.30f),
                        focusedLabelColor = AfiliOrange,
                        unfocusedLabelColor = Color.White.copy(alpha = 0.72f),
                        focusedPlaceholderColor = Color.White.copy(alpha = 0.42f),
                        unfocusedPlaceholderColor = Color.White.copy(alpha = 0.42f),
                        cursorColor = AfiliOrange,
                        focusedSupportingTextColor = Color.White.copy(alpha = 0.56f),
                        unfocusedSupportingTextColor = Color.White.copy(alpha = 0.56f),
                    ),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (coverReady) {
                        AsyncImage(
                            model = state.uploadedImageUrl,
                            contentDescription = "Capa",
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp)),
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = 0.10f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Default.Image, null, tint = Color.White)
                        }
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 10.dp),
                    ) {
                        Text("Capa", color = Color.White, fontWeight = FontWeight.Bold)
                        Text(
                            if (coverReady) "Capa adicionada" else "Opcional",
                            color = Color.White.copy(alpha = 0.60f),
                            fontSize = 12.sp,
                        )
                    }
                    if (coverReady) {
                        IconButton(
                            onClick = {
                                localMessage = null
                                viewModel.removeDraftCover()
                            },
                            enabled = !state.isUploading,
                        ) {
                            Icon(Icons.Default.DeleteOutline, "Remover capa", tint = Color.White)
                        }
                    }
                    TextButton(
                        onClick = {
                            selectedMode = CaptureKind.PHOTO
                            openGallery(CaptureKind.PHOTO)
                        },
                        enabled = !state.isUploading,
                    ) {
                        Text(if (coverReady) "Trocar" else "Adicionar", color = AfiliOrange)
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable(
                            enabled = !state.isUploading && state.composerProducts.isNotEmpty(),
                            onClick = { showProductPicker = true },
                        )
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFFFF2E8)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!selectedProduct?.imageUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = selectedProduct?.imageUrl,
                                contentDescription = selectedProduct?.title,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                            )
                        } else {
                            Icon(Icons.Default.ShoppingBag, null, tint = AfiliOrange)
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f).padding(start = 10.dp),
                    ) {
                        Text(
                            selectedProduct?.title ?: "Vincular produto",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        Text(
                            when {
                                selectedProduct != null -> "O card aparecerá no vídeo"
                                state.composerProducts.isEmpty() -> "Nenhum produto seu disponível"
                                else -> "Escolha um produto VIP seu"
                            },
                            color = Color.White.copy(alpha = 0.60f),
                            fontSize = 12.sp,
                        )
                    }
                    if (selectedProduct != null) {
                        IconButton(
                            onClick = { selectedProductId = null },
                            enabled = !state.isUploading,
                        ) {
                            Icon(Icons.Default.Close, "Desvincular produto", tint = Color.White)
                        }
                    } else if (state.composerProducts.isNotEmpty()) {
                        Text("Escolher", color = AfiliOrange, fontWeight = FontWeight.Bold)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = acceptedGuidelines,
                        onCheckedChange = { acceptedGuidelines = it },
                        enabled = !state.isUploading,
                        colors = CheckboxDefaults.colors(
                            checkedColor = AfiliOrange,
                            uncheckedColor = Color.White.copy(alpha = 0.62f),
                            checkmarkColor = Color.White,
                        ),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Posso publicar este conteúdo.",
                            color = Color.White,
                            fontSize = 14.sp,
                        )
                        TextButton(onClick = onTerms, contentPadding = PaddingValues(0.dp)) {
                            Text("Regras da comunidade", color = AfiliOrange, fontSize = 13.sp)
                        }
                    }
                }

                (localMessage ?: state.publishMessage)?.let { message ->
                    Text(
                        message,
                        color = if (message == "Publicação criada.") Color(0xFF4ADE80) else Color.White,
                        fontSize = 13.sp,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                    )
                }

                if (state.isUploading) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = AfiliOrange,
                        trackColor = Color.White.copy(alpha = 0.18f),
                    )
                }

                Button(
                    onClick = {
                        viewModel.clearPublishMessage()
                        publishRequested = true
                        viewModel.publishVideo(description, selectedProduct)
                    },
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape = RoundedCornerShape(16.dp),
                    enabled = acceptedGuidelines && !state.isUploading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AfiliOrange,
                        contentColor = Color.White,
                        disabledContainerColor = AfiliOrange.copy(alpha = 0.38f),
                        disabledContentColor = Color.White.copy(alpha = 0.62f),
                    ),
                ) {
                    if (state.isUploading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = Color.White,
                            strokeWidth = 2.5.dp,
                        )
                    } else {
                        Text("PUBLICAR", fontWeight = FontWeight.Black, fontSize = 15.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ProductPickerDialog(
    products: List<Product>,
    selectedProductId: String?,
    onDismiss: () -> Unit,
    onSelect: (Product?) -> Unit,
) {
    val formatter = remember { NumberFormat.getCurrencyInstance(Locale("pt", "BR")) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth().heightIn(max = 620.dp),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF171717),
        ) {
            Column(Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Produto do vídeo",
                            color = Color.White,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Black,
                        )
                        Text(
                            "Selecione um produto seu para exibir o card animado.",
                            color = Color.White.copy(alpha = 0.62f),
                            fontSize = 13.sp,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, "Fechar", tint = Color.White)
                    }
                }

                if (products.isEmpty()) {
                    Text(
                        "Você ainda não tem produtos disponíveis para vincular.",
                        color = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.padding(vertical = 28.dp),
                        textAlign = TextAlign.Center,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (selectedProductId == null) {
                                            AfiliOrange.copy(alpha = 0.18f)
                                        } else {
                                            Color.White.copy(alpha = 0.06f)
                                        },
                                    )
                                    .clickable { onSelect(null) }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Default.Close, null, tint = Color.White)
                                Text(
                                    "Publicar sem produto",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(start = 12.dp),
                                )
                            }
                        }
                        items(products, key = Product::id) { product ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (product.id == selectedProductId) {
                                            AfiliOrange.copy(alpha = 0.18f)
                                        } else {
                                            Color.White.copy(alpha = 0.06f)
                                        },
                                    )
                                    .clickable { onSelect(product) }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(11.dp))
                                        .background(Color(0xFFFFF2E8)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (!product.imageUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = product.imageUrl,
                                            contentDescription = product.title,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop,
                                        )
                                    } else {
                                        Icon(Icons.Default.ShoppingBag, null, tint = AfiliOrange)
                                    }
                                }
                                Column(Modifier.weight(1f).padding(horizontal = 11.dp)) {
                                    Text(
                                        product.title,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                    )
                                    product.price?.takeIf { it > 0 }?.let { price ->
                                        Text(
                                            formatter.format(price),
                                            color = AfiliOrange,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 13.sp,
                                        )
                                    }
                                }
                                if (product.id == selectedProductId) {
                                    Icon(Icons.Default.Check, "Selecionado", tint = AfiliOrange)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CaptureModeTab(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Text(
        label,
        color = if (selected) Color.Black else Color.White.copy(alpha = 0.72f),
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) Color.White else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 17.dp, vertical = 8.dp),
    )
}

@Composable
private fun CaptureShutter(
    kind: CaptureKind,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(86.dp)
            .clip(CircleShape)
            .border(4.dp, Color.White, CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(
                    if (kind == CaptureKind.VIDEO) AfiliOrange else Color.White,
                ),
        )
    }
}

@Composable
private fun GalleryShortcut(
    kind: CaptureKind,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(68.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (kind == CaptureKind.VIDEO) Icons.Default.VideoLibrary else Icons.Default.Image,
                contentDescription = "Galeria",
                tint = Color.White,
                modifier = Modifier.size(25.dp),
            )
        }
        Text(
            "Galeria",
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

private fun prepareUpload(
    resolver: ContentResolver,
    uri: Uri,
    mediaType: String,
    userId: String?,
    viewModel: AfiliShopViewModel,
): String? {
    if (userId.isNullOrBlank()) return "Entre na sua conta para publicar."

    val fallbackType = if (mediaType == "video") "video/mp4" else "image/jpeg"
    val contentType = resolver.getType(uri)?.lowercase() ?: fallbackType
    if (mediaType == "video" && !contentType.startsWith("video/")) {
        return "Selecione um arquivo de vídeo válido."
    }
    if (mediaType == "image" && !contentType.startsWith("image/")) {
        return "Selecione uma imagem válida."
    }

    val size = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (sizeIndex >= 0 && cursor.moveToFirst() && !cursor.isNull(sizeIndex)) {
                cursor.getLong(sizeIndex)
            } else {
                null
            }
        }
    }.getOrNull()

    if (mediaType == "video" && size != null && size > MAX_VIDEO_BYTES) {
        return "O vídeo ultrapassa o limite de 500 MB."
    }
    if (mediaType == "image" && size != null && size > MAX_IMAGE_BYTES) {
        return "A imagem ultrapassa o limite de 25 MB."
    }

    val extension = MimeTypeMap.getSingleton()
        .getExtensionFromMimeType(contentType)
        ?.takeIf { it.matches(Regex("[a-z0-9]{2,5}")) }
        ?: if (mediaType == "video") "mp4" else "jpg"
    val folder = if (mediaType == "video") "posts" else "covers"
    val path = "$userId/$folder/${UUID.randomUUID()}.$extension"
    viewModel.uploadMedia("videos", path, uri, contentType, mediaType)
    return null
}

private fun createCaptureUri(context: Context, prefix: String, extension: String): Uri {
    val directory = File(context.cacheDir, "captures").apply {
        mkdirs()
        listFiles()
            ?.filter { System.currentTimeMillis() - it.lastModified() > 24L * 60L * 60L * 1_000L }
            ?.forEach(File::delete)
    }
    val file = File.createTempFile("afilishop_${prefix}_", ".$extension", directory)
    return FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file,
    )
}
