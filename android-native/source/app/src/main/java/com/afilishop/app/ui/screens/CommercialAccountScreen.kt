package com.afilishop.app.ui.screens

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.afilishop.app.R
import com.afilishop.app.data.PlayBillingManager
import com.afilishop.app.data.PlayBillingSkus
import com.afilishop.app.model.CommercialAccountDocument
import com.afilishop.app.model.SitePresentation
import com.afilishop.app.ui.AfiliShopViewModel
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val CommercialOrange = Color(0xFFFF6500)
private val CommercialOrangeDark = Color(0xFFB83D00)
private val CommercialSurface = Color(0xFF111111)
private val CommercialSurfaceAlt = Color(0xFF181818)
private val CommercialMuted = Color(0xFF9A9A9A)
private val CommercialGreen = Color(0xFF22E58A)

private val CommercialColors = darkColorScheme(
    primary = CommercialOrange,
    onPrimary = Color.Black,
    background = Color.Black,
    surface = CommercialSurface,
    surfaceVariant = CommercialSurfaceAlt,
    onBackground = Color.White,
    onSurface = Color.White,
    onSurfaceVariant = Color(0xFFB6B6B6),
    outline = Color(0xFF343434),
)

private enum class CommercialStatus { INACTIVE, PENDING, APPROVED }
private enum class CommercialPage { HOME, FORM, PENDING, APPROVED, DASHBOARD, CAMPAIGN }

private data class CommercialApplication(
    val accountType: String = "Empresa / Loja",
    val companyName: String = "",
    val cnpj: String = "",
    val website: String = "",
    val segment: String = "",
    val requestedAt: String = "",
)

private data class LocalCampaign(
    val title: String,
    val objective: String,
    val budget: Double,
    val estimatedViews: Int,
    val status: String = "Rascunho",
)

/**
 * Persistência local segura do fluxo visual. O status APPROVED está preparado
 * para ser sincronizado pelo backend/admin depois; o cliente nunca se autoaprova.
 */
private class CommercialAccountStore(context: Context, userId: String) {
    private val prefs = context.applicationContext.getSharedPreferences(
        "afilishop_commercial_${userId.ifBlank { "anonymous" }}",
        Context.MODE_PRIVATE,
    )

    fun status(): CommercialStatus = runCatching {
        CommercialStatus.valueOf(prefs.getString("status", null) ?: CommercialStatus.INACTIVE.name)
    }.getOrDefault(CommercialStatus.INACTIVE)

    fun application(): CommercialApplication = CommercialApplication(
        accountType = prefs.getString("account_type", "Empresa / Loja").orEmpty(),
        companyName = prefs.getString("company_name", "").orEmpty(),
        cnpj = prefs.getString("cnpj", "").orEmpty(),
        website = prefs.getString("website", "").orEmpty(),
        segment = prefs.getString("segment", "").orEmpty(),
        requestedAt = prefs.getString("requested_at", "").orEmpty(),
    )

    fun submit(application: CommercialApplication) {
        prefs.edit()
            .putString("status", CommercialStatus.PENDING.name)
            .putString("account_type", application.accountType)
            .putString("company_name", application.companyName)
            .putString("cnpj", application.cnpj)
            .putString("website", application.website)
            .putString("segment", application.segment)
            .putString("requested_at", application.requestedAt)
            .apply()
    }

    fun balance(): Double = prefs.getString("balance", "0")?.toDoubleOrNull() ?: 0.0

    fun campaigns(): List<LocalCampaign> {
        val raw = prefs.getString("campaigns", "").orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split("\n").mapNotNull { row ->
            val parts = row.split("|")
            if (parts.size != 5) return@mapNotNull null
            LocalCampaign(
                title = parts[0],
                objective = parts[1],
                budget = parts[2].toDoubleOrNull() ?: return@mapNotNull null,
                estimatedViews = parts[3].toIntOrNull() ?: return@mapNotNull null,
                status = parts[4],
            )
        }
    }

