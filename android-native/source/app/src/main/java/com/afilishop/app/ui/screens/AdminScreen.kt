package com.afilishop.app.ui.screens

import android.provider.OpenableColumns
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.afilishop.app.model.AdminBanner
import com.afilishop.app.model.AdminReviewItem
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
    var selectedReview by remember { mutableStateOf<AdminReviewItem?>(null) }

    LaunchedEffect(state.isAdmin, state.accountAccessUserId) {
        if (state.isAdmin && state.user?.id == state.accountAccessUserId && state.accountAccessUserId != null) viewModel.loadAdminData()
    }
    LaunchedEffect(state.adminReviewMessage) {
        if (state.adminReviewMessage == "Decisão registrada com segurança.") selectedReview = null
    }
    selectedReview?.let { review ->
        AdminReviewPlayerDialog(
            review = review,
            readyForDecisions = state.adminData?.reviewActionsReady == true,
            busy = state.adminReviewSubmitting,
            message = state.adminReviewMessage,
            onDismiss = { if (!state.adminReviewSubmitting) selectedReview = null },
            onDecision = { decision, origin, reason ->
                viewModel.adminReviewVideo(review.id, decision, origin, reason)
            },
        )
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
                Text(
                    "Revisão humana de vídeos",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "Assista às publicações sinalizadas. A avaliação da IA não é uma decisão automática.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (admin?.reviewQueue.isNullOrEmpty()) {
                item { Text("Nenhum vídeo na fila de revisão.", style = MaterialTheme.typography.bodySmall) }
            } else {
                items(admin?.reviewQueue.orEmpty(), key = { "review-${it.id}" }) { review ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (!review.thumbnailUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = review.thumbnailUrl,
                                    contentDescription = "Capa do vídeo",
                                    modifier = Modifier.size(76.dp, 106.dp),
                                    contentScale = ContentScale.Crop,
                                )
                            } else {
                                Icon(Icons.Default.VideoLibrary, null, modifier = Modifier.size(40.dp))
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Text(review.authorName, fontWeight = FontWeight.SemiBold)
                                Text(
                                    review.description.ifBlank { "Vídeo sem descrição" },
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                Text(
                                    when {
                                        review.decision == "approved" -> "Revisado e aprovado"
                                        review.decision == "rejected" -> "Restringido pelo administrador"
                                        review.decision == "needs_more_info" -> "Aguardando investigação"
                                        review.status == "candidate" -> "Aguardando revisão"
                                        else -> "Em análise pela IA"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                OutlinedButton(
                                    onClick = {
                                        viewModel.clearAdminReviewMessage()
                                        selectedReview = review
                                    },
                                ) {
                                    Text("Assistir e revisar")
                                }
                            }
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


@Composable
private fun AdminReviewPlayerDialog(
    review: AdminReviewItem,
    readyForDecisions: Boolean,
    busy: Boolean,
    message: String?,
    onDismiss: () -> Unit,
    onDecision: (String, String, String) -> Unit,
) {
    val context = LocalContext.current
    var aiOrigin by remember(review.id) { mutableStateOf("unknown") }
    var reason by remember(review.id) { mutableStateOf("") }
    val playableUrl = review.videoUrl?.takeIf { it.startsWith("https://", ignoreCase = true) }
    val player = remember(playableUrl) {
        if (playableUrl != null) {
            VideoView(context).apply {
                setVideoURI(Uri.parse(playableUrl))
                setMediaController(MediaController(context))
            }
        } else null
    }
    DisposableEffect(player) {
        onDispose { player?.stopPlayback() }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth().heightIn(max = 640.dp),
            shape = RoundedCornerShape(22.dp),
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Revisar vídeo", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(review.authorName, style = MaterialTheme.typography.bodyMedium)
                Text(review.description.ifBlank { "Sem descrição" }, style = MaterialTheme.typography.bodySmall)
                if (player != null) {
                    AndroidView(
                        factory = { player },
                        modifier = Modifier.fillMaxWidth().height(224.dp),
                    )
                    OutlinedButton(
                        onClick = { runCatching { player.start() } },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Reproduzir vídeo") }
                } else {
                    Text(
                        "Não foi possível localizar uma mídia HTTPS para reprodução.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Text(
                    "Sinais da IA: " +
                        (review.candidate?.labels?.takeIf { it.isNotEmpty() }?.joinToString() ?: "nenhum rótulo conclusivo"),
                    style = MaterialTheme.typography.bodySmall,
                )
                Text("A origem artificial não pode ser comprovada somente pela aparência.", style = MaterialTheme.typography.bodySmall)
                listOf(
                    "unknown" to "Origem indeterminada",
                    "suspected_ai" to "Parece feito com IA",
                    "no_indication" to "Sem indícios de IA",
                ).forEach { (value, label) ->
                    FilterChip(
                        selected = aiOrigin == value,
                        onClick = { aiOrigin = value },
                        label = { Text(label) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it.take(500) },
                    label = { Text("Motivo da decisão") },
                    placeholder = { Text("Descreva o que você observou...") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 4,
                    enabled = !busy && review.decision == null,
                )
                if (review.decision != null) {
                    Text("Este vídeo já recebeu uma decisão: ${review.decision}.", style = MaterialTheme.typography.bodySmall)
                } else if (!readyForDecisions) {
                    Text(
                        "Reprodução disponível. Para registrar decisões, ainda é necessário publicar a migração de revisão no banco.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    val canDecide = !busy && reason.trim().length >= 3 && review.status == "candidate"
                    Button(
                        onClick = { onDecision("approved", aiOrigin, reason) },
                        enabled = canDecide && playableUrl != null && review.isActive && !review.moderationDisabled,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Aprovar revisão") }
                    OutlinedButton(
                        onClick = { onDecision("needs_more_info", aiOrigin, reason) },
                        enabled = canDecide,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Investigar melhor") }
                    OutlinedButton(
                        onClick = { onDecision("rejected", aiOrigin, reason) },
                        enabled = canDecide,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Restringir vídeo", color = MaterialTheme.colorScheme.error)
                    }
                }
                message?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                TextButton(onClick = onDismiss, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text("Fechar")
                }
            }
        }
    }
}
