package com.afilishop.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.android.billingclient.api.BillingClient
import com.afilishop.app.data.VideoBoostBillingManager
import com.afilishop.app.data.VideoBoostRepository
import com.afilishop.app.model.SocialVideo
import com.afilishop.app.model.VideoBoostCampaign
import com.afilishop.app.model.VideoBoostPlan
import com.afilishop.app.ui.AfiliShopViewModel
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoBoostScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = remember(context) { context.findBoostActivity() }
    val scope = rememberCoroutineScope()
    val repository = remember { VideoBoostRepository(context) }

    var audience by rememberSaveable { mutableStateOf("creator") }
    var plans by remember { mutableStateOf(VideoBoostRepository.fallbackPlans()) }
    var selectedVideoId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedPlanCode by rememberSaveable { mutableStateOf<String?>(null) }
    var campaigns by remember { mutableStateOf<List<VideoBoostCampaign>>(emptyList()) }
    var availableSkus by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingCampaignId by remember { mutableStateOf<String?>(null) }
    var loadingCheckout by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    val billingManager = remember(repository, activity) {
        VideoBoostBillingManager(context) { sku, purchaseToken, consume ->
            val campaignId = pendingCampaignId
            if (campaignId == null) {
                message = "A compra chegou sem uma campanha preparada. Tente novamente."
                return@VideoBoostBillingManager
            }
            scope.launch {
                loadingCheckout = true
                repository.activatePurchase(campaignId, sku, purchaseToken)
                    .onSuccess {
                        consume()
                        message = "Impulsionamento ativado. Seu vídeo já entrou na rotação."
                        campaigns = repository.loadMyCampaigns()
                    }
                    .onFailure { error ->
                        message = error.message ?: "Não foi possível validar a compra."
                    }
                pendingCampaignId = null
                loadingCheckout = false
            }
        }
    }

    DisposableEffect(repository, billingManager) {
        onDispose {
            billingManager.close()
            repository.close()
        }
    }

    LaunchedEffect(state.user?.id) {
        val userId = state.user?.id ?: return@LaunchedEffect
        viewModel.loadAccountData()
        viewModel.loadSocialProfile(userId)
        plans = repository.loadPlans()
        campaigns = repository.loadMyCampaigns()
    }

    LaunchedEffect(plans) {
        billingManager.queryProducts(plans.map { it.googlePlaySku }) { details ->
            availableSkus = details.map { it.productId }.toSet()
        }
    }

    val videos = state.profileVideos
    LaunchedEffect(videos) {
        if (selectedVideoId == null && videos.isNotEmpty()) selectedVideoId = videos.first().id
    }

    val visiblePlans = plans.filter { it.audienceType == audience && it.isActive }
    LaunchedEffect(audience, visiblePlans) {
        if (visiblePlans.none { it.code == selectedPlanCode }) {
            selectedPlanCode = visiblePlans.firstOrNull()?.code
        }
    }
    val selectedPlan = visiblePlans.firstOrNull { it.code == selectedPlanCode }
    val selectedVideo = videos.firstOrNull { it.id == selectedVideoId }
    val companyEligible = state.store?.ownerId == state.user?.id ||
        state.profileProducts.isNotEmpty() || state.profile?.verificationType == "partner"

    Scaffold(
        modifier = Modifier.padding(padding),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Impulsionar vídeo", fontWeight = FontWeight.ExtraBold)
                        Text(
                            "Alcance pago com resultado separado do orgânico",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Voltar")
                    }
                },
            )
        },
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.46f),
                ),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Default.RocketLaunch,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(
                            if (audience == "business") "Campanha da empresa" else "Crescer meu perfil",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Text(
                            if (audience == "business") {
                                "Presença patrocinada no feed com CTA e métricas comerciais."
                            } else {
                                "Seu vídeo entra na rotação ampla do Para você para ganhar alcance."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = audience == "creator",
                    onClick = { audience = "creator" },
                    label = { Text("Meu perfil") },
                    leadingIcon = { Icon(Icons.Default.Person, null, modifier = Modifier.size(18.dp)) },
                )
                FilterChip(
                    selected = audience == "business",
                    onClick = { audience = "business" },
                    label = { Text("Empresa") },
                    leadingIcon = { Icon(Icons.Default.BusinessCenter, null, modifier = Modifier.size(18.dp)) },
                )
            }

            if (audience == "business" && !companyEligible) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        "A campanha empresarial exige uma loja ativa. Você pode testar os pacotes aqui, mas o servidor só libera a compra para empresas habilitadas.",
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            BoostSectionTitle("1. Escolha o vídeo")
            if (videos.isEmpty()) {
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                    Text(
                        "Publique pelo menos um vídeo antes de criar um impulsionamento.",
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                videos.take(8).forEach { video ->
                    BoostVideoCard(
                        video = video,
                        selected = selectedVideoId == video.id,
                        onClick = { selectedVideoId = video.id },
                    )
                }
            }

            BoostSectionTitle("2. Escolha o pacote")
            visiblePlans.forEach { plan ->
                BoostPlanCard(
                    plan = plan,
                    selected = selectedPlanCode == plan.code,
                    playPrice = billingManager.formattedPrice(plan.googlePlaySku),
                    onClick = { selectedPlanCode = plan.code },
                )
            }

            selectedPlan?.let { plan ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.42f),
                    ),
                ) {
                    Column(Modifier.padding(15.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Visibility, null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                "Alcance estimado",
                                modifier = Modifier.padding(start = 8.dp),
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Text(
                            "${formatBoostNumber(plan.estimatedReachMin)} – ${formatBoostNumber(plan.estimatedReachMax)} pessoas",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        Text(
                            "É uma estimativa, não uma promessa de visualizações. A entrega real depende da atividade do feed e da campanha.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                }
            }

            message?.let {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Text(it, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
                }
            }

            Button(
                enabled = selectedVideo != null && selectedPlan != null && !loadingCheckout,
                onClick = {
                    val video = selectedVideo ?: return@Button
                    val plan = selectedPlan ?: return@Button
                    val targetActivity = activity
                    if (targetActivity == null) {
                        message = "Não foi possível abrir o pagamento nesta tela."
                        return@Button
                    }
                    scope.launch {
                        loadingCheckout = true
                        message = null
                        repository.createCheckout(video.id, plan.code)
                            .onSuccess { campaignId ->
                                pendingCampaignId = campaignId
                                if (plan.googlePlaySku !in availableSkus) {
                                    message = "O pacote está pronto no app, mas o produto ${plan.googlePlaySku} ainda precisa estar publicado na Google Play para concluir a compra."
                                    pendingCampaignId = null
                                } else {
                                    val result = billingManager.launch(targetActivity, plan.googlePlaySku)
                                    if (result != BillingClient.BillingResponseCode.OK) {
                                        message = if (result == BillingClient.BillingResponseCode.ITEM_UNAVAILABLE) {
                                            "Este pacote ainda não está disponível para compra nesta instalação."
                                        } else {
                                            "A Google Play não conseguiu abrir o pagamento agora."
                                        }
                                        pendingCampaignId = null
                                    }
                                }
                            }
                            .onFailure { error ->
                                message = error.message ?: "Não foi possível preparar a campanha."
                            }
                        loadingCheckout = false
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(17.dp),
            ) {
                if (loadingCheckout) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Icon(Icons.Default.Campaign, null)
                }
                Text(
                    if (loadingCheckout) "Preparando…" else "Continuar para pagamento",
                    modifier = Modifier.padding(start = 8.dp),
                    fontWeight = FontWeight.Bold,
                )
            }

            if (campaigns.isNotEmpty()) {
                BoostSectionTitle("Minhas campanhas")
                campaigns.take(8).forEach { campaign ->
                    BoostCampaignCard(campaign)
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun BoostSectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.ExtraBold,
        modifier = Modifier.padding(start = 2.dp, top = 2.dp),
    )
}

@Composable
private fun BoostVideoCard(
    video: SocialVideo,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(17.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
            } else {
                MaterialTheme.colorScheme.surface
            },
        ),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                if (!video.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = video.thumbnailUrl,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Icon(Icons.Default.PlayCircleOutline, null)
                }
            }
            Column(Modifier.weight(1f).padding(start = 11.dp)) {
                Text(
                    video.caption?.takeIf(String::isNotBlank) ?: "Vídeo sem descrição",
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "${formatBoostNumber(video.viewsCount)} views • ${formatBoostNumber(video.likesCount ?: 0)} curtidas",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Surface(
                shape = CircleShape,
                color = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.size(22.dp),
            ) {
                if (selected) {
                    Icon(
                        Icons.Default.TrendingUp,
                        contentDescription = "Selecionado",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun BoostPlanCard(
    plan: VideoBoostPlan,
    selected: Boolean,
    playPrice: String?,
    onClick: () -> Unit,
) {
    val currency = remember { NumberFormat.getCurrencyInstance(Locale("pt", "BR")) }
    val duration = when {
        plan.durationHours < 48 -> "${plan.durationHours} horas"
        plan.durationHours % 24 == 0 -> "${plan.durationHours / 24} dias"
        else -> "${plan.durationHours} h"
    }
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f)
            } else MaterialTheme.colorScheme.surface,
        ),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(plan.name, fontWeight = FontWeight.ExtraBold)
                Text(
                    "$duration • ${formatBoostNumber(plan.estimatedReachMin)}–${formatBoostNumber(plan.estimatedReachMax)} de alcance estimado",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    playPrice ?: currency.format(plan.priceBrl),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Black,
                )
                if (selected) {
                    Text(
                        "Selecionado",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun BoostCampaignCard(campaign: VideoBoostCampaign) {
    val status = when (campaign.status) {
        "active" -> "Ativa"
        "completed" -> "Concluída"
        "pending_payment" -> "Aguardando pagamento"
        "paused" -> "Pausada"
        "cancelled" -> "Cancelada"
        "rejected" -> "Rejeitada"
        else -> campaign.status
    }
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(17.dp)) {
        Column(Modifier.padding(13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.RocketLaunch, null, tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f).padding(start = 9.dp)) {
                    Text(
                        if (campaign.campaignType == "business") "Campanha empresarial" else "Impulsionamento do perfil",
                        fontWeight = FontWeight.Bold,
                    )
                    Text(status, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            if (campaign.status == "active" || campaign.status == "completed") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    BoostTinyMetric("Impressões", campaign.impressions)
                    BoostTinyMetric("Views", campaign.qualifiedViews)
                    BoostTinyMetric("Perfil", campaign.profileVisits)
                    BoostTinyMetric("Cliques", campaign.productClicks)
                }
            }
        }
    }
}

@Composable
private fun BoostTinyMetric(label: String, value: Long) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(formatBoostNumber(value), fontWeight = FontWeight.ExtraBold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun formatBoostNumber(value: Number): String {
    val number = value.toLong()
    return when {
        number >= 1_000_000 -> String.format(Locale.US, "%.1fM", number / 1_000_000.0).replace(".0", "")
        number >= 1_000 -> String.format(Locale.US, "%.1fk", number / 1_000.0).replace(".0", "")
        else -> number.toString()
    }
}

private tailrec fun Context.findBoostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findBoostActivity()
    else -> null
}