    fun saveCampaigns(campaigns: List<LocalCampaign>) {
        val raw = campaigns.joinToString("\n") {
            listOf(it.title, it.objective, it.budget.toString(), it.estimatedViews.toString(), it.status)
                .joinToString("|")
        }
        prefs.edit().putString("campaigns", raw).apply()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommercialAccountScreen(
    viewModel: AfiliShopViewModel,
    userId: String,
    padding: PaddingValues,
    pricing: SitePresentation,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val store = remember(userId) { CommercialAccountStore(context, userId) }
    val snackbar = remember { SnackbarHostState() }
    var pendingMessage by remember { mutableStateOf<String?>(null) }
    var status by remember(userId) { mutableStateOf(store.status()) }
    var application by remember(userId) { mutableStateOf(store.application()) }
    var playPrice by remember { mutableStateOf<String?>(null) }
    var playProductAvailable by remember { mutableStateOf(false) }

    val billingManager = remember {
        PlayBillingManager(context) { sku, purchaseToken, acknowledge ->
            if (sku == PlayBillingSkus.COMMERCIAL_MONTHLY) {
                viewModel.activateCommercialPlayBilling(sku, purchaseToken, acknowledge)
            }
        }
    }

    DisposableEffect(billingManager) {
        onDispose { billingManager.close() }
    }

    LaunchedEffect(userId) {
        viewModel.loadCommercialAccount()
    }
    var page by rememberSaveable(userId) {
        mutableStateOf(
            when (status) {
                CommercialStatus.INACTIVE -> CommercialPage.HOME
                CommercialStatus.PENDING -> CommercialPage.PENDING
                CommercialStatus.APPROVED -> CommercialPage.DASHBOARD
            },
        )
    }

    fun goBack() {
        when (page) {
            CommercialPage.HOME,
            CommercialPage.PENDING,
            CommercialPage.APPROVED,
            CommercialPage.DASHBOARD -> onBack()
            CommercialPage.FORM -> page = CommercialPage.HOME
            CommercialPage.CAMPAIGN -> page = CommercialPage.DASHBOARD
        }
    }

    MaterialTheme(colorScheme = CommercialColors) {
        Scaffold(
            modifier = Modifier.padding(padding),
            containerColor = Color.Black,
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            when (page) {
                                CommercialPage.DASHBOARD -> "Painel comercial"
                                CommercialPage.CAMPAIGN -> "Criar campanha"
                                else -> "Conta comercial"
                            },
                            fontWeight = FontWeight.Black,
                            fontSize = if (page == CommercialPage.HOME) 26.sp else 22.sp,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = ::goBack) {
                            Icon(Icons.Default.ArrowBack, "Voltar")
                        }
                    },
                    actions = {
                        if (page == CommercialPage.DASHBOARD) {
                            IconButton(onClick = {
                                // Mantém o painel enxuto; configurações comerciais
                                // serão ampliadas junto do backend de anúncios.
                            }) {
                                Icon(Icons.Default.Settings, "Configurações comerciais")
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Black,
                        titleContentColor = Color.White,
                        navigationIconContentColor = Color.White,
                        actionIconContentColor = Color.White,
                    ),
                )
            },
        ) { inner ->
            when (page) {
                CommercialPage.HOME -> CommercialIntro(
                    modifier = Modifier.padding(inner),
                    onActivate = { page = CommercialPage.FORM },
                )
                CommercialPage.FORM -> CommercialApplicationForm(
                    modifier = Modifier.padding(inner),
                    initial = application,
                    documents = state.commercialDocuments,
                    submitting = state.isCommercialAccountLoading,
                    documentUploading = state.isCommercialDocumentUploading,
                    message = state.commercialAccountMessage,
                    onUploadDocument = viewModel::uploadCommercialDocument,
                    onSubmit = { submitted ->
                        application = submitted
                        viewModel.submitCommercialAccount(
                            accountType = submitted.accountType,
                            companyName = submitted.companyName,
                            cnpj = submitted.cnpj,
                            website = submitted.website,
                            segment = submitted.segment,
                        )
                    },
                )
                CommercialPage.PENDING -> CommercialPending(
                    modifier = Modifier.padding(inner),
                    application = application,
                    refreshing = state.isCommercialAccountLoading,
                    onRefresh = viewModel::loadCommercialAccount,
                    onDone = onBack,
                )
                CommercialPage.APPROVED -> CommercialApproved(
                    modifier = Modifier.padding(inner),
                    monthlyPrice = pricing.commercialMonthlyPriceBrl,
                    playPrice = playPrice,
                    playAvailable = playProductAvailable,
                    loading = state.isCommercialAccountLoading,
                    message = state.commercialAccountMessage,
                    onPay = {
                        val activity = context as? Activity
                        if (activity == null) {
                            pendingMessage = "Não foi possível abrir o pagamento neste dispositivo."
                        } else if (!playProductAvailable) {
                            pendingMessage = "A assinatura comercial ainda não foi publicada na Play Console. O fluxo já está preparado para o produto conta_comercial_monthly."
                        } else {
                            val code = billingManager.launchSubscription(
                                activity,
                                PlayBillingSkus.COMMERCIAL_MONTHLY,
                            )
                            if (code != com.android.billingclient.api.BillingClient.BillingResponseCode.OK) {
                                pendingMessage = "A Google Play não conseguiu iniciar o pagamento (código $code)."
                            }
                        }
                    },
                    onProfile = onBack,
                )
                CommercialPage.DASHBOARD -> CommercialDashboard(
                    modifier = Modifier.padding(inner),
                    balance = store.balance(),
                    campaigns = store.campaigns(),
                    onCreateCampaign = { page = CommercialPage.CAMPAIGN },
                    onAddBalance = {
                        pendingMessage = "O saldo comercial será recarregado pelo checkout de anúncios; nenhum valor foi adicionado sem pagamento."
                    },
                )
                CommercialPage.CAMPAIGN -> CommercialCampaignComposer(
                    modifier = Modifier.padding(inner),
                    balance = store.balance(),
                    qualifiedViewPrice = pricing.commercialQualifiedViewPriceBrl,
                    minCampaignBudget = pricing.commercialMinCampaignBudgetBrl,
                    onCreate = { campaign ->
                        val updated = listOf(campaign) + store.campaigns()
                        store.saveCampaigns(updated)
                        page = CommercialPage.DASHBOARD
                    },
                    onNeedBalance = {
                        pendingMessage = "Adicione saldo comercial antes de ativar a campanha."
                    },
                )
            }
        }
    }

