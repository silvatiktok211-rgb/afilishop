package com.afilishop.app.ui.screens

import android.app.Activity
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Star
import com.afilishop.app.ui.components.AfiliButton as Button
import androidx.compose.material3.ButtonDefaults
import com.afilishop.app.ui.components.AfiliCard as Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.afilishop.app.data.PlayBillingManager
import com.afilishop.app.data.PlayBillingSkus
import com.afilishop.app.model.PlanFeature
import com.afilishop.app.model.SubscriptionPlan
import com.afilishop.app.ui.AfiliShopViewModel
import java.text.NumberFormat
import java.util.Locale

private val VipPlanOrange = Color(0xFFFF6A00)
private val VipPlanGold = Color(0xFFFFB000)
private val VipPlanBlack = Color(0xFF08090B)
private val VipPlanSurface = Color(0xFF111318)
private val VipPlanSurfaceSoft = Color(0xFF191C21)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VipScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onAssistant: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context as? Activity
    var availableSkus by remember { mutableStateOf(emptySet<String>()) }
    var assistantOpened by rememberSaveable(state.user?.id) { mutableStateOf(false) }
    val manager = remember {
        PlayBillingManager(context) { sku, token, acknowledge ->
            viewModel.activatePlayBilling(sku, token, acknowledge)
        }
    }
    val hasAccountSnapshot = state.profile != null || state.subscription != null || state.points != null

    LaunchedEffect(Unit) {
        viewModel.loadPlans()
    }
    LaunchedEffect(state.user?.id, hasAccountSnapshot) {
        if (state.user != null && !hasAccountSnapshot) viewModel.loadAccountData()
    }
    LaunchedEffect(manager, state.plans) {
        manager.querySubscriptions(
            state.plans
                .filter { it.priceBrl > 0 }
                .mapNotNull { PlayBillingSkus.forPlanCode(it.code) }
                .ifEmpty { PlayBillingSkus.all },
        ) { details -> availableSkus = details.map { it.productId }.toSet() }
    }
    DisposableEffect(manager) {
        onDispose { manager.close() }
    }

    val plans = state.plans.sortedBy { it.tier }
    val hasVipAccess = state.effectiveTier >= 1
    val paidPlans = plans.filter { it.code != "free" && it.priceBrl > 0 }
    val currentTier = state.subscription?.tier ?: state.effectiveTier
    val currentPlan = plans.firstOrNull { it.id == state.subscription?.planId }
        ?: plans.firstOrNull { it.tier == currentTier }
    val visiblePlans = if (hasVipAccess) paidPlans.filter { it.tier > currentTier } else paidPlans

    LaunchedEffect(hasVipAccess, assistantOpened) {
        if (hasVipAccess && !assistantOpened) {
            assistantOpened = true
            onAssistant()
        }
    }

    Scaffold(
        modifier = Modifier.padding(padding),
        containerColor = VipPlanBlack,
        topBar = {
            TopAppBar(
                title = { Text("Área VIP", color = Color.White, fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = VipPlanBlack),
            )
        },
    ) { inner ->
        if (hasVipAccess && !assistantOpened) {
            Box(
                modifier = Modifier.fillMaxSize().padding(inner).background(VipPlanBlack),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = VipPlanOrange)
                    Text(
                        "Abrindo IA VIP…",
                        color = Color.White,
                        modifier = Modifier.padding(top = 12.dp),
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(inner).background(VipPlanBlack),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (hasVipAccess) {
                item {
                    ActiveVipCard(
                        planName = currentPlan?.name ?: "VIP",
                        onAssistant = onAssistant,
                    )
                }
                if (visiblePlans.isNotEmpty()) {
                    item {
                        Text(
                            "Upgrade disponível",
                            color = Color.White,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            } else {
                item { VipPlansHero() }
                item {
                    Text(
                        "Escolha seu plano",
                        color = Color.White,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            if (!hasVipAccess && paidPlans.isEmpty()) {
                item {
                    Text(
                        "Não encontramos planos disponíveis agora. Tente novamente mais tarde.",
                        color = Color(0xFFB7B7B7),
                    )
                }
            }

            items(visiblePlans, key = { it.id }) { plan ->
                val includedBenefits = state.planFeatures
                    .filter { it.isActive && it.minTier <= plan.tier }
                    .sortedWith(
                        compareByDescending<PlanFeature> { it.minTier == plan.tier }
                            .thenBy { it.sortOrder }
                            .thenBy { it.minTier }
                            .thenBy { it.key },
                    )
                    .map { feature ->
                        val period = when (feature.limitPeriod) {
                            "day" -> "/dia"
                            "week" -> "/semana"
                            "month" -> "/mês"
                            else -> ""
                        }
                        feature.limitValue?.let { "${feature.name} • $it$period" } ?: feature.name
                    }
                    .ifEmpty { plan.benefits }

                PlanCard(
                    plan = plan,
                    includedBenefits = includedBenefits,
                    isUpgrade = hasVipAccess,
                    activity = activity,
                    available = PlayBillingSkus.forPlanCode(plan.code) in availableSkus,
                    manager = manager,
                )
            }

            if (hasVipAccess && visiblePlans.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = VipPlanSurface),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Default.Star, null, tint = VipPlanGold)
                            Text(
                                "Você já está no plano mais alto disponível.",
                                color = Color.White,
                                modifier = Modifier.padding(start = 10.dp),
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            state.billingMessage?.let { message ->
                item {
                    Text(
                        message,
                        color = VipPlanOrange,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun VipPlansHero() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = VipPlanSurface),
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF2A1506), Color(0xFF111111)),
                    ),
                )
                .padding(20.dp),
        ) {
            Box(
                modifier = Modifier.size(46.dp).background(Color(0xFF3A1B05), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Star, null, tint = VipPlanGold)
            }
            Text(
                "Leve seu conteúdo para outro nível",
                color = Color.White,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 14.dp),
            )
            Text(
                "Mais produtos, mais buscas de IA e ferramentas para publicar com menos etapas.",
                color = Color(0xFFC6C6C6),
                modifier = Modifier.padding(top = 7.dp),
            )
        }
    }
}

@Composable
private fun ActiveVipCard(
    planName: String,
    onAssistant: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = VipPlanSurface),
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF2A1506), Color(0xFF111111)),
                    ),
                )
                .padding(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(44.dp).background(Color(0xFF3A1B05), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.AutoAwesome, null, tint = VipPlanGold)
                }
                Column(Modifier.padding(start = 12.dp)) {
                    Text("Plano ativo", color = VipPlanOrange, fontWeight = FontWeight.Bold)
                    Text(planName, color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
            }
            Text(
                "Sua IA VIP está pronta para encontrar produtos e preparar publicações.",
                color = Color(0xFFC6C6C6),
                modifier = Modifier.padding(top = 12.dp),
            )
            Button(
                onClick = onAssistant,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = VipPlanOrange),
            ) {
                Icon(Icons.Default.AutoAwesome, null)
                Text("Abrir IA VIP", modifier = Modifier.padding(start = 8.dp), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun PlanCard(
    plan: SubscriptionPlan,
    includedBenefits: List<String>,
    isUpgrade: Boolean,
    activity: Activity?,
    available: Boolean,
    manager: PlayBillingManager,
) {
    val formatter = NumberFormat.getCurrencyInstance(Locale("pt", "BR"))
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = VipPlanSurfaceSoft),
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(plan.name, color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        if (plan.priceBrl <= 0) "Grátis" else formatter.format(plan.priceBrl),
                        color = VipPlanGold,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                Box(
                    modifier = Modifier.size(40.dp).background(Color(0xFF3A1B05), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Star, null, tint = VipPlanGold)
                }
            }

            Text(
                "${plan.slots} produtos ativos • ${plan.slots} buscas de IA por dia${plan.durationDays?.let { " • $it dias" } ?: ""}",
                color = Color(0xFFC6C6C6),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(top = 10.dp),
            )

            includedBenefits.take(5).forEach { benefit ->
                RowBenefit(benefit)
            }

            Button(
                onClick = {
                    val sku = PlayBillingSkus.forPlanCode(plan.code)
                    if (activity != null && available && sku != null) {
                        manager.launchSubscription(activity, sku)
                    }
                },
                enabled = available,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = VipPlanOrange),
            ) {
                Text(
                    if (!available) "Plano indisponível"
                    else if (isUpgrade) "Fazer upgrade"
                    else "Assinar agora",
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun RowBenefit(text: String) {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.CheckCircle, null, tint = VipPlanGold, modifier = Modifier.size(19.dp))
        Text(
            text,
            color = Color.White,
            modifier = Modifier.padding(start = 9.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

