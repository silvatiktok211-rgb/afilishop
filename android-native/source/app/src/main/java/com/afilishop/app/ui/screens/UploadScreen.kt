package com.afilishop.app.ui.screens

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.VideoCameraBack
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.afilishop.app.ui.AfiliShopViewModel
import java.io.File
import java.util.UUID
import kotlinx.coroutines.delay

private const val MAX_VIDEO_BYTES = 500L * 1024L * 1024L

private enum class CaptureKind { VIDEO, PHOTO }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UploadScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onBack: () -> Unit,
    onPublished: () -> Unit,
    onTerms: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var description by remember { mutableStateOf("") }
    var localMessage by remember { mutableStateOf<String?>(null) }
    var pendingCapture by remember { mutableStateOf<CaptureKind?>(null) }
    var pendingVideoUri by remember { mutableStateOf<Uri?>(null) }
    var pendingPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var acceptedGuidelines by remember { mutableStateOf(false) }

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
        uri?.let { upload(it, "video") }
    }
    val galleryImage = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        uri?.let { upload(it, "image") }
    }
    val recordVideo = rememberLauncherForActivityResult(
        ActivityResultContracts.CaptureVideo(),
    ) { recorded ->
        val uri = pendingVideoUri
        pendingVideoUri = null
        if (recorded && uri != null) upload(uri, "video")
    }
    val takePhoto = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture(),
    ) { captured ->
        val uri = pendingPhotoUri
        pendingPhotoUri = null
        if (captured && uri != null) upload(uri, "image")
    }

    fun openCamera(kind: CaptureKind) {
        localMessage = null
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
                "Permita câmera e microfone para gravar um vídeo."
            } else {
                "Permita o acesso à câmera para gravar ou tirar uma foto."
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
            val permissions = if (kind == CaptureKind.VIDEO) {
                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
            } else {
                arrayOf(Manifest.permission.CAMERA)
            }
            cameraPermission.launch(permissions)
        }
    }

    LaunchedEffect(state.publishMessage) {
        if (state.publishMessage == "Publicação criada.") {
            delay(650)
            onPublished()
        }
    }

    val videoReady = state.uploadedVideoUrl != null
    val coverReady = state.uploadedImageUrl != null

    Scaffold(
        modifier = Modifier.padding(padding),
        topBar = {
            TopAppBar(
                title = { Text("Postar vídeo", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, "Voltar")
                    }
                },
            )
        },
    ) { inner ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(inner)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        "Crie algo que chama atenção",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Black,
                    )
                    Text(
                        "Grave, escolha a capa e publique. O vídeo aparece no mesmo feed da AfiliShop e no seu perfil.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PostStep("1", "Vídeo", active = !videoReady, complete = videoReady, modifier = Modifier.weight(1f))
                        PostStep("2", "Capa", active = videoReady && !coverReady, complete = coverReady, modifier = Modifier.weight(1f))
                        PostStep("3", "Publicar", active = videoReady, complete = false, modifier = Modifier.weight(1f))
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth().animateContentSize(),
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
                ),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Default.VideoCameraBack, null, tint = MaterialTheme.colorScheme.onPrimary)
                        }
                        Column(Modifier.padding(start = 10.dp)) {
                            Text("Escolha seu vídeo", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Etapa 1 de 3", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    Text(
                        "Escolha um vídeo da galeria ou grave agora. O envio acontece sem travar a memória do aparelho.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                localMessage = null
                                galleryVideo.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly),
                                )
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            enabled = !state.isUploading,
                        ) {
                            Icon(Icons.Default.VideoLibrary, null, Modifier.size(19.dp))
                            Text("Galeria", Modifier.padding(start = 7.dp))
                        }
                        OutlinedButton(
                            onClick = { requestCamera(CaptureKind.VIDEO) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            enabled = !state.isUploading,
                        ) {
                            Icon(Icons.Default.VideoCameraBack, null, Modifier.size(19.dp))
                            Text("Gravar", Modifier.padding(start = 7.dp))
                        }
                    }
                    AnimatedVisibility(state.isUploading) {
                        OutlinedButton(
                            onClick = {
                                localMessage = null
                                viewModel.cancelMediaUpload()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Icon(Icons.Default.Close, null, Modifier.size(19.dp))
                            Text("Cancelar envio", Modifier.padding(start = 7.dp), fontWeight = FontWeight.Bold)
                        }
                    }
                    if (videoReady) {
                        ReadyRow("Vídeo pronto para publicar")
                        AsyncImage(
                            model = state.uploadedImageUrl ?: state.uploadedVideoUrl,
                            contentDescription = "Prévia da publicação",
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(9f / 16f)
                                .clip(RoundedCornerShape(22.dp)),
                            contentScale = ContentScale.Crop,
                        )
                        OutlinedButton(
                            onClick = {
                                acceptedGuidelines = false
                                localMessage = null
                                viewModel.removeDraftVideo()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            enabled = !state.isUploading,
                        ) {
                            Icon(Icons.Default.DeleteOutline, null, Modifier.size(19.dp))
                            Text("Remover vídeo", Modifier.padding(start = 7.dp), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth().animateContentSize(),
                shape = RoundedCornerShape(24.dp),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Default.Image, null, tint = MaterialTheme.colorScheme.primary)
                        }
                        Column(Modifier.padding(start = 10.dp)) {
                            Text("Capa do vídeo", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Opcional • melhora o seu perfil", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                localMessage = null
                                galleryImage.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            enabled = !state.isUploading,
                        ) {
                            Icon(Icons.Default.Image, null, Modifier.size(19.dp))
                            Text("Galeria", Modifier.padding(start = 7.dp))
                        }
                        OutlinedButton(
                            onClick = { requestCamera(CaptureKind.PHOTO) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            enabled = !state.isUploading,
                        ) {
                            Icon(Icons.Default.PhotoCamera, null, Modifier.size(19.dp))
                            Text("Tirar foto", Modifier.padding(start = 7.dp))
                        }
                    }
                    if (state.uploadedImageUrl != null) {
                        ReadyRow("Capa adicionada")
                        TextButton(
                            onClick = {
                                localMessage = null
                                viewModel.removeDraftCover()
                            },
                            enabled = !state.isUploading,
                        ) {
                            Icon(Icons.Default.DeleteOutline, null, Modifier.size(18.dp))
                            Text("Remover capa", Modifier.padding(start = 6.dp))
                        }
                    }
                }
            }

            OutlinedTextField(
                value = description,
                onValueChange = { description = it.take(500) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Descrição") },
                supportingText = { Text("${description.length}/500") },
                maxLines = 4,
                shape = RoundedCornerShape(20.dp),
                enabled = !state.isUploading,
            )

            AnimatedVisibility(state.isUploading) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Text("Preparando sua publicação…", Modifier.padding(start = 10.dp))
                    }
                }
            }
            (localMessage ?: state.publishMessage)?.let { message ->
                Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f),
                ),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = acceptedGuidelines,
                        onCheckedChange = { acceptedGuidelines = it },
                    )
                    Column(Modifier.weight(1f)) {
                        Text("Confirmo que posso publicar este conteúdo.")
                        TextButton(onClick = onTerms, contentPadding = PaddingValues(0.dp)) {
                            Text("Ver regras da comunidade e termos")
                        }
                    }
                }
            }

            Button(
                onClick = { viewModel.publishVideo(description) },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(18.dp),
                enabled = videoReady && acceptedGuidelines && !state.isUploading,
            ) {
                Icon(Icons.Default.RocketLaunch, null)
                Text(
                    if (state.isUploading) "Publicando…" else "Publicar no feed",
                    Modifier.padding(start = 8.dp),
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(
                "Vídeos de até 500 MB. A publicação aparece no mesmo feed do site.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PostStep(
    number: String,
    label: String,
    active: Boolean,
    complete: Boolean,
    modifier: Modifier = Modifier,
) {
    val color = when {
        complete -> MaterialTheme.colorScheme.primary
        active -> MaterialTheme.colorScheme.primary.copy(alpha = 0.78f)
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier.size(26.dp).background(color, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (complete) "✓" else number,
                color = MaterialTheme.colorScheme.onPrimary,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Black,
            )
        }
        Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ReadyRow(label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Default.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(19.dp),
        )
        Text(
            label,
            modifier = Modifier.padding(start = 7.dp),
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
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
        return "Selecione uma imagem válida para a capa."
    }

    val size = resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
        val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
        if (sizeIndex >= 0 && cursor.moveToFirst() && !cursor.isNull(sizeIndex)) {
            cursor.getLong(sizeIndex)
        } else {
            null
        }
    }
    if (mediaType == "video" && size != null && size > MAX_VIDEO_BYTES) {
        return "O vídeo ultrapassa o limite de 500 MB."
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
    val directory = File(context.cacheDir, "captures").apply { mkdirs() }
    val file = File.createTempFile("afilishop_${prefix}_", ".$extension", directory)
    return FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file,
    )
}