    // O banco é a fonte de verdade: solicitação -> análise do ADM -> aprovação ->
    // pagamento Google Play -> painel comercial.
    LaunchedEffect(
        state.commercialAccount?.status,
        state.commercialAccount?.billingStatus,
        state.commercialAccount?.billingExpiresAt,
    ) {
        val remote = state.commercialAccount
        if (remote == null) {
            status = CommercialStatus.INACTIVE
            page = CommercialPage.HOME
            return@LaunchedEffect
        }

        application = CommercialApplication(
            accountType = remote.accountType,
            companyName = remote.companyName,
            cnpj = remote.cnpj.orEmpty(),
            website = remote.website.orEmpty(),
            segment = remote.segment.orEmpty(),
            requestedAt = remote.createdAt.orEmpty(),
        )

        when (remote.status.lowercase()) {
            "pending" -> {
                store.submit(application)
                status = CommercialStatus.PENDING
                page = CommercialPage.PENDING
            }
            "rejected" -> {
                status = CommercialStatus.INACTIVE
                page = CommercialPage.FORM
                pendingMessage = remote.reviewNote?.takeIf { it.isNotBlank() }
                    ?: "A solicitação precisa ser revisada antes de ser enviada novamente."
            }
            "approved" -> {
                val expiresAt = remote.billingExpiresAt
                    ?.let { runCatching { java.time.Instant.parse(it) }.getOrNull() }
                val billingActive = remote.billingStatus.equals("active", ignoreCase = true) &&
                    (expiresAt == null || expiresAt.isAfter(java.time.Instant.now()))
                status = CommercialStatus.APPROVED
                page = if (billingActive) CommercialPage.DASHBOARD else CommercialPage.APPROVED
            }
        }
    }

    LaunchedEffect(state.commercialAccount?.status, state.commercialAccount?.billingStatus) {
        val remote = state.commercialAccount
        if (remote != null &&
            remote.status.equals("approved", ignoreCase = true) &&
            !remote.billingStatus.equals("active", ignoreCase = true)
        ) {
            billingManager.querySubscriptions(listOf(PlayBillingSkus.COMMERCIAL_MONTHLY)) { details ->
                val product = details.firstOrNull { it.productId == PlayBillingSkus.COMMERCIAL_MONTHLY }
                playProductAvailable = product != null
                playPrice = product
                    ?.subscriptionOfferDetails
                    ?.firstOrNull()
                    ?.pricingPhases
                    ?.pricingPhaseList
                    ?.firstOrNull()
                    ?.formattedPrice
            }
        }
    }

    LaunchedEffect(state.commercialAccountMessage) {
        state.commercialAccountMessage?.takeIf { it.isNotBlank() }?.let {
            snackbar.showSnackbar(it)
        }
    }

    LaunchedEffect(pendingMessage) {
        val message = pendingMessage ?: return@LaunchedEffect
        snackbar.showSnackbar(message)
        pendingMessage = null
    }
}

