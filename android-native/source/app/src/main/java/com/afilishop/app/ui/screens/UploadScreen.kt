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
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.afilishop.app.ui.AfiliShopViewModel
import java.io.File
import java.util.UUID
import kotlinx.coroutines.delay

private const val MAX_VIDEO_BYTES = 500L * 1024L * 1024L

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
    val lifecycleOwner = LocalLifecycleOwner.current

    var description by remember { mutableStateOf("") }
    var acceptedGuidelines by remember { mutableStateOf(false) }
    var localMessage by remember { mutableStateOf<String?>(null) }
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
    var lensFacing by remember { mutableStateOf(CameraSelector.LENS_FACING_BACK) }
    var videoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var activeRecording by remember { mutableStateOf<Recording?>(null) }
    var isRecording by remember { mutableStateOf(false) }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }

    fun upload(uri: Uri) {
        localMessage = prepareUpload(
            resolver = context.contentResolver,
            uri = uri,
            userId = state.user?.id,
            viewModel = viewModel,
        )
    }

    val galleryVideo = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        uri?.let(::upload)
    }

    val permissions = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        cameraGranted = result[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        audioGranted = result[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!cameraGranted) {
            localMessage = "Permita o acesso à câmera para gravar um vídeo."
        }
    }

    LaunchedEffect(Unit) {
        if (!cameraGranted || !audioGranted) {
            permissions.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        }
    }

    LaunchedEffect(cameraGranted, lensFacing, previewView) {
        val view = previewView ?: return@LaunchedEffect
        if (!cameraGranted) return@LaunchedEffect

        val provider = ProcessCameraProvider.getInstance(context).get()
        val preview = Preview.Builder().build().also {
            it.surfaceProvider = view.surfaceProvider
        }
        val recorder = Recorder.Builder()
            .setQualitySelector(QualitySelector.from(Quality.HD))
            .build()
        val capture = VideoCapture.withOutput(recorder)
        val selector = CameraSelector.Builder()
            .requireLensFacing(lensFacing)
            .build()

        runCatching {
            provider.unbindAll()
            provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
            videoCapture = capture
        }.onFailure {
            localMessage = "Não foi possível iniciar a câmera neste aparelho."
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { activeRecording?.stop() }
            activeRecording = null
        }
    }

    LaunchedEffect(state.publishMessage) {
        if (state.publishMessage == "Publicação criada.") {
            delay(450)
            onPublished()
        }
    }

    val videoReady = state.uploadedVideoUrl != null

    if (!videoReady) {
        Scaffold(modifier = Modifier.padding(padding)) { inner ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(inner)
                    .background(Color.Black),
            ) {
                if (cameraGranted) {
                    AndroidView(
                        factory = { ctx ->
                            PreviewView(ctx).apply {
                                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                                scaleType = PreviewView.ScaleType.FILL_CENTER
                                previewView = this
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Column(
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            "A câmera precisa de permissão para gravar.",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                        Button(
                            onClick = {
                                permissions.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                            },
                            modifier = Modifier.padding(top = 12.dp),
                        ) {
                            Text("Permitir câmera")
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.Close, "Fechar", tint = Color.White)
                    }
                    Text(
                        if (isRecording) "GRAVANDO" else "PUBLICAR",
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    IconButton(
                        onClick = {
                            if (!isRecording) {
                                lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                                    CameraSelector.LENS_FACING_FRONT
                                } else {
                                    CameraSelector.LENS_FACING_BACK
                                }
                            }
                        },
                    ) {
                        Icon(Icons.Default.Cameraswitch, "Trocar câmera", tint = Color.White)
                    }
                }

                localMessage?.let { message ->
                    Text(
                        message,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 66.dp, start = 20.dp, end = 20.dp)
                            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp, vertical = 28.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.18f))
                            .clickable(enabled = !isRecording && !state.isUploading) {
                                galleryVideo.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly),
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Default.Collections, "Galeria", tint = Color.White)
                    }

                    Box(
                        modifier = Modifier
                            .size(86.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable(enabled = cameraGranted && !state.isUploading) {
                                if (isRecording) {
                                    activeRecording?.stop()
                                    activeRecording = null
                                    isRecording = false
                                } else {
                                    val capture = videoCapture ?: return@clickable
                                    val file = File(
                                        context.cacheDir,
                                        "afilishop_record_${System.currentTimeMillis()}.mp4",
                                    )
                                    var prepared = capture.output.prepareRecording(
                                        context,
                                        FileOutputOptions.Builder(file).build(),
                                    )
                                    if (audioGranted) prepared = prepared.withAudioEnabled()
                                    activeRecording = prepared.start(
                                        ContextCompat.getMainExecutor(context),
                                    ) { event ->
                                        when (event) {
                                            is VideoRecordEvent.Start -> isRecording = true
                                            is VideoRecordEvent.Finalize -> {
                                                activeRecording = null
                                                isRecording = false
                                                if (!event.hasError()) {
                                                    upload(Uri.fromFile(file))
                                                } else {
                                                    localMessage = "A gravação não pôde ser concluída. Tente novamente."
                                                }
                                            }
                                        }
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (isRecording) 34.dp else 66.dp)
                                .clip(if (isRecording) RoundedCornerShape(9.dp) else CircleShape)
                                .background(Color(0xFFFF2D55)),
                        )
                    }

                    Spacer(Modifier.size(54.dp))
                }

                Text(
                    if (isRecording) "Toque para parar" else "Toque para gravar",
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp),
                    style = MaterialTheme.typography.labelMedium,
                )

                if (state.isUploading) {
                    Box(
                        modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = Color.White)
                            Text(
                                "Preparando vídeo…",
                                color = Color.White,
                                modifier = Modifier.padding(top = 12.dp),
                            )
                        }
                    }
                }
            }
        }
        return
    }

    Scaffold(modifier = Modifier.padding(padding)) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = {
                        acceptedGuidelines = false
                        viewModel.removeDraftVideo()
                    },
                ) {
                    Icon(Icons.Default.ArrowBack, "Voltar para câmera")
                }
                Text("Prévia", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                IconButton(onClick = { viewModel.removeDraftVideo() }) {
                    Icon(Icons.Default.DeleteOutline, "Descartar")
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.Black),
            ) {
                AsyncImage(
                    model = state.uploadedImageUrl ?: state.uploadedVideoUrl,
                    contentDescription = "Prévia do vídeo",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                        .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Text("Vídeo pronto", color = Color.White, modifier = Modifier.padding(start = 5.dp))
                    }
                }
            }

            OutlinedTextField(
                value = description,
                onValueChange = { description = it.take(500) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Descrição") },
                placeholder = { Text("Conte algo sobre este vídeo…") },
                supportingText = { Text("${description.length}/500") },
                maxLines = 3,
                shape = RoundedCornerShape(18.dp),
                enabled = !state.isUploading,
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = acceptedGuidelines,
                    onCheckedChange = { acceptedGuidelines = it },
                )
                Column(Modifier.weight(1f)) {
                    Text("Posso publicar este conteúdo.")
                    TextButton(onClick = onTerms, contentPadding = PaddingValues(0.dp)) {
                        Text("Regras da comunidade e termos")
                    }
                }
            }

            (localMessage ?: state.publishMessage)?.let {
                Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Button(
                onClick = { viewModel.publishVideo(description.trim()) },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(18.dp),
                enabled = acceptedGuidelines && !state.isUploading,
            ) {
                if (state.isUploading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(Icons.Default.Send, null)
                }
                Text(
                    if (state.isUploading) "Publicando…" else "Publicar",
                    modifier = Modifier.padding(start = 8.dp),
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

private fun prepareUpload(
    resolver: ContentResolver,
    uri: Uri,
    userId: String?,
    viewModel: AfiliShopViewModel,
): String? {
    if (userId.isNullOrBlank()) return "Entre na sua conta para publicar."

    val contentType = resolver.getType(uri)?.lowercase() ?: "video/mp4"
    if (!contentType.startsWith("video/")) {
        return "Selecione um arquivo de vídeo válido."
    }

    val size = resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
        val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
        if (sizeIndex >= 0 && cursor.moveToFirst() && !cursor.isNull(sizeIndex)) {
            cursor.getLong(sizeIndex)
        } else null
    }
    if (size != null && size > MAX_VIDEO_BYTES) {
        return "O vídeo ultrapassa o limite de 500 MB."
    }

    val extension = MimeTypeMap.getSingleton()
        .getExtensionFromMimeType(contentType)
        ?.takeIf { it.matches(Regex("[a-z0-9]{2,5}")) }
        ?: "mp4"
    val path = "$userId/posts/${UUID.randomUUID()}.$extension"
    viewModel.uploadMedia("videos", path, uri, contentType, "video")
    return null
}
