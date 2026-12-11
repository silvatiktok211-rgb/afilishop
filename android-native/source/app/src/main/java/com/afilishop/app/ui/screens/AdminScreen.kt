package com.afilishop.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import com.afilishop.app.ui.components.AfiliButton as Button
import com.afilishop.app.ui.components.AfiliCard as Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.afilishop.app.ui.components.AfiliOutlinedButton as OutlinedButton
import com.afilishop.app.ui.components.AfiliTextField as OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.media3.ui.AspectRatioFrameLayout
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.afilishop.app.data.AdminVideoReviewDraft
import com.afilishop.app.data.AdminVideoAiCandidate
import com.afilishop.app.data.BackendFailure
import com.afilishop.app.data.backendFailureMessage
import com.afilishop.app.model.AdminBanner
import com.afilishop.app.model.AdminMonetizationSetting
import com.afilishop.app.model.CommercialAccountApplication
import com.afilishop.app.model.CommercialAccountDocument
import com.afilishop.app.model.SubscriptionPlan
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
    var commercialReviewAccount by remember { mutableStateOf<CommercialAccountApplication?>(null) }
    var selectedAdminSection by rememberSaveable { mutableStateOf("Visão geral") }
    var reviewVideo by remember(state.user?.id, selectedAdminSection) { mutableStateOf<Triple<String, String, String>?>(null) }

    val adminVerified = state.user != null && state.adminAccessOwner == state.user?.id && state.isAdmin
    LaunchedEffect(state.user?.id) {
        if (state.user != null && state.adminAccessOwner != state.user?.id) viewModel.loadAccountData(force = true)
    }
    LaunchedEffect(adminVerified) {
        if (adminVerified) viewModel.loadAdminData() else reviewVideo = null
    }
    if (adminVerified && selectedAdminSection == "Moderação") {
        reviewVideo?.let { (id, caption, url) ->
            AdminVideoReviewPreview(id, caption, url, viewModel, onClose = { reviewVideo = null })
        }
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

    LaunchedEffect(state.commercialDocumentOpenUrl) {
        val url = state.commercialDocumentOpenUrl ?: return@LaunchedEffect
        val uri = Uri.parse(url)
        val contentType = state.commercialDocumentOpenContentType
        val opened = runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, contentType ?: "*/*")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                },
            )
        }.isSuccess
        if (!opened) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, uri))
            }
        }
        viewModel.clearCommercialDocumentOpenRequest()
    }

    commercialReviewAccount?.let { account ->
        val documents = state.adminData?.commercialDocuments
            .orEmpty()
            .filter { it.userId == account.userId }
        CommercialAccountReviewDialog(
            account = account,
            documents = documents,
            onOpenDocument = viewModel::openCommercialDocument,
            onApprove = { note ->
                viewModel.adminReviewCommercialAccount(
                    userId = account.userId,
                    approve = true,
                    reviewNote = note.takeIf { it.isNotBlank() },
                )
                commercialReviewAccount = null
            },
            onReject = { note ->
                viewModel.adminReviewCommercialAccount(
                    userId = account.userId,
                    approve = false,
                    reviewNote = note.ifBlank {
                        "Solicitação não aprovada. Revise os documentos e envie novamente."
                    },
                )
                commercialReviewAccount = null
            },
            onDismiss = { commercialReviewAccount = null },
        )
    }

    Scaffold(
        modifier = Modifier.padding(padding),
        containerColor = Color(0xFF050607),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("AfiliShop", fontWeight = FontWeight.Bold, color = Color.White)
                        Text(
                            "ADMINISTRAÇÃO",
                            color = Color(0xFFFF6A00),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { if (selectedAdminSection == "Presentes") selectedAdminSection = "Visão geral" else onBack() }) {
                        Icon(Icons.Default.ArrowBack, "Voltar", tint = Color.White)
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::loadAdminData) {
                        Icon(Icons.Default.Refresh, "Atualizar", tint = Color.White)
                    }
                },
                colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF050607),
                ),
            )
        },
    ) { inner ->
        if (state.isSessionRestoring || state.user != null && (state.adminAccessOwner != state.user?.id || state.adminCheckFailed)) {
            Column(Modifier.padding(inner).padding(20.dp)) {
                Text(if (state.adminCheckFailed) "Não foi possível verificar o acesso." else "Verificando acesso…")
                TextButton(onClick = { viewModel.loadAccountData(force = true) }) { Text("Tentar novamente") }
            }
            return@Scaffold
        }
        if (!adminVerified) {
            Text(
                "Acesso restrito à conta administradora autorizada.",
                Modifier.padding(inner).padding(20.dp),
            )
            return@Scaffold
        }

        if (selectedAdminSection == "Presentes") {
            AdminGiftStudio(viewModel, Modifier.fillMaxSize().padding(inner), onBack = { selectedAdminSection = "Visão geral" })
            return@Scaffold
        }

        val admin = state.adminData
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp),
        ) {
            state.adminBannerMessage?.let { message ->
                item { Text(message, modifier = Modifier.padding(12.dp), color = Color.White) }
            }
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        Color(0xFF2E1104),
                                        Color(0xFF15171B),
                                        Color(0xFF0E1013),
                                    ),
                                ),
                            )
                            .padding(16.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .background(Color(0x22FF6A00), RoundedCornerShape(14.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Default.AdminPanelSettings,
                                    null,
                                    tint = Color(0xFFFF6A00),
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Central de administração",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.titleLarge,
                                )
                                Text(
                                    "Gestão protegida do AfiliShop",
                                    color = Color(0xFF9A9DA4),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            Surface(
                                color = Color(0x2231D88B),
                                shape = CircleShape,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        Modifier
                                            .size(6.dp)
                                            .background(Color(0xFF31D88B), CircleShape),
                                    )
                                    Text(
                                        "  PROTEGIDO",
                                        color = Color(0xFF31D88B),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                AdminMetricGrid(
                    products = admin?.stats?.products ?: state.home.products.size,
                    videos = admin?.stats?.videos ?: state.videos.size,
                    users = admin?.stats?.users ?: 0,
                    lives = admin?.stats?.activeLives ?: 0,
                )
            }

            item {
                AdminSectionSelector(
                    selected = selectedAdminSection,
                    onSelected = { selectedAdminSection = it },
                )
            }

            if (selectedAdminSection == "Visão geral") {
                item {
                    Text(
                        "Acesso rápido",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                item {
                    AdminShortcutCard(
                        icon = Icons.Default.MonetizationOn,
                        title = "Preços e monetização",
                        subtitle = "Planos VIP, conta comercial, slots e anúncios.",
                        onClick = { selectedAdminSection = "Monetização" },
                    )
                }
                item {
                    val pendingCommercial = admin?.commercialAccounts
                        ?.count { it.status.equals("pending", ignoreCase = true) }
                        ?: 0
                    AdminShortcutCard(
                        icon = Icons.Default.Storefront,
                        title = if (pendingCommercial > 0) {
                            "Contas comerciais • $pendingCommercial pendente(s)"
                        } else {
                            "Contas comerciais"
                        },
                        subtitle = "Analise solicitações, aprove ou rejeite antes de liberar o pagamento.",
                        onClick = { selectedAdminSection = "Análise de empresas" },
                    )
                }
                item {
                    AdminShortcutCard(
                        icon = Icons.Default.Image,
                        title = "Banners da Home",
                        subtitle = "Mídia promocional separada do restante do painel.",
                        onClick = { selectedAdminSection = "Banners" },
                    )
                }
                item {
                    AdminShortcutCard(
                        icon = Icons.Default.VideoLibrary,
                        title = "Moderação",
                        subtitle = "Vídeos recentes, métricas e desativação de publicação.",
                        onClick = { selectedAdminSection = "Moderação" },
                    )
                }
                item {
                    AdminShortcutCard(
                        icon = Icons.Default.Groups,
                        title = "Usuários",
                        subtitle = "Contas recentes retornadas pelo backend administrativo.",
                        onClick = { selectedAdminSection = "Usuários" },
                    )
                }
            }

            if (selectedAdminSection == "Análise de empresas") {
                val commercialAccounts = admin?.commercialAccounts.orEmpty()
                val pendingCompanies = commercialAccounts.count { it.status.equals("pending", ignoreCase = true) }
                val approvedCompanies = commercialAccounts.count { it.status.equals("approved", ignoreCase = true) }
                val rejectedCompanies = commercialAccounts.count { it.status.equals("rejected", ignoreCase = true) }

                item {
                    Text(
                        "Análise de empresas",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        "Revise cadastro e documentos antes de aprovar. A aprovação apenas libera o pagamento; os anúncios só são liberados após a Google Play confirmar a assinatura.",
                        color = Color(0xFF9A9DA4),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CommercialReviewMetric(
                            modifier = Modifier.weight(1f),
                            value = pendingCompanies,
                            label = "Em análise",
                            color = Color(0xFFFFA347),
                        )
                        CommercialReviewMetric(
                            modifier = Modifier.weight(1f),
                            value = approvedCompanies,
                            label = "Aprovadas",
                            color = Color(0xFF31D88B),
                        )
                        CommercialReviewMetric(
                            modifier = Modifier.weight(1f),
                            value = rejectedCompanies,
                            label = "Negadas",
                            color = Color(0xFFFF7777),
                        )
                    }
                }

                if (commercialAccounts.isEmpty()) {
                    item {
                        AdminEmptyState(
                            "Nenhuma solicitação comercial",
                            "Quando um usuário enviar cadastro e documentos, o pedido aparecerá aqui automaticamente.",
                        )
                    }
                } else {
                    items(
                        commercialAccounts,
                        key = { "commercial-account-" + it.userId },
                    ) { account ->
                        val documentCount = admin?.commercialDocuments
                            .orEmpty()
                            .count { it.userId == account.userId }
                        CommercialAccountAdminCard(
                            account = account,
                            documentCount = documentCount,
                            onAnalyze = { commercialReviewAccount = account },
                        )
                    }
                }

                state.commercialAccountMessage?.let { message ->
                    item {
                        Text(
                            message,
                            color = if (message.contains("não", ignoreCase = true)) {
                                Color(0xFFFF7777)
                            } else {
                                Color(0xFF31D88B)
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }

            if (selectedAdminSection == "Monetização") {
            item {
                Text(
                    "Preços e monetização",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "Controle os valores cobrados pelo AfiliShop sem precisar alterar o APK.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                    ),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Column(
                        Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Default.MonetizationOn, null, tint = MaterialTheme.colorScheme.primary)
                        Text("Central de receita", fontWeight = FontWeight.Bold)
                        Text(
                            "Planos VIP, extras e preços da conta comercial usam estes valores. " +
                                "O preço cobrado pela assinatura dentro do Google Play também precisa ser alterado no Play Console.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (admin?.plans.isNullOrEmpty()) {
                item {
                    Text(
                        "Os planos ainda não foram retornados pelo backend administrativo.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(admin?.plans.orEmpty(), key = { "plan-${it.id}" }) { plan ->
                    AdminPlanPricingCard(
                        plan = plan,
                        saving = state.isAdminPricingSaving,
                        onSave = viewModel::adminUpdatePlanPricing,
                    )
                }
            }

            if (admin?.monetization.isNullOrEmpty()) {
                item {
                    Text(
                        "Os preços extras ainda não foram retornados pelo backend.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(admin?.monetization.orEmpty(), key = { "price-${it.key}" }) { setting ->
                    AdminMonetizationCard(
                        setting = setting,
                        saving = state.isAdminPricingSaving,
                        onSave = viewModel::adminUpdateMonetizationSetting,
                    )
                }
            }

            state.adminPricingMessage?.let { message ->
                item {
                    Text(
                        message,
                        color = if (message.contains("não", ignoreCase = true) ||
                            message.contains("revise", ignoreCase = true) ||
                            message.contains("inválido", ignoreCase = true)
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

            if (selectedAdminSection == "Banners") {
            item {
                Text(
                    "Banner da Home",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "Publique imagem ou vídeo no mesmo banco do site.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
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

            }

            if (selectedAdminSection == "Moderação") {
            item { SocialSafetyReview(viewModel, state.user?.id) }
            item {
                Text(
                    "Moderação de vídeos",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
            items(admin?.moderationVideos.orEmpty(), key = { it.id }) { video ->
                val covers = listOfNotNull(video.thumbnailUrl, video.coverUrl, video.videoUrl).filter { it.isNotBlank() }.distinct()
                var coverIndex by remember(video.id, covers) { mutableIntStateOf(0) }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF111318)),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Row(
                        Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AsyncImage(
                            model = covers.getOrNull(coverIndex),
                            onError = { if (coverIndex < covers.lastIndex) coverIndex++ },
                            contentDescription = video.caption,
                            modifier = Modifier
                                .width(78.dp)
                                .aspectRatio(9f / 16f)
                                .background(Color(0xFF1A1D22), RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Crop,
                        )
                        Column(
                            Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                video.caption?.takeIf { it.isNotBlank() } ?: "Vídeo sem descrição",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "${video.viewsCount} visualizações  •  ${video.likesCount ?: 0} curtidas",
                                color = Color(0xFF9A9DA4),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                "Classificações: +18, conteúdo perigoso, violência e gerado por IA.",
                                color = Color(0xFF9A9DA4),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            TextButton(
                                onClick = { reviewVideo = Triple(video.id, video.caption?.takeIf { it.isNotBlank() } ?: "Vídeo sem descrição", video.videoUrl) },
                                enabled = video.videoUrl.startsWith("https://", ignoreCase = true),
                            ) { Text("Assistir para revisão") }
                            OutlinedButton(
                                onClick = { viewModel.adminDeactivateVideo(video.id) },
                                enabled = video.isActive,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(if (video.isActive) "Desativar publicação" else "Publicação desativada", color = Color(0xFFFF7777))
                            }
                        }
                    }
                }
            }
            }

            if (selectedAdminSection == "Usuários") {
                item {
                    Text(
                        "Usuários",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        "Contas recentes retornadas pela área administrativa.",
                        color = Color(0xFF9A9DA4),
                    )
                }
                if (admin?.users.isNullOrEmpty()) {
                    item {
                        AdminEmptyState(
                            "Usuários ainda não carregados",
                            "Atualize o painel para consultar as contas reais.",
                        )
                    }
                } else {
                    items(admin?.users.orEmpty(), key = { "admin-user-" + it.id }) { user ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF111318)),
                            shape = RoundedCornerShape(18.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                if (user.avatarUrl.isNullOrBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .background(Color(0xFF1A1D22), CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Default.People, null, tint = Color(0xFF9A9DA4))
                                    }
                                } else {
                                    AsyncImage(
                                        model = user.avatarUrl,
                                        contentDescription = user.displayName,
                                        modifier = Modifier
                                            .size(46.dp)
                                            .background(Color(0xFF1A1D22), CircleShape),
                                        contentScale = ContentScale.Crop,
                                    )
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        user.displayName ?: "Usuário",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        user.createdAt ?: "Conta cadastrada",
                                        color = Color(0xFF9A9DA4),
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            AdminUserActions(user, viewModel)
                        }
                    }
                }
            }
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun AdminVideoReviewPreview(videoId: String, caption: String, url: String, viewModel: AfiliShopViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var failure by remember(url) { mutableStateOf(false) }
    var labels by remember(videoId, url) { mutableStateOf<Set<String>?>(null) }
    var labelsUnavailable by remember(videoId, url) { mutableStateOf(false) }
    var labelsError by remember(videoId, url) { mutableStateOf<String?>(null) }
    var storedDraft by remember(videoId, url) { mutableStateOf<AdminVideoReviewDraft?>(null) }
    var candidates by remember(videoId, url) { mutableStateOf<List<AdminVideoAiCandidate>?>(null) }
    var candidateError by remember(videoId, url) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val choices = listOf(
        "ai_generated" to "Gerado por IA",
        "age_18" to "Conteúdo +18",
        "dangerous_activity" to "Conteúdo perigoso",
        "sensitive_conflict" to "Conflito / violência",
    )
    val knownCodes = choices.map { it.first }.toSet()
    var draft by remember(videoId, url) { mutableStateOf(emptySet<String>()) }
    var note by remember(videoId, url) { mutableStateOf("") }
    var busy by remember(videoId, url) { mutableStateOf(false) }
    var resultMessage by remember(videoId, url) { mutableStateOf<String?>(null) }
    var saved by remember(videoId, url) { mutableStateOf(false) }
    var pendingDecision by remember(videoId, url) { mutableStateOf<String?>(null) }
    suspend fun reloadLabels() {
        labels = null
        labelsUnavailable = false
        labelsError = null
        storedDraft = null
        try {
            val confirmed = viewModel.adminConfirmedVideoLabels(videoId, url)
            val manual = viewModel.adminGetVideoReviewDraft(videoId, url)
            storedDraft = manual
            labels = confirmed
            draft = (manual?.labels?.toSet() ?: confirmed).intersect(knownCodes)
            note = manual?.note.orEmpty()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            labelsUnavailable = true
            labelsError = adminReviewError(error, "classificações")
        }
    }
    suspend fun reloadCandidates() {
        candidateError = null
        candidates = null
        try {
            candidates = viewModel.adminVideoAiCandidates(videoId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            candidateError = adminReviewError(error, "pareceres da IA")
        }
    }
    LaunchedEffect(videoId, url) { reloadLabels(); reloadCandidates() }
    val canSave = !busy && labels != null && !labelsUnavailable && note.trim().length >= 5
    fun submit(hold: Boolean) {
        if (!canSave) return
        val requested = draft
        val justification = note.trim()
        busy = true
        saved = false
        resultMessage = null
        scope.launch {
            try {
                val id = viewModel.adminSaveVideoReviewDraft(videoId, url, requested, hold, justification)
                reloadLabels()
                saved = !labelsUnavailable && storedDraft?.id == id &&
                    storedDraft?.labels?.toSet() == requested && storedDraft?.note == justification &&
                    (hold || storedDraft?.viewerNotice == true)
                resultMessage = when {
                    saved && hold -> "Revisão manual salva. Publicação desativada pelo servidor."
                    saved -> "Revisão salva. Avisos da moderação disponibilizados para o feed."
                    else -> "Servidor recebeu a revisão, mas a releitura não confirmou este registro. Atualize antes de tentar novamente."
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                resultMessage = adminReviewError(error, "decisão de moderação") + " Nenhuma alteração foi confirmada como salva."
            } finally {
                busy = false
            }
        }
    }
    val player = remember(url, context) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(url))
            playWhenReady = false
            prepare()
        }
    }
    DisposableEffect(player, lifecycle) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) { failure = true }
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) player.pause()
        }
        player.addListener(listener)
        failure = player.playerError != null
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            player.removeListener(listener)
            player.release()
        }
    }
    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        title = { Text(caption, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AndroidView(
                    factory = { PlayerView(it).apply {
                        useController = true
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        setKeepContentOnPlayerReset(true)
                        this.player = player
                    } },
                    modifier = Modifier.fillMaxWidth().height(300.dp).background(Color.Black),
                    update = { it.player = player },
                )
                if (failure) {
                    Text("Não foi possível reproduzir este vídeo.", color = MaterialTheme.colorScheme.error)
                }
                Text("Pareceres da inteligência artificial", fontWeight = FontWeight.Bold)
                Text("Sugestões registradas para este vídeo. A versão do arquivo não foi revalidada; não são uma confirmação nem uma autorização de publicação.",
                    style = MaterialTheme.typography.bodySmall)
                when {
                    candidateError != null -> Text(candidateError.orEmpty(), color = MaterialTheme.colorScheme.error)
                    candidates == null -> Text("Consultando pareceres…")
                    candidates.orEmpty().isEmpty() -> Text("Nenhum parecer encontrado na consulta administrativa.")
                    else -> candidates.orEmpty().forEach { candidate ->
                        val suggestions = choices.filter { it.first in candidate.report.labels }.map { it.second }
                        Text("Análise: " + candidate.analyzedAt, style = MaterialTheme.typography.bodySmall)
                        Text(if (suggestions.isEmpty()) "Sem rótulos candidatos (não comprova segurança)."
                            else "Sugestões: " + suggestions.joinToString(", "))
                        if (candidate.report.needsReview) Text("Revisão humana necessária.", style = MaterialTheme.typography.bodySmall)
                        if (candidate.report.suggestTemporaryHide) Text("IA sugere desativação temporária.", color = MaterialTheme.colorScheme.error)
                    }
                }
                Text("Classificação manual", fontWeight = FontWeight.Bold)
                Text("Selecione os rótulos conforme as evidências. Ao salvar, os avisos não etários ficam disponíveis no feed; a justificativa permanece privada. Suspeita de IA não é comprovação de origem.",
                    style = MaterialTheme.typography.bodySmall)
                storedDraft?.let { Text("Última revisão manual: " + it.createdAt, style = MaterialTheme.typography.bodySmall) }
                choices.forEach { (code, title) ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(title, fontWeight = FontWeight.Medium)
                            Text(when {
                                labelsUnavailable -> "Indisponível"
                                labels == null -> "Consultando…"
                                storedDraft?.labels?.contains(code) == true -> "Marcado na revisão manual salva"
                                labels?.contains(code) == true -> "Rótulo público confirmado no servidor"
                                else -> "Sem marcação manual confirmada"
                            }, style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(checked = code in draft, enabled = !busy && labels != null && !labelsUnavailable,
                            onCheckedChange = { checked ->
                                draft = if (checked) draft + code else draft - code
                                saved = false
                                resultMessage = null
                            })
                    }
                }
                if (labelsUnavailable) {
                    Text(labelsError ?: "Não foi possível consultar as classificações.", color = MaterialTheme.colorScheme.error)
                }
                TextButton(enabled = !busy && (labels != null || labelsUnavailable), onClick = {
                    busy = true
                    scope.launch {
                        try { reloadLabels(); reloadCandidates(); saved = false; resultMessage = null }
                        finally { busy = false }
                    }
                }) {
                    Text("Atualizar classificações")
                }
                OutlinedTextField(value = note, onValueChange = { note = it.take(1000) },
                    enabled = !busy, label = { Text("Justificativa da revisão") }, modifier = Modifier.fillMaxWidth())
                Button(enabled = canSave, onClick = {
                    if ("age_18" in draft) pendingDecision = "adult_hold" else submit(false)
                }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (busy) "Salvando…" else if ("age_18" in draft) "Salvar +18 e desativar" else "Salvar e exibir avisos")
                }
                OutlinedButton(enabled = false, onClick = {}, modifier = Modifier.fillMaxWidth()) {
                    Text("Aprovar publicação")
                }
                OutlinedButton(enabled = canSave, onClick = { pendingDecision = "deactivate" }, modifier = Modifier.fillMaxWidth()) {
                    Text("Desativar publicação", color = MaterialTheme.colorScheme.error)
                }
                resultMessage?.let { Text(it, color = if (saved) Color(0xFF65D49B) else MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.bodySmall) }
                Text("A aprovação definitiva depende da integração segura do servidor. Marcar +18 mantém o vídeo desativado até existir reprodução restrita.",
                    style = MaterialTheme.typography.bodySmall)
                Text("Revisão administrativa. A reprodução não registra uma visualização no feed.",
                    style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(enabled = !busy, onClick = onClose) { Text("Fechar") } },
    )
    pendingDecision?.let { decision ->
        AlertDialog(onDismissRequest = { pendingDecision = null },
            title = { Text(if (decision == "adult_hold") "Salvar revisão +18 e desativar?" else "Desativar publicação?") },
            text = { Text("A revisão será salva de forma privada e a publicação será desativada no servidor. O arquivo de mídia não será apagado.") },
            confirmButton = { TextButton(onClick = { pendingDecision = null; submit(true) }) { Text("Confirmar") } },
            dismissButton = { TextButton(onClick = { pendingDecision = null }) { Text("Cancelar") } })
    }
}

internal fun adminReviewError(error: Throwable, resource: String): String {
    val message = backendFailureMessage(error, resource)
    val backend = error as? BackendFailure ?: return message
    val code = backend.code?.takeIf { it.matches(Regex("[A-Z0-9]{5,10}")) }
    val detail = listOfNotNull(backend.status?.let { "HTTP $it" }, code).joinToString(" / ")
    return if (detail.isBlank()) message else "$message (Diagnóstico: $detail)"
}

@Composable
private fun AdminMetricGrid(
    products: Int,
    videos: Int,
    users: Int,
    lives: Int,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AdminMetricCard(Modifier.weight(1f), Icons.Default.ShoppingBag, products.toString(), "Produtos")
            AdminMetricCard(Modifier.weight(1f), Icons.Default.VideoLibrary, videos.toString(), "Vídeos ativos")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AdminMetricCard(Modifier.weight(1f), Icons.Default.People, users.toString(), "Usuários")
            AdminMetricCard(Modifier.weight(1f), Icons.Default.Campaign, lives.toString(), "Lives ativas")
        }
    }
}

@Composable
private fun AdminMetricCard(
    modifier: Modifier,
    icon: ImageVector,
    value: String,
    label: String,
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = Color(0xFF111318)),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Box(
                Modifier
                    .size(34.dp)
                    .background(Color(0x22FF6A00), RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = Color(0xFFFF6A00), modifier = Modifier.size(18.dp))
            }
            Text(
                value,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(label, color = Color(0xFF9A9DA4), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun AdminSectionSelector(
    selected: String,
    onSelected: (String) -> Unit,
) {
    val sections = listOf(
        Triple("Visão geral", Icons.Default.Home, "overview"),
        Triple("Análise de empresas", Icons.Default.Storefront, "commercial"),
        Triple("Monetização", Icons.Default.MonetizationOn, "money"),
        Triple("Banners", Icons.Default.Image, "banners"),
        Triple("Presentes", Icons.Default.Image, "gifts"),
        Triple("Moderação", Icons.Default.VideoLibrary, "moderation"),
        Triple("Usuários", Icons.Default.People, "users"),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        sections.forEach { (label, icon, _) ->
            val active = selected == label
            Surface(
                modifier = Modifier.clickable { onSelected(label) },
                color = if (active) Color(0xFFFF6A00) else Color(0xFF111318),
                shape = RoundedCornerShape(14.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Icon(
                        icon,
                        null,
                        tint = if (active) Color.Black else Color.White,
                        modifier = Modifier.size(17.dp),
                    )
                    Text(
                        label,
                        color = if (active) Color.Black else Color.White,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminShortcutCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF111318)),
        shape = RoundedCornerShape(18.dp),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier
                    .size(42.dp)
                    .background(Color(0x22FF6A00), RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = Color(0xFFFF6A00))
            }
            Column(Modifier.weight(1f)) {
                Text(title, color = Color.White, fontWeight = FontWeight.Bold)
                Text(
                    subtitle,
                    color = Color(0xFF9A9DA4),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun AdminEmptyState(
    title: String,
    subtitle: String,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF111318)),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, color = Color.White, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Color(0xFF9A9DA4), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun CommercialReviewMetric(
    modifier: Modifier,
    value: Int,
    label: String,
    color: Color,
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = Color(0xFF111318)),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                value.toString(),
                color = color,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleLarge,
            )
            Text(label, color = Color(0xFF9A9DA4), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun CommercialAccountAdminCard(
    account: CommercialAccountApplication,
    documentCount: Int,
    onAnalyze: () -> Unit,
) {
    val status = account.status.lowercase()
    val statusColor = when (status) {
        "approved" -> Color(0xFF31D88B)
        "rejected" -> Color(0xFFFF7777)
        "suspended" -> Color(0xFFFFB24A)
        else -> Color(0xFFFFA347)
    }
    val statusLabel = when (status) {
        "approved" -> "APROVADA"
        "rejected" -> "NEGADA"
        "suspended" -> "SUSPENSA"
        else -> "EM ANÁLISE"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF111318)),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .background(Color(0x22FF6A00), RoundedCornerShape(13.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Storefront, null, tint = Color(0xFFFF6A00))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        account.companyName,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        account.segment?.takeIf { it.isNotBlank() } ?: account.accountType,
                        color = Color(0xFF9A9DA4),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Surface(
                    color = statusColor.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(50),
                ) {
                    Text(
                        statusLabel,
                        color = statusColor,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    )
                }
            }

            Text(
                "$documentCount documento(s) anexado(s) • enviada ${account.createdAt ?: "sem data"}",
                color = Color(0xFF777C84),
                style = MaterialTheme.typography.bodySmall,
            )

            if (status == "approved") {
                Text(
                    if (account.billingStatus.equals("active", ignoreCase = true)) {
                        "Pagamento confirmado • conta comercial ativa"
                    } else {
                        "Aguardando assinatura pela Google Play"
                    },
                    color = if (account.billingStatus.equals("active", ignoreCase = true)) {
                        Color(0xFF31D88B)
                    } else {
                        Color(0xFFFFA347)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                )
            }

            Button(
                onClick = onAnalyze,
                modifier = Modifier.fillMaxWidth(),
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = if (status == "pending") Color(0xFFFF6A00) else Color(0xFF22262C),
                    contentColor = if (status == "pending") Color.Black else Color.White,
                ),
                shape = RoundedCornerShape(13.dp),
            ) {
                Text(
                    if (status == "pending") "Analisar empresa" else "Ver análise",
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun CommercialAccountReviewDialog(
    account: CommercialAccountApplication,
    documents: List<CommercialAccountDocument>,
    onOpenDocument: (CommercialAccountDocument) -> Unit,
    onApprove: (String) -> Unit,
    onReject: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var note by remember(account.userId, account.reviewNote) {
        mutableStateOf(account.reviewNote.orEmpty())
    }
    val pending = account.status.equals("pending", ignoreCase = true)
    val requiredDocumentsReady =
        documents.any { it.kind == "responsible_id" } &&
            documents.any { it.kind == "activity_proof" }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Análise da empresa", fontWeight = FontWeight.Bold)
                Text(
                    account.companyName,
                    color = Color(0xFFFF6A00),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ReviewInfoLine("Tipo", account.accountType)
                ReviewInfoLine("Segmento", account.segment ?: "Não informado")
                ReviewInfoLine("CNPJ", account.cnpj?.takeIf { it.isNotBlank() } ?: "Não informado")
                ReviewInfoLine("Site", account.website?.takeIf { it.isNotBlank() } ?: "Não informado")
                ReviewInfoLine("Enviada em", account.createdAt ?: "Data indisponível")

                Text(
                    "Documentos",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 6.dp),
                )

                if (documents.isEmpty()) {
                    Text(
                        "Nenhum documento anexado. Não aprove este cadastro.",
                        color = Color(0xFFFF7777),
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    documents.sortedBy { it.kind }.forEach { document ->
                        CommercialReviewDocumentRow(
                            document = document,
                            onOpen = { onOpenDocument(document) },
                        )
                    }
                }

                if (!requiredDocumentsReady) {
                    Text(
                        "Faltam documentos obrigatórios: documento do responsável e comprovante da empresa/atividade.",
                        color = Color(0xFFFFA347),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(500) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Observação da análise") },
                    placeholder = { Text("Explique o motivo caso negue o pedido.") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                )

                account.billingStatus.takeIf { account.status == "approved" }?.let { billing ->
                    ReviewInfoLine(
                        "Pagamento",
                        if (billing.equals("active", ignoreCase = true)) {
                            "Ativo"
                        } else {
                            "Aguardando Google Play"
                        },
                    )
                }
            }
        },
        confirmButton = {
            if (pending) {
                Button(
                    onClick = { onApprove(note) },
                    enabled = requiredDocumentsReady,
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFFF6A00),
                        contentColor = Color.Black,
                    ),
                ) {
                    Text("Aprovar", fontWeight = FontWeight.Bold)
                }
            } else {
                TextButton(onClick = onDismiss) { Text("Fechar") }
            }
        },
        dismissButton = {
            if (pending) {
                TextButton(
                    onClick = { onReject(note) },
                    enabled = note.isNotBlank(),
                ) {
                    Text("Negar", color = Color(0xFFFF7777), fontWeight = FontWeight.Bold)
                }
            }
        },
    )
}

@Composable
private fun ReviewInfoLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            "$label:",
            color = Color(0xFF8F949C),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.width(92.dp),
        )
        Text(
            value,
            color = Color.White,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun CommercialReviewDocumentRow(
    document: CommercialAccountDocument,
    onOpen: () -> Unit,
) {
    val label = when (document.kind) {
        "responsible_id" -> "Documento do responsável"
        "activity_proof" -> "Comprovante da empresa/atividade"
        "address_proof" -> "Comprovante de endereço"
        else -> "Documento"
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF191C21)),
        shape = RoundedCornerShape(14.dp),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                Icons.Default.Security,
                null,
                tint = Color(0xFFFF6A00),
                modifier = Modifier.size(22.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(label, color = Color.White, fontWeight = FontWeight.Bold)
                Text(
                    document.fileName,
                    color = Color(0xFF9A9DA4),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            OutlinedButton(onClick = onOpen) {
                Text("Abrir")
            }
        }
    }
}

@Composable
private fun AdminPlanPricingCard(
    plan: SubscriptionPlan,
    saving: Boolean,
    onSave: (String, Double, Int, Int, Boolean) -> Unit,
) {
    var price by remember(plan.id, plan.priceBrl) {
        mutableStateOf(String.format(Locale.US, "%.2f", plan.priceBrl))
    }
    var slots by remember(plan.id, plan.slots) { mutableStateOf(plan.slots.toString()) }
    var days by remember(plan.id, plan.durationDays) {
        mutableStateOf((plan.durationDays ?: 30).toString())
    }
    var active by remember(plan.id, plan.isActive) { mutableStateOf(plan.isActive) }
    var localError by remember(plan.id) { mutableStateOf<String?>(null) }

    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(plan.name, fontWeight = FontWeight.Bold)
                    Text(
                        "Plano ${plan.code} • tier ${plan.tier}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = active, onCheckedChange = { active = it })
            }
            OutlinedTextField(
                value = price,
                onValueChange = { price = adminDecimalInput(it) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Preço do plano (R$)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = slots,
                    onValueChange = { slots = it.filter(Char::isDigit).take(5) },
                    modifier = Modifier.weight(1f),
                    label = { Text("Slots") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = days,
                    onValueChange = { days = it.filter(Char::isDigit).take(4) },
                    modifier = Modifier.weight(1f),
                    label = { Text("Dias") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                )
            }
            localError?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Button(
                onClick = {
                    val priceValue = parseAdminDecimal(price)
                    val slotsValue = slots.toIntOrNull()
                    val daysValue = days.toIntOrNull()
                    if (priceValue == null || priceValue < 0.0 ||
                        slotsValue == null || slotsValue < 0 ||
                        daysValue == null || daysValue < 1
                    ) {
                        localError = "Revise preço, slots e duração."
                    } else {
                        localError = null
                        onSave(plan.id, priceValue, slotsValue, daysValue, active)
                    }
                },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (saving) "Salvando…" else "Salvar plano")
            }
        }
    }
}

@Composable
private fun AdminMonetizationCard(
    setting: AdminMonetizationSetting,
    saving: Boolean,
    onSave: (String, Double) -> Unit,
) {
    val integerValue = setting.valueType == "integer"
    var value by remember(setting.key, setting.value) {
        mutableStateOf(
            if (integerValue) setting.value.toInt().toString()
            else String.format(Locale.US, "%.2f", setting.value),
        )
    }
    var localError by remember(setting.key) { mutableStateOf<String?>(null) }

    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text(setting.label, fontWeight = FontWeight.Bold)
            setting.description?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            OutlinedTextField(
                value = value,
                onValueChange = {
                    value = if (integerValue) it.filter(Char::isDigit).take(7) else adminDecimalInput(it)
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(if (integerValue) "Quantidade" else "Valor (R$)") },
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (integerValue) KeyboardType.Number else KeyboardType.Decimal,
                ),
                singleLine = true,
            )
            localError?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            OutlinedButton(
                onClick = {
                    val parsed = if (integerValue) value.toIntOrNull()?.toDouble() else parseAdminDecimal(value)
                    if (parsed == null || parsed < 0.0) {
                        localError = "Informe um valor válido."
                    } else {
                        localError = null
                        onSave(setting.key, parsed)
                    }
                },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (saving) "Salvando…" else "Atualizar valor")
            }
        }
    }
}

private fun adminDecimalInput(raw: String): String =
    raw.filter { it.isDigit() || it == ',' || it == '.' }.take(12)

private fun parseAdminDecimal(raw: String): Double? =
    raw.trim().replace(',', '.').toDoubleOrNull()