@Composable
private fun CommercialIntro(
    modifier: Modifier,
    onActivate: () -> Unit,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
        contentPadding = PaddingValues(
            start = 22.dp,
            end = 22.dp,
            top = 4.dp,
            bottom = 28.dp,
        ),
    ) {
        item {
            Image(
                painter = painterResource(R.drawable.commercial_bag_growth),
                contentDescription = "Sacola laranja com seta de crescimento",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(244.dp),
                contentScale = ContentScale.Fit,
            )
        }

        item {
            Text(
                "Venda mais com\nanúncios no AfiliShop",
                color = Color.White,
                fontWeight = FontWeight.Black,
                fontSize = 32.sp,
                lineHeight = 36.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "Ative sua conta comercial e\nimpulsione seus produtos com\nanúncios no feed.",
                color = Color(0xFFC2C2C2),
                fontSize = 18.sp,
                lineHeight = 24.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
            )
        }

        item {
            Spacer(Modifier.height(28.dp))
            Column(
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                CommercialBenefit(
                    icon = Icons.Default.Groups,
                    title = "Crie campanhas\nde forma simples",
                )
                CommercialBenefit(
                    icon = Icons.Default.TrendingUp,
                    title = "Aumente suas vendas",
                )
                CommercialBenefit(
                    icon = Icons.Default.QueryStats,
                    title = "Acompanhe resultados\nem tempo real",
                )
            }
        }

        item {
            Spacer(Modifier.height(30.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .background(
                        brush = Brush.horizontalGradient(
                            listOf(
                                Color(0xFFFF5B00),
                                Color(0xFFFF7900),
                                Color(0xFFFF6500),
                            ),
                        ),
                        shape = RoundedCornerShape(18.dp),
                    )
                    .border(
                        width = 1.dp,
                        color = Color(0xFFFF9A4A),
                        shape = RoundedCornerShape(18.dp),
                    )
                    .clickable(onClick = onActivate),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "Ativar conta comercial",
                    color = Color.Black,
                    fontWeight = FontWeight.Black,
                    fontSize = 18.sp,
                )
            }
        }
    }
}

@Composable
private fun CommercialBenefit(
    icon: ImageVector,
    title: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(60.dp)
                .border(
                    width = 2.dp,
                    color = CommercialOrange,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = Color(0xFFFF7B2B),
                modifier = Modifier.size(29.dp),
            )
        }
        Text(
            title,
            color = Color.White,
            fontSize = 21.sp,
            lineHeight = 25.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .weight(1f)
                .padding(start = 24.dp),
        )
    }
}

