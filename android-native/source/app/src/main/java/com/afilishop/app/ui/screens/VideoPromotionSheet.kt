package com.afilishop.app.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.afilishop.app.data.PromotionFailure
import com.afilishop.app.data.VideoPromotionRepository
import com.afilishop.app.model.PromotionCampaign
import com.afilishop.app.model.PromotionOwnerReply
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private data class PromotionObjective(
    val id: String,
    val label: String,
    val detail: String,
    val iconAsset: String,
)

private val promotionObjectives = listOf(
    PromotionObjective(
        "views",
        "Mais visualizações",
        "Levar o vídeo para mais pessoas no feed.",
        "promotion/promotion_views.png",
    ),
    PromotionObjective(
        "profile",
        "Mais visitas ao perfil",
        "Priorizar pessoas com chance de conhecer seu perfil.",
        "promotion/promotion_audience.png",
    ),
    PromotionObjective(
        "product",
        "Mais cliques no produto",
        "Use em vídeos com produto vinculado.",
        "promotion/promotion_clicks.png",
    ),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoPromotionSheet(
    videoId: String,
    onDismiss: () -> Unit,
    onPointsChanged: () -> Unit = {},
) {
    val context = LocalContext.current
    val repository = remember(context.applicationContext) {
        VideoPromotionRepository(context.applicationContext)
    }
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var owner by remember(videoId) { mutableStateOf<PromotionOwnerReply?>(null) }
    var loading by remember(videoId) { mutableStateOf(true) }
    var sending by remember(videoId) { mutableStateOf(false) }
    var message by remember(videoId) { mutableStateOf<String?>(null) }
    var objective by remember(videoId) { mutableStateOf("views") }
    var duration by remember(videoId) { mutableIntStateOf(1) }
    var costPoints by remember(videoId) { mutableIntStateOf(150) }

    suspend fun refresh() {
        loading = true
        try {
            owner = repository.owner()
            if (owner?.firstBoostOfferAvailable == true) costPoints = 50
            message = null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            message = error.message ?: "Não foi possível carregar o impulsionamento."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(videoId) { refresh() }
    DisposableEffect(repository) { onDispose { repository.close() } }

    val active = owner?.campaigns?.firstOrNull {
        it.videoId == videoId && it.status == "active"
    }
    val pointsBalance = owner?.pointsBalance ?: 0
    val budgets = if (owner?.firstBoostOfferAvailable == true) listOf(50, 150, 300) else listOf(150, 300, 600)
    val estimatedMin = costPoints * 3
    val estimatedMax = costPoints * 6

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PromotionArtIcon(
                        assetPath = "promotion/promotion_rocket.png",
                        contentDescription = "Impulsionar vídeo",
                        size = 48.dp,
                    )
                    Column {
                        Text(
                            "Impulsione seu vídeo",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            "Escolha objetivo, público, orçamento e duração.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }

            if (loading) item { CircularProgressIndicator() }

            message?.let { text ->
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(text)
                            TextButton(
                                onClick = { scope.launch { refresh() } },
                                enabled = !loading && !sending,
                            ) { Text("Tentar novamente") }
                        }
                    }
                }
            }

            active?.let { campaign ->
                item { ActivePromotionCard(campaign) }
            }

            if (!loading && owner?.backendReady == false) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        ),
                        shape = RoundedCornerShape(18.dp),
                    ) {
                        Column(
                            Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text("Ativação do servidor pendente", fontWeight = FontWeight.ExtraBold)
                            Text(
                                owner?.message ?: "O impulsionamento ainda não está liberado no servidor.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                "Seu saldo de moedas continua sendo carregado normalmente e nenhuma moeda será descontada enquanto essa ativação não existir.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            if (!loading && owner != null && active == null) {
                item {
                    Card(shape = RoundedCornerShape(18.dp)) {
                        Row(
                            Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            PromotionArtIcon(
                                assetPath = "promotion/promotion_coins.png",
                                contentDescription = "Moedas",
                                size = 44.dp,
                            )
                            Column {
                                Text("Moedas disponíveis", fontWeight = FontWeight.Bold)
                                Text(
                                    pointsBalance.toString(),
                                    style = MaterialTheme.typography.titleLarge,
                                )
                            }
                        }
                    }
                }

                if (owner?.firstBoostOfferAvailable == true) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                            shape = RoundedCornerShape(18.dp),
                        ) {
                            Column(
                                Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text("Oferta de estreia", fontWeight = FontWeight.ExtraBold)
                                Text(
                                    "Seu primeiro impulsionamento começa em 50 moedas para você experimentar o recurso.",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("1. Objetivo", fontWeight = FontWeight.Bold)
                        promotionObjectives.forEach { option ->
                            FilterChip(
                                selected = objective == option.id,
                                onClick = { objective = option.id },
                                label = {
                                    Row(
                                        modifier = Modifier.padding(vertical = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        PromotionArtIcon(
                                            assetPath = option.iconAsset,
                                            contentDescription = option.label,
                                            size = 36.dp,
                                        )
                                        Column {
                                            Text(option.label, fontWeight = FontWeight.SemiBold)
                                            Text(option.detail, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PromotionSectionTitle(
                            title = "2. Público",
                            iconAsset = "promotion/promotion_audience.png",
                        )
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                PromotionArtIcon(
                                    assetPath = "promotion/promotion_settings.png",
                                    contentDescription = "Público automático",
                                    size = 40.dp,
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Automático • Recomendado", fontWeight = FontWeight.Bold)
                                    Text(
                                        "O AfiliShop distribui o vídeo usando sinais do próprio feed, como interesse no conteúdo, interação e diversidade de criadores.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PromotionSectionTitle(
                            title = "3. Orçamento",
                            iconAsset = "promotion/promotion_coins.png",
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            budgets.forEach { points ->
                                FilterChip(
                                    selected = costPoints == points,
                                    onClick = { costPoints = points },
                                    label = { Text("$points moedas") },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        if (pointsBalance < costPoints) {
                            Text(
                                "Faltam ${costPoints - pointsBalance} moedas para esta opção.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PromotionSectionTitle(
                            title = "4. Duração",
                            iconAsset = "promotion/promotion_duration.png",
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(1, 3, 7).forEach { days ->
                                FilterChip(
                                    selected = duration == days,
                                    onClick = { duration = days },
                                    label = { Text(if (days == 1) "1 dia" else "$days dias") },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                        ),
                    ) {
                        Column(
                            Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            PromotionSectionTitle(
                                title = "5. Estimativa",
                                iconAsset = "promotion/promotion_sales.png",
                            )
                            Text(
                                "+$estimatedMin a +$estimatedMax visualizações qualificadas",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                "Estimativa de distribuição para público automático. O resultado real varia conforme o vídeo e a resposta das pessoas.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                item {
                    Button(
                        onClick = {
                            scope.launch {
                                sending = true
                                message = null
                                try {
                                    repository.create(
                                        videoId = videoId,
                                        objective = objective,
                                        durationDays = duration,
                                        costPoints = costPoints,
                                        requestId = UUID.randomUUID().toString(),
                                    )
                                    onPointsChanged()
                                    refresh()
                                    message = "Campanha criada. Seu vídeo já entrou na fila de impulsionamento."
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (error: PromotionFailure) {
                                    message = error.message
                                } catch (error: Exception) {
                                    message = error.message ?: "Não foi possível iniciar a campanha."
                                } finally {
                                    sending = false
                                }
                            }
                        },
                        enabled = owner?.backendReady == true && !sending && pointsBalance >= costPoints,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (sending) {
                            CircularProgressIndicator(strokeWidth = 2.dp)
                        } else {
                            PromotionArtIcon(
                                assetPath = "promotion/promotion_rocket.png",
                                contentDescription = "Impulsionar agora",
                                size = 28.dp,
                            )
                            Text(
                                if (owner?.backendReady == false) {
                                    "Aguardando ativação do servidor"
                                } else {
                                    "Impulsionar por $costPoints moedas"
                                },
                                Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                }
            }

            item {
                TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                    Text("Fechar")
                }
            }
        }
    }
}

@Composable
private fun ActivePromotionCard(campaign: PromotionCampaign) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Impulsionamento ativo", fontWeight = FontWeight.Bold)
            Text(
                "${campaign.costPoints} moedas • ${campaign.durationDays} " +
                    if (campaign.durationDays == 1) "dia" else "dias",
            )
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                PromotionMetric(
                    label = "Exibições",
                    value = campaign.impressions,
                    iconAsset = "promotion/promotion_views.png",
                )
                PromotionMetric(
                    label = "Views",
                    value = campaign.qualifiedViews,
                    iconAsset = "promotion/promotion_views.png",
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                PromotionMetric(
                    label = "Perfil",
                    value = campaign.profileVisits,
                    iconAsset = "promotion/promotion_audience.png",
                )
                PromotionMetric(
                    label = "Produto",
                    value = campaign.productClicks,
                    iconAsset = "promotion/promotion_clicks.png",
                )
            }
        }
    }
}

@Composable
private fun PromotionMetric(
    label: String,
    value: Long,
    iconAsset: String,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PromotionArtIcon(
            assetPath = iconAsset,
            contentDescription = label,
            size = 30.dp,
        )
        Column {
            Text(value.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun PromotionSectionTitle(
    title: String,
    iconAsset: String,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PromotionArtIcon(
            assetPath = iconAsset,
            contentDescription = title,
            size = 30.dp,
        )
        Text(title, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun PromotionArtIcon(
    assetPath: String,
    contentDescription: String,
    size: Dp,
) {
    val context = LocalContext.current
    val bitmap = remember(assetPath) {
        context.assets.open(assetPath).use { stream ->
            requireNotNull(BitmapFactory.decodeStream(stream)) {
                "Não foi possível carregar o ícone de impulsionamento: $assetPath"
            }.asImageBitmap()
        }
    }
    Image(
        bitmap = bitmap,
        contentDescription = contentDescription,
        modifier = Modifier.size(size),
        contentScale = ContentScale.Fit,
    )
}
