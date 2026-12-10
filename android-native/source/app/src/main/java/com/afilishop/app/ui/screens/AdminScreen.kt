package com.afilishop.app.ui.screens

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.afilishop.app.model.AdminBanner
import com.afilishop.app.ui.AfiliShopViewModel

private const val MAX_BANNER_BYTES = 50L * 1024L * 1024L
private val ALLOWED_BANNER_TYPES = setOf(
    "image/jpeg",
    "image/png",
    "image/webp",
    "image/gif",
    "video/mp4",
    "video/webm",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onBack: () -> Unit,
    onVideoReview: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var subtitle by remember { mutableStateOf("") }
    var linkUrl by remember { mutableStateOf("") }
    var sortOrder by remember { mutableStateOf("0") }
    var isActive by remember { mutableStateOf(true) }
    var localMessage by remember { mutableStateOf<String?>(null) }
    var bannerPendingDelete by remember { mutableStateOf<AdminBanner?>(null) }

    LaunchedEffect(state.isAdmin, state.accountAccessUserId) {
        if (state.isAdmin && state.user?.id == state.accountAccessUserId && state.accountAccessUserId != null) viewModel.loadAdminData()
    }
    LaunchedEffect(state.adminBannerMessage) {
        if (state.adminBannerMessage == "Banner publicado na Home.") {
            title = ""
            subtitle = ""
            linkUrl = ""
            sortOrder = ((state.adminData?.banners?.maxOfOrNull { it.sortOrder } ?: -1) + 1).toString()
            isActive = true
        }
    }

    val mediaPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val contentType = context.contentResolver.getType(uri)?.lowercase().orEmpty()
        val size = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (!cursor.moveToFirst()) return@use null
                    val column = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (column >= 0 && !cursor.isNull(column)) cursor.getLong(column) else null
                }
        }.getOrNull()
        when {
            contentType !in ALLOWED_BANNER_TYPES -> {
                localMessage = "Formato não suportado. Use JPG, PNG, WebP, GIF, MP4 ou WebM."
            }
            size != null && size > MAX_BANNER_BYTES -> {
                localMessage = "Arquivo muito grande. O limite do banner é 50 MB."
            }
            else -> {
                localMessage = null
                viewModel.uploadAdminBannerMedia(uri, contentType)
            }
        }
    }

    bannerPendingDelete?.let { banner ->
        AlertDialog(
            onDismissRequest = { bannerPendingDelete = null },
            title = { Text("Remover banner?") },
            text = {
                Text("O banner “${banner.title ?: "sem título"}” deixará de aparecer no site e no aplicativo.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.adminDeleteBanner(banner.id)
                        bannerPendingDelete = null
                    },
                ) {
                    Text("Remover", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { bannerPendingDelete = null }) {
                    Text("Cancelar")
                }
            },
        )
    }

    Scaffold(
        modifier = Modifier.padding(padding),
        topBar = {
            TopAppBar(
                title = { Text("Administração") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, "Voltar")
                    }
                },
            )
        },
    ) { inner ->
        if (state.restoringSession) {
            Box(Modifier.fillMaxSize().padding(inner), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        // Recheck the real role in the backend; do not depend on stale local state
        // or promote anyone based on their profile or the device configuration.
        if (state.user != null && state.accountAccessUserId != state.user?.id) {
            LaunchedEffect(state.user?.id) { viewModel.refreshAdminAccess(showMessage = false) }
        }
        if (!state.isAdmin || state.user?.id != state.accountAccessUserId) {
            Column(
                modifier = Modifier.fillMaxSize().padding(inner).padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Default.AdminPanelSettings, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(38.dp))
                Text("Acesso administrativo", style = MaterialTheme.typography.titleLarge)
                Text(
                    if (state.adminAccessChecking) "Conferindo seu cargo no servidor..."
                    else "O painel só abre para a conta cadastrada como administradora da AfiliShop. Confira se está conectado ao mesmo login usado no site.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (state.adminAccessChecking) {
                    CircularProgressIndicator()
                } else {
                    OutlinedButton(onClick = { viewModel.refreshAdminAccess() }) {
                        Text("Verificar acesso novamente")
                    }
                }
                state.adminAccessMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
            return@Scaffold
        }

        val admin = state.adminData
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp),
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                ) {
                    Column(
                        Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            Icons.Default.AdminPanelSettings,
                            null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text("Painel protegido", style = MaterialTheme.typography.headlineSmall)
                        Text("A conta é validada pelo backend antes de qualquer alteração.")
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = viewModel::loadAdminData,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Atualizar painel")
                }
            }

            item {
                Text(
                    "Produtos: ${admin?.stats?.products ?: state.home.products.size}  •  " +
                        "Vídeos ativos: ${admin?.stats?.videos ?: state.videos.size}",
                )
                Text(
                    "Usuários: ${admin?.stats?.users ?: 0}  •  " +
                        "Lives ativas: ${admin?.stats?.activeLives ?: 0}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            "Revisão de vídeos",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        val pendingReviews = admin?.reviewQueue.orEmpty().count {
                            it.status == "candidate" && it.decision == null
                        }
                        Text(
                            "$pendingReviews vídeos aguardando sua avaliação. Assista, consulte os alertas da IA e decida.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Button(
                            onClick = onVideoReview,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Default.VideoLibrary, null)
                            Text("  Abrir Central de Revisão")
                        }
                    }
                }
            }

            item {
                Text(
                    "Banner da Home",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    "Publique imagem ou vídeo no mesmo banco do site.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1200f / 520f),
                            contentAlignment = Alignment.Center,
                        ) {
                            val mediaUrl = state.adminBannerMediaUrl
                            when {
                                mediaUrl.isNullOrBlank() -> {
                                    Card(
                                        modifier = Modifier.fillMaxSize(),
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        ),
                                    ) {
                                        Column(
                                            Modifier.fillMaxSize(),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center,
                                        ) {
                                            Icon(Icons.Default.Image, null, modifier = Modifier.size(28.dp))
                                            Text("Prévia 1200 × 520")
                                        }
                                    }
                                }
                                state.adminBannerMediaType == "video" -> {
                                    Card(
                                        modifier = Modifier.fillMaxSize(),
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        ),
                                    ) {
                                        Column(
                                            Modifier.fillMaxSize(),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center,
                                        ) {
                                            Icon(
                                                Icons.Default.VideoLibrary,
                                                null,
                                                modifier = Modifier.size(32.dp),
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                            Text("Vídeo pronto", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                                else -> {
                                    AsyncImage(
                                        model = mediaUrl,
                                        contentDescription = "Prévia do banner",
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop,
                                    )
                                }
                            }
                            if (state.isAdminBannerUploading) {
                                CircularProgressIndicator()
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                mediaPicker.launch(
                                    PickVisualMediaRequest(
                                        ActivityResultContracts.PickVisualMedia.ImageAndVideo,
                                    ),
                                )
                            },
                            enabled = !state.isAdminBannerUploading && !state.isAdminBannerSaving,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(
                                Icons.Default.AddPhotoAlternate,
                                null,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                if (state.isAdminBannerUploading) " Enviando…" else " Selecionar imagem ou vídeo",
                            )
                        }

                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text("Título") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                        )
                        OutlinedTextField(
                            value = subtitle,
                            onValueChange = { subtitle = it },
                            label = { Text("Subtítulo") },
                            modifier = Modifier.fillMaxWidth(),
                            maxLines = 2,
                        )
                        OutlinedTextField(
                            value = linkUrl,
                            onValueChange = { linkUrl = it },
                            label = { Text("Link de destino") },
                            placeholder = { Text("/planos ou https://…") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = sortOrder,
                                onValueChange = { value ->
                                    sortOrder = value.filter { it.isDigit() }.take(4)
                                },
                                label = { Text("Ordem") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.width(160.dp),
                                singleLine = true,
                            )
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Ativo", style = MaterialTheme.typography.labelMedium)
                                Switch(checked = isActive, onCheckedChange = { isActive = it })
                            }
                        }
                        Button(
                            onClick = {
                                viewModel.adminCreateBanner(
                                    title = title,
                                    subtitle = subtitle,
                                    linkUrl = linkUrl,
                                    sortOrder = sortOrder.toIntOrNull() ?: 0,
                                    isActive = isActive,
                                )
                            },
                            enabled = !state.isAdminBannerUploading &&
                                !state.isAdminBannerSaving &&
                                !state.adminBannerMediaUrl.isNullOrBlank(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (state.isAdminBannerSaving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Text("Publicar banner")
                            }
                        }

                        (localMessage ?: state.adminBannerMessage)?.let { message ->
                            Text(
                                message,
                                color = if (message.contains("não", ignoreCase = true) ||
                                    message.contains("grande", ignoreCase = true) ||
                                    message.contains("suportado", ignoreCase = true)
                                ) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    "Banners cadastrados",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }

            if (admin?.banners.isNullOrEmpty()) {
                item {
                    Text(
                        "Nenhum banner cadastrado.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(admin?.banners.orEmpty(), key = { it.id }) { banner ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Card(
                                modifier = Modifier
                                    .width(84.dp)
                                    .aspectRatio(1200f / 520f),
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                if (banner.type == "video") {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Default.VideoLibrary,
                                            "Banner em vídeo",
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                } else {
                                    AsyncImage(
                                        model = banner.mediaUrl,
                                        contentDescription = banner.title,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop,
                                    )
                                }
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    banner.title ?: "Banner sem título",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "#${banner.sortOrder} • ${if (banner.type == "video") "vídeo" else "imagem"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = banner.isActive,
                                onCheckedChange = {
                                    viewModel.adminSetBannerActive(banner.id, it)
                                },
                            )
                            IconButton(onClick = { bannerPendingDelete = banner }) {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    "Remover banner",
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    "Vídeos recentes",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
            items(state.videos.take(20), key = { it.id }) { video ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(video.caption ?: video.id)
                        Text("Curtidas: ${video.likesCount ?: 0} • Visualizações: ${video.viewsCount}")
                        Button(onClick = { viewModel.adminDeactivateVideo(video.id) }) {
                            Text("Desativar publicação")
                        }
                    }
                }
            }
        }
    }
}