@Composable
private fun CommercialApplicationForm(
    modifier: Modifier,
    initial: CommercialApplication,
    documents: List<CommercialAccountDocument>,
    submitting: Boolean,
    documentUploading: Boolean,
    message: String?,
    onUploadDocument: (String, Uri, String, String, Long) -> Unit,
    onSubmit: (CommercialApplication) -> Unit,
) {
    var accountType by rememberSaveable { mutableStateOf(initial.accountType) }
    var companyName by rememberSaveable { mutableStateOf(initial.companyName) }
    var cnpj by rememberSaveable { mutableStateOf(initial.cnpj) }
    var website by rememberSaveable { mutableStateOf(initial.website) }
    var segment by rememberSaveable { mutableStateOf(initial.segment) }
    val context = LocalContext.current
    var pendingDocumentKind by remember { mutableStateOf<String?>(null) }
    var uploadingDocumentKind by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(documentUploading) {
        if (!documentUploading) uploadingDocumentKind = null
    }

    val responsibleDocument = documents.firstOrNull { it.kind == "responsible_id" }
    val activityDocument = documents.firstOrNull { it.kind == "activity_proof" }
    val addressDocument = documents.firstOrNull { it.kind == "address_proof" }
    val requiredDocumentsReady = responsibleDocument != null && activityDocument != null

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val kind = pendingDocumentKind
        pendingDocumentKind = null
        if (uri == null || kind == null) return@rememberLauncherForActivityResult
        uploadingDocumentKind = kind

        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }

        var fileName = "documento"
        var sizeBytes = 0L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIndex >= 0 && !cursor.isNull(nameIndex)) {
                        fileName = cursor.getString(nameIndex)
                    }
                    if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                        sizeBytes = cursor.getLong(sizeIndex)
                    }
                }
            }
        }
        if (sizeBytes <= 0L) {
            sizeBytes = runCatching {
                context.contentResolver.openAssetFileDescriptor(uri, "r")
                    ?.use { descriptor -> descriptor.length.coerceAtLeast(0L) }
            }.getOrNull() ?: 0L
        }
        val contentType = context.contentResolver.getType(uri)
            ?: when (fileName.substringAfterLast('.', "").lowercase()) {
                "pdf" -> "application/pdf"
                "png" -> "image/png"
                "webp" -> "image/webp"
                else -> "image/jpeg"
            }

        onUploadDocument(kind, uri, fileName, contentType, sizeBytes)
    }

    fun pickDocument(kind: String) {
        if (documentUploading) return
        pendingDocumentKind = kind
        documentPicker.launch(
            arrayOf(
                "application/pdf",
                "image/jpeg",
                "image/png",
                "image/webp",
            ),
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().background(Color.Black),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { Text("Tipo de conta", fontWeight = FontWeight.Black) }
        item {
            AccountTypeCard(
                icon = Icons.Default.Storefront,
                title = "Empresa / Loja",
                subtitle = "Para marcas, lojas e empresas",
                selected = accountType == "Empresa / Loja",
            ) { accountType = "Empresa / Loja" }
        }
        item {
            AccountTypeCard(
                icon = Icons.Default.Person,
                title = "Criador de conteúdo",
                subtitle = "Para influenciadores e produtores",
                selected = accountType == "Criador de conteúdo",
            ) { accountType = "Criador de conteúdo" }
        }
        item {
            Text("Informações da empresa", fontWeight = FontWeight.Black, modifier = Modifier.padding(top = 8.dp))
        }
        item {
            OutlinedTextField(
                value = companyName,
                onValueChange = { companyName = it.take(80) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Nome da empresa") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
            )
        }
        item {
            OutlinedTextField(
                value = cnpj,
                onValueChange = { cnpj = it.filter(Char::isDigit).take(14) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("CNPJ (opcional)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
            )
        }
        item {
            OutlinedTextField(
                value = website,
                onValueChange = { website = it.take(180) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Site ou link da loja (opcional)") },
                placeholder = { Text("https://") },
                leadingIcon = { Icon(Icons.Default.Link, null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
            )
        }
        item {
            OutlinedTextField(
                value = segment,
                onValueChange = { segment = it.take(60) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Segmento") },
                placeholder = { Text("Ex.: E-commerce, Moda, Beleza") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
            )
        }
        item {
            Text(
                "Documentos para análise",
                fontWeight = FontWeight.Black,
                modifier = Modifier.padding(top = 8.dp),
            )
            Text(
                "PDF, JPG, PNG ou WebP • até 10 MB por arquivo. Os documentos ficam privados e só podem ser vistos por você e pela administração.",
                color = CommercialMuted,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        item {
            CommercialDocumentUploadCard(
                title = "Documento do responsável",
                subtitle = "RG, CNH ou documento oficial com foto",
                required = true,
                document = responsibleDocument,
                uploading = documentUploading && uploadingDocumentKind == "responsible_id",
                onClick = { pickDocument("responsible_id") },
            )
        }
        item {
            CommercialDocumentUploadCard(
                title = "Comprovante da empresa/atividade",
                subtitle = "Cartão CNPJ, contrato social, MEI ou comprovante da atividade",
                required = true,
                document = activityDocument,
                uploading = documentUploading && uploadingDocumentKind == "activity_proof",
                onClick = { pickDocument("activity_proof") },
            )
        }
        item {
            CommercialDocumentUploadCard(
                title = "Comprovante de endereço",
                subtitle = "Opcional • conta ou documento recente",
                required = false,
                document = addressDocument,
                uploading = documentUploading && uploadingDocumentKind == "address_proof",
                onClick = { pickDocument("address_proof") },
            )
        }
        item {
            Surface(
                color = CommercialSurfaceAlt,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Default.Info, null, tint = CommercialOrange, modifier = Modifier.size(20.dp))
                    Text(
                        if (requiredDocumentsReady) {
                            "Tudo certo com os anexos. Revise seus dados e envie quando estiver pronto; você será avisado assim que a análise terminar."
                        } else {
                            "Falta pouco. Anexe os dois documentos marcados como obrigatórios e, depois, você poderá enviar sua solicitação para análise."
                        },
                        color = CommercialMuted,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(start = 10.dp),
                    )
                }
            }
        }
        item {
            Button(
                onClick = {
                    val date = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt", "BR")).format(Date())
                    onSubmit(
                        CommercialApplication(
                            accountType = accountType,
                            companyName = companyName.trim(),
                            cnpj = cnpj,
                            website = website.trim(),
                            segment = segment.trim(),
                            requestedAt = date,
                        ),
                    )
                },
                enabled = !submitting &&
                    !documentUploading &&
                    companyName.isNotBlank() &&
                    segment.isNotBlank() &&
                    requiredDocumentsReady,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = CommercialOrange),
            ) {
                Icon(Icons.Default.Send, null)
                Text(
                    if (submitting) "Enviando…" else "Enviar para análise",
                    modifier = Modifier.padding(start = 8.dp),
                    fontWeight = FontWeight.Black,
                )
            }
        }
        message?.takeIf { it.isNotBlank() }?.let { statusMessage ->
            item {
                Text(
                    statusMessage,
                    color = if (statusMessage.contains("não", ignoreCase = true)) {
                        Color(0xFFFF8A8A)
                    } else {
                        CommercialMuted
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun CommercialDocumentUploadCard(
    title: String,
    subtitle: String,
    required: Boolean,
    document: CommercialAccountDocument?,
    uploading: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !uploading, onClick = onClick)
            .border(
                width = 1.dp,
                color = if (document != null) CommercialGreen.copy(alpha = 0.65f) else Color(0xFF333333),
                shape = RoundedCornerShape(16.dp),
            ),
        color = CommercialSurface,
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(
                        if (document != null) CommercialGreen.copy(alpha = 0.10f)
                        else CommercialOrange.copy(alpha = 0.10f),
                        RoundedCornerShape(13.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (document != null) Icons.Default.Check else Icons.Default.Description,
                    contentDescription = null,
                    tint = if (document != null) CommercialGreen else CommercialOrange,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    title,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (required) {
                    Surface(
                        color = CommercialOrange.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(50),
                    ) {
                        Text(
                            "Obrigatório",
                            color = CommercialOrange,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                }
                Text(
                    when {
                        uploading -> "Enviando com segurança…"
                        document != null -> document.fileName
                        else -> subtitle
                    },
                    color = if (document != null) Color(0xFFB9EFD5) else CommercialMuted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                if (document != null) "Trocar" else "Enviar",
                color = CommercialOrange,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun AccountTypeCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .border(
                1.dp,
                if (selected) CommercialOrange else Color(0xFF333333),
                RoundedCornerShape(16.dp),
            ),
        color = CommercialSurface,
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(
            Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(40.dp)
                    .background(if (selected) CommercialOrange.copy(alpha = 0.16f) else CommercialSurfaceAlt, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = if (selected) CommercialOrange else Color.LightGray)
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(title, fontWeight = FontWeight.Bold)
                Text(subtitle, color = CommercialMuted, style = MaterialTheme.typography.bodySmall)
            }
            RadioButton(selected = selected, onClick = onClick)
        }
    }
}

@Composable
private fun CommercialPending(
    modifier: Modifier,
    application: CommercialApplication,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onDone: () -> Unit,
) {
    Column(
        modifier = modifier.fillMaxSize().background(Color.Black).padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(28.dp))
        Box(
            Modifier.size(92.dp).background(CommercialOrange.copy(alpha = 0.10f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.Schedule, null, tint = CommercialOrange, modifier = Modifier.size(52.dp))
        }
        Text(
            "Solicitação enviada!",
            fontWeight = FontWeight.Black,
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(top = 22.dp),
        )
        Text(
            "Estamos analisando suas informações.\nIsso pode levar até 24 horas.\nVocê será notificado no app.",
            color = CommercialMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 10.dp),
        )

        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 34.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            TimelineStep(true, "Solicitação enviada", application.requestedAt.ifBlank { "Agora" })
            TimelineStep(true, "Documentos recebidos", "O cadastro entrou na fila Análise de empresas.")
            TimelineStep(false, "Revisão do administrador", "Dados e documentos serão aprovados ou negados.")
            TimelineStep(false, "Pagamento Google Play", "Liberado somente depois da aprovação.")
            TimelineStep(false, "Conta comercial ativada", "O painel e os anúncios são liberados após o pagamento confirmado.")
        }

        Spacer(Modifier.weight(1f))
        OutlinedButton(
            onClick = onRefresh,
            enabled = !refreshing,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(16.dp),
        ) {
            Text(if (refreshing) "Verificando…" else "Verificar status")
        }
        Button(
            onClick = onDone,
            modifier = Modifier.fillMaxWidth().height(54.dp).padding(top = 8.dp),
            colors = ButtonDefaults.buttonColors(containerColor = CommercialSurfaceAlt),
            shape = RoundedCornerShape(16.dp),
        ) {
            Text("Entendi", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun TimelineStep(done: Boolean, title: String, subtitle: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            Modifier.size(34.dp)
                .background(if (done) CommercialOrange else Color(0xFF252525), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (done) Icons.Default.Check else Icons.Default.ChevronRight,
                null,
                tint = if (done) Color.Black else Color(0xFF666666),
                modifier = Modifier.size(18.dp),
            )
        }
        Column(Modifier.padding(start = 12.dp)) {
            Text(title, fontWeight = FontWeight.Bold, color = if (done) Color.White else Color(0xFF777777))
            Text(subtitle, color = CommercialMuted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun CommercialApproved(
    modifier: Modifier,
    monthlyPrice: Double,
    playPrice: String?,
    playAvailable: Boolean,
    loading: Boolean,
    message: String?,
    onPay: () -> Unit,
    onProfile: () -> Unit,
) {
    val money = remember { NumberFormat.getCurrencyInstance(Locale("pt", "BR")) }
    Column(
        modifier = modifier.fillMaxSize().background(Color.Black).padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier.size(104.dp)
                .background(CommercialGreen.copy(alpha = 0.08f), CircleShape)
                .border(2.dp, CommercialGreen, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.Check, null, tint = CommercialGreen, modifier = Modifier.size(58.dp))
        }
        Text(
            "Conta comercial aprovada!",
            fontWeight = FontWeight.Black,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 24.dp),
        )
        Text(
            "A análise foi concluída. Para liberar anúncios e o painel comercial, finalize a assinatura pela Google Play.",
            color = CommercialMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 10.dp),
        )

        Surface(
            color = CommercialSurface,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Assinatura comercial", color = CommercialMuted)
                Text(
                    playPrice ?: "${money.format(monthlyPrice)}/mês",
                    fontWeight = FontWeight.Black,
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    if (playAvailable) {
                        "Pagamento protegido pela Google Play. A ativação só acontece depois da validação do purchase token no servidor."
                    } else {
                        "Produto preparado: conta_comercial_monthly. Assim que ele for criado e ativado na Play Console, este botão passa a abrir o checkout automaticamente."
                    },
                    color = CommercialMuted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        Button(
            onClick = onPay,
            enabled = !loading && playAvailable,
            modifier = Modifier.fillMaxWidth().height(56.dp).padding(top = 14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = CommercialOrange),
            shape = RoundedCornerShape(16.dp),
        ) {
            Text(
                when {
                    loading -> "Validando…"
                    playAvailable -> "Assinar pela Google Play"
                    else -> "Aguardando Play Console"
                },
                fontWeight = FontWeight.Black,
            )
        }

        message?.takeIf { it.isNotBlank() }?.let {
            Text(
                it,
                color = CommercialMuted,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 10.dp),
            )
        }

        OutlinedButton(
            onClick = onProfile,
            modifier = Modifier.fillMaxWidth().height(54.dp).padding(top = 8.dp),
            shape = RoundedCornerShape(16.dp),
        ) {
            Text("Voltar para o perfil")
        }
    }
}

@Composable
private fun CommercialDashboard(
    modifier: Modifier,
    balance: Double,
    campaigns: List<LocalCampaign>,
    onCreateCampaign: () -> Unit,
    onAddBalance: () -> Unit,
) {
    val money = remember { NumberFormat.getCurrencyInstance(Locale("pt", "BR")) }
    val spent = campaigns.filter { it.status != "Rascunho" }.sumOf { it.budget }
    val totalViews = campaigns.sumOf { it.estimatedViews }

    LazyColumn(
        modifier = modifier.fillMaxSize().background(Color.Black),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CommercialSurface),
                shape = RoundedCornerShape(20.dp),
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("Saldo de anúncios", color = CommercialMuted)
                    Text(
                        money.format(balance),
                        fontWeight = FontWeight.Black,
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Button(
                        onClick = onAddBalance,
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = CommercialOrange),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Default.AccountBalanceWallet, null)
                        Text("Adicionar saldo", modifier = Modifier.padding(start = 8.dp), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                DashboardShortcut(Icons.Default.Add, "Nova\ncampanha", Modifier.weight(1f), onCreateCampaign)
                DashboardShortcut(Icons.Default.Description, "Minhas\ncampanhas", Modifier.weight(1f)) {}
                DashboardShortcut(Icons.Default.BarChart, "Relatórios", Modifier.weight(1f)) {}
            }
        }
        item {
            Text("Visão geral", fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricCard("Visualizações", totalViews.toString(), Modifier.weight(1f))
                MetricCard("Cliques", "0", Modifier.weight(1f))
                MetricCard("Conversões", "0", Modifier.weight(1f))
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Campanhas recentes", fontWeight = FontWeight.Black)
                TextButton(onClick = {}) { Text("Ver todas") }
            }
        }
        if (campaigns.isEmpty()) {
            item {
                Surface(color = CommercialSurface, shape = RoundedCornerShape(18.dp)) {
                    Column(
                        Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(Icons.Default.Campaign, null, tint = CommercialOrange, modifier = Modifier.size(34.dp))
                        Text("Nenhuma campanha ainda", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                        Text(
                            "Crie sua primeira campanha para anunciar no feed.",
                            color = CommercialMuted,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        } else {
            items(campaigns.take(5)) { campaign ->
                CampaignRow(campaign, money)
            }
        }
        item {
            Text(
                "Total gasto: ${money.format(spent)}",
                color = CommercialMuted,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun DashboardShortcut(
    icon: ImageVector,
    text: String,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        color = CommercialSurface,
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            Modifier.padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(icon, null, tint = CommercialOrange, modifier = Modifier.size(24.dp))
            Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun MetricCard(label: String, value: String, modifier: Modifier) {
    Surface(modifier = modifier, color = CommercialSurface, shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(12.dp)) {
            Text(label, color = CommercialMuted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            Text(value, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun CampaignRow(campaign: LocalCampaign, money: NumberFormat) {
    Surface(color = CommercialSurface, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(46.dp).background(CommercialOrange.copy(alpha = 0.12f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Campaign, null, tint = CommercialOrange)
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(campaign.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(campaign.status, color = CommercialMuted, style = MaterialTheme.typography.bodySmall)
                Text(
                    "${money.format(campaign.budget)} • ${campaign.estimatedViews} visualizações estimadas",
                    color = CommercialMuted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun CommercialCampaignComposer(
    modifier: Modifier,
    balance: Double,
    qualifiedViewPrice: Double,
    minCampaignBudget: Double,
    onCreate: (LocalCampaign) -> Unit,
    onNeedBalance: () -> Unit,
) {
    val safeViewPrice = qualifiedViewPrice.coerceAtLeast(0.001)
    val safeMinBudget = minCampaignBudget.coerceAtLeast(1.0)
    var objective by rememberSaveable { mutableStateOf("Mais visualizações") }
    var budget by rememberSaveable(safeMinBudget) { mutableDoubleStateOf(safeMinBudget) }
    var title by rememberSaveable { mutableStateOf("Minha campanha") }
    val estimate = (budget / safeViewPrice).roundToInt()
    val budgetOptions = remember(safeMinBudget) {
        listOf(safeMinBudget, safeMinBudget * 2.5, safeMinBudget * 5.0)
            .map { kotlin.math.round(it * 100.0) / 100.0 }
            .distinct()
    }
    val money = remember { NumberFormat.getCurrencyInstance(Locale("pt", "BR")) }

    LazyColumn(
        modifier = modifier.fillMaxSize().background(Color.Black),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(60) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Nome da campanha") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
            )
        }
        item { Text("Objetivo", fontWeight = FontWeight.Black) }
        item {
            ObjectiveCard(
                Icons.Default.Visibility,
                "Mais visualizações",
                "Apareça para mais pessoas",
                objective == "Mais visualizações",
            ) { objective = "Mais visualizações" }
        }
        item {
            ObjectiveCard(
                Icons.Default.Link,
                "Mais cliques no produto",
                "Leve pessoas para o seu link",
                objective == "Mais cliques no produto",
            ) { objective = "Mais cliques no produto" }
        }
        item {
            ObjectiveCard(
                Icons.Default.ShoppingBag,
                "Mais vendas",
                "Foco em conversão",
                objective == "Mais vendas",
            ) { objective = "Mais vendas" }
        }
        item { Text("Orçamento", fontWeight = FontWeight.Black, modifier = Modifier.padding(top = 4.dp)) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                budgetOptions.forEach { value ->
                    val selected = budget == value
                    Surface(
                        modifier = Modifier.weight(1f).clickable { budget = value },
                        color = CommercialSurface,
                        shape = RoundedCornerShape(14.dp),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (selected) CommercialOrange else Color(0xFF333333),
                        ),
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(money.format(value), fontWeight = FontWeight.Black)
                            Text(
                                "${(value / safeViewPrice).roundToInt()} vis.",
                                color = CommercialMuted,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
            }
        }
        item {
            Surface(
                color = CommercialSurface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().border(
                    1.dp,
                    CommercialOrange.copy(alpha = 0.7f),
                    RoundedCornerShape(16.dp),
                ),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("Estimativa", color = CommercialMuted)
                    Text(
                        "${estimate} visualizações qualificadas",
                        fontWeight = FontWeight.Black,
                        color = Color.White,
                    )
                    Text(
                        "Preço atual: ${money.format(safeViewPrice)} por visualização qualificada.",
                        color = CommercialMuted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        item {
            Button(
                onClick = {
                    if (balance < budget) {
                        onNeedBalance()
                    } else {
                        onCreate(
                            LocalCampaign(
                                title = title.ifBlank { "Minha campanha" },
                                objective = objective,
                                budget = budget,
                                estimatedViews = estimate,
                            ),
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = CommercialOrange),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text(
                    if (balance < budget) "Adicionar saldo para continuar" else "Criar campanha",
                    fontWeight = FontWeight.Black,
                )
            }
        }
    }
}

@Composable
private fun ObjectiveCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .border(1.dp, if (selected) CommercialOrange else Color(0xFF303030), RoundedCornerShape(16.dp)),
        color = CommercialSurface,
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = if (selected) CommercialOrange else Color.LightGray)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(title, fontWeight = FontWeight.Bold)
                Text(subtitle, color = CommercialMuted, style = MaterialTheme.typography.bodySmall)
            }
            RadioButton(selected = selected, onClick = onClick)
        }
    }
}
