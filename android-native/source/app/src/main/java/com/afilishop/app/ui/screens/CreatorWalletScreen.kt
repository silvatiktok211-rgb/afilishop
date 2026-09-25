package com.afilishop.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.afilishop.app.model.PointTransaction
import com.afilishop.app.ui.AfiliShopViewModel
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.max

private val WalletBg = Color(0xFF050607)
private val WalletSurface = Color(0xFF0D0F12)
private val WalletSurfaceRaised = Color(0xFF14171B)
private val WalletStroke = Color(0xFF2A2E34)
private val WalletOrange = Color(0xFFFF6900)
private val WalletOrangeBright = Color(0xFFFF7C12)
private val WalletGreen = Color(0xFF34E28A)
private val WalletRed = Color(0xFFFF5D73)
private val WalletBlue = Color(0xFF67A4FF)
private val WalletPurple = Color(0xFFAA78FF)
private val WalletMuted = Color(0xFF9DA1A9)
private val WalletWhite = Color(0xFFF8F8F9)

private enum class WalletHistoryFilter(val label: String) {
    ALL("Histórico"),
    EARNED("Ganhos"),
    SPENT("Gastos"),
    BOOST("Impulsos"),
}

private enum class WalletPeriod(val label: String, val days: Long?) {
    DAYS_30("Últimos 30 dias", 30),
    DAYS_90("Últimos 90 dias", 90),
    ALL("Todo o período", null),
}

private enum class WalletNotice { BUY, REDEEM }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatorWalletScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onBack: () -> Unit,
    onCreateCampaign: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    var historyFilter by rememberSaveable { mutableStateOf(WalletHistoryFilter.ALL) }
    var period by rememberSaveable { mutableStateOf(WalletPeriod.DAYS_30) }
    var periodMenuExpanded by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<WalletNotice?>(null) }

    LaunchedEffect(state.user?.id) {
        if (state.user != null) {
            viewModel.loadAccountData()
            viewModel.loadPoints()
        }
    }

    val totalSlots = state.subscription?.slotsTotal ?: 0
    val usedSlots = state.subscription?.slotsUsed ?: 0
    val remainingSlots = max(totalSlots - usedSlots, 0)
    val planName = remember(state.subscription, state.plans) {
        val subscription = state.subscription
        state.plans.firstOrNull { it.id == subscription?.planId }?.name
            ?: if (subscription?.status == "active") "VIP" else "Free"
    }

    val allTransactions = state.pointTransactions
    val periodTransactions = remember(allTransactions, period) {
        filterTransactionsByPeriod(allTransactions, period)
    }
    val filteredTransactions = remember(periodTransactions, historyFilter) {
        when (historyFilter) {
            WalletHistoryFilter.ALL -> periodTransactions
            WalletHistoryFilter.EARNED -> periodTransactions.filter { it.delta > 0 }
            WalletHistoryFilter.SPENT -> periodTransactions.filter { it.delta < 0 }
            WalletHistoryFilter.BOOST -> periodTransactions.filter { it.reason == "video_promotion" }
        }
    }

    val totalEarned = periodTransactions.filter { it.delta > 0 }.sumOf { it.delta }
    val totalSpent = -periodTransactions.filter { it.delta < 0 }.sumOf { it.delta }
    val promotionTransactions = periodTransactions.filter { it.reason == "video_promotion" }
    val promotionSpent = -promotionTransactions.filter { it.delta < 0 }.sumOf { it.delta }
    val balance = state.points?.balance ?: 0
    val trend = remember(periodTransactions, balance, period) {
        walletTrendSeries(periodTransactions, balance, period.days ?: 90)
    }

    notice?.let { selected ->
        AlertDialog(
            onDismissRequest = { notice = null },
            containerColor = WalletSurfaceRaised,
            titleContentColor = WalletWhite,
            textContentColor = WalletMuted,
            title = {
                Text(
                    if (selected == WalletNotice.BUY) "Comprar moedas" else "Resgatar moedas",
                    fontWeight = FontWeight.Black,
                )
            },
            text = {
                Text(
                    if (selected == WalletNotice.BUY) {
                        "Seu saldo real continua protegido no backend. A compra de moedas só será liberada quando o produto correspondente estiver configurado e validado pela Google Play; o app não cria saldo falso."
                    } else {
                        "O resgate financeiro fica bloqueado até existir um fluxo de saque e pagamento validado no backend. Suas moedas atuais continuam disponíveis normalmente."
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = { notice = null }) {
                    Text("Entendi", color = WalletOrange)
                }
            },
        )
    }

    Scaffold(
        modifier = Modifier.padding(padding),
        containerColor = WalletBg,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            "Carteira",
                            color = WalletWhite,
                            fontWeight = FontWeight.Black,
                            fontSize = 26.sp,
                        )
                        Text(
                            "Saldo, slots e histórico",
                            color = WalletMuted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, "Voltar", tint = WalletOrange)
                    }
                },
                actions = {
                    Surface(
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .clickable {
                                scope.launch { scrollToHistory(listState) }
                            },
                        color = Color(0xFF211007),
                        shape = RoundedCornerShape(14.dp),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            WalletOrange.copy(alpha = 0.45f),
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Icon(
                                Icons.Default.AccountBalanceWallet,
                                null,
                                tint = WalletOrange,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                "Extrato",
                                color = WalletWhite,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = WalletBg),
            )
        },
    ) { inner ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(inner),
            contentPadding = PaddingValues(
                start = 14.dp,
                end = 14.dp,
                top = 12.dp,
                bottom = 34.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                WalletBalanceHero(
                    balance = balance,
                    onBuy = { notice = WalletNotice.BUY },
                    onRedeem = { notice = WalletNotice.REDEEM },
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    WalletMiniCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Default.Inventory2,
                        value = remainingSlots.toString(),
                        label = "Slots",
                        supporting = "Disponíveis",
                        accent = WalletOrange,
                    )
                    WalletMiniCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Default.Star,
                        value = planName,
                        label = "Plano atual",
                        supporting = state.subscription?.expiresAt
                            ?.takeIf { it.isNotBlank() }
                            ?.let { "Até ${formatWalletDate(it)}" }
                            ?: "Sem vencimento",
                        accent = WalletOrange,
                    )
                    WalletMiniCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Default.RocketLaunch,
                        value = promotionTransactions.size.toString(),
                        label = "Impulsos",
                        supporting = if (promotionSpent > 0) "-$promotionSpent moedas" else "Neste período",
                        accent = WalletOrange,
                    )
                }
            }

            item {
                WalletSummaryCard(
                    totalEarned = totalEarned,
                    totalSpent = totalSpent,
                    promotionSpent = promotionSpent,
                    balance = balance,
                    trend = trend,
                    period = period,
                    periodMenuExpanded = periodMenuExpanded,
                    onPeriodMenu = { periodMenuExpanded = true },
                    onDismissPeriodMenu = { periodMenuExpanded = false },
                    onPeriodSelected = {
                        period = it
                        periodMenuExpanded = false
                    },
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    WalletSlotsCard(
                        modifier = Modifier.weight(1f),
                        remaining = remainingSlots,
                        used = usedSlots,
                        total = totalSlots,
                        expiresAt = state.subscription?.expiresAt,
                    )
                    WalletBoostCard(
                        modifier = Modifier.weight(1f),
                        onCreateCampaign = onCreateCampaign,
                    )
                }
            }

            item {
                WalletHistoryTabs(
                    selected = historyFilter,
                    onSelected = { historyFilter = it },
                )
            }

            if (filteredTransactions.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = WalletSurface),
                        shape = RoundedCornerShape(18.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, WalletStroke),
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(
                                "Nenhuma movimentação neste filtro",
                                color = WalletWhite,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                "Quando houver ganhos, gastos ou impulsionamentos, eles aparecerão aqui com data e referência.",
                                color = WalletMuted,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            } else {
                items(filteredTransactions.take(50), key = PointTransaction::id) { transaction ->
                    WalletTransactionRow(transaction)
                }
            }
        }
    }
}

@Composable
private fun WalletBalanceHero(
    balance: Int,
    onBuy: () -> Unit,
    onRedeem: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        shape = RoundedCornerShape(24.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            Color(0xFF321304),
                            Color(0xFF130B08),
                            WalletSurface,
                        ),
                    ),
                )
                .border(
                    1.dp,
                    WalletOrange.copy(alpha = 0.72f),
                    RoundedCornerShape(24.dp),
                )
                .padding(18.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(15.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(
                                WalletOrange.copy(alpha = 0.13f),
                                RoundedCornerShape(12.dp),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Default.AccountBalanceWallet,
                            null,
                            tint = WalletOrange,
                        )
                    }
                    Text(
                        "Saldo de moedas",
                        color = WalletWhite,
                        fontWeight = FontWeight.Black,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 10.dp),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WalletCoinBadge()
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 14.dp),
                    ) {
                        Text(
                            balance.toString(),
                            color = WalletWhite,
                            fontWeight = FontWeight.Black,
                            fontSize = 46.sp,
                            lineHeight = 48.sp,
                        )
                        Text(
                            "Saldo protegido da conta",
                            color = WalletMuted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = onBuy,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = WalletOrange,
                            contentColor = Color.Black,
                        ),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Comprar moedas", fontWeight = FontWeight.Black)
                    }
                    OutlinedButton(
                        onClick = onRedeem,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, WalletStroke),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Resgatar", color = WalletWhite, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun WalletCoinBadge() {
    Box(
        modifier = Modifier
            .size(72.dp)
            .background(
                Brush.radialGradient(
                    listOf(Color(0xFFFFD54A), WalletOrangeBright, Color(0xFFB83C00)),
                ),
                CircleShape,
            )
            .border(2.dp, Color(0xFFFFCA3A), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "◉",
            color = Color(0xFFFFE16B),
            fontSize = 34.sp,
            fontWeight = FontWeight.Black,
        )
    }
}

@Composable
private fun WalletMiniCard(
    modifier: Modifier,
    icon: ImageVector,
    value: String,
    label: String,
    supporting: String,
    accent: Color,
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = WalletSurface),
        border = androidx.compose.foundation.BorderStroke(1.dp, WalletStroke),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                icon,
                null,
                tint = accent,
                modifier = Modifier.size(23.dp),
            )
            Text(
                value,
                color = WalletWhite,
                fontWeight = FontWeight.Black,
                fontSize = 21.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(label, color = WalletMuted, style = MaterialTheme.typography.labelMedium)
            Text(
                supporting,
                color = Color(0xFF777C84),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun WalletSummaryCard(
    totalEarned: Int,
    totalSpent: Int,
    promotionSpent: Int,
    balance: Int,
    trend: List<Int>,
    period: WalletPeriod,
    periodMenuExpanded: Boolean,
    onPeriodMenu: () -> Unit,
    onDismissPeriodMenu: () -> Unit,
    onPeriodSelected: (WalletPeriod) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = WalletSurface),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            WalletOrange.copy(alpha = 0.24f),
        ),
        shape = RoundedCornerShape(22.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.History, null, tint = WalletOrange)
                Text(
                    "Resumo da carteira",
                    color = WalletWhite,
                    fontWeight = FontWeight.Black,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp),
                )
                Box {
                    Surface(
                        modifier = Modifier.clickable(onClick = onPeriodMenu),
                        color = WalletSurfaceRaised,
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, WalletStroke),
                    ) {
                        Text(
                            period.label,
                            color = WalletWhite,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = periodMenuExpanded,
                        onDismissRequest = onDismissPeriodMenu,
                        containerColor = WalletSurfaceRaised,
                    ) {
                        WalletPeriod.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.label, color = WalletWhite) },
                                onClick = { onPeriodSelected(option) },
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                WalletSummaryMetric(
                    modifier = Modifier.weight(1f),
                    value = "+$totalEarned",
                    label = "Ganhos",
                    color = WalletGreen,
                )
                WalletSummaryMetric(
                    modifier = Modifier.weight(1f),
                    value = "-$totalSpent",
                    label = "Gastos",
                    color = WalletRed,
                )
                WalletSummaryMetric(
                    modifier = Modifier.weight(1f),
                    value = "-$promotionSpent",
                    label = "Impulsos",
                    color = WalletBlue,
                )
                WalletSummaryMetric(
                    modifier = Modifier.weight(1f),
                    value = balance.toString(),
                    label = "Saldo",
                    color = WalletPurple,
                )
            }

            WalletTrendChart(values = trend)
        }
    }
}

@Composable
private fun WalletSummaryMetric(
    modifier: Modifier,
    value: String,
    label: String,
    color: Color,
) {
    Surface(
        modifier = modifier,
        color = WalletSurfaceRaised,
        shape = RoundedCornerShape(13.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, WalletStroke),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                value,
                color = color,
                fontWeight = FontWeight.Black,
                fontSize = 17.sp,
                maxLines = 1,
            )
            Text(
                label,
                color = WalletMuted,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun WalletTrendChart(values: List<Int>) {
    if (values.size < 2) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .background(Color(0xFF090A0C), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "Ainda não há dados suficientes para o gráfico.",
                color = WalletMuted,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        return
    }

    val minValue = values.minOrNull() ?: 0
    val maxValue = values.maxOrNull() ?: 0
    val range = max(maxValue - minValue, 1)

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(110.dp)
            .background(Color(0xFF090A0C), RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 12.dp),
    ) {
        val stepX = size.width / (values.size - 1).coerceAtLeast(1)
        val points = values.mapIndexed { index, value ->
            val normalized = (value - minValue).toFloat() / range.toFloat()
            Offset(
                x = index * stepX,
                y = size.height - (normalized * size.height),
            )
        }

        for (index in 0 until points.lastIndex) {
            drawLine(
                color = WalletOrange,
                start = points[index],
                end = points[index + 1],
                strokeWidth = 4f,
                cap = StrokeCap.Round,
            )
        }
        points.forEach { point ->
            drawCircle(
                color = Color(0xFFFFC07A),
                radius = 5f,
                center = point,
            )
            drawCircle(
                color = WalletOrange,
                radius = 3f,
                center = point,
            )
        }
    }
}

@Composable
private fun WalletSlotsCard(
    modifier: Modifier,
    remaining: Int,
    used: Int,
    total: Int,
    expiresAt: String?,
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = WalletSurface),
        border = androidx.compose.foundation.BorderStroke(1.dp, WalletStroke),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Inventory2, null, tint = WalletOrange)
                Text(
                    "Slots do plano",
                    color = WalletWhite,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.padding(start = 7.dp),
                )
            }
            WalletKeyValue("Disponíveis", remaining.toString())
            WalletKeyValue("Utilizados", used.toString())
            WalletKeyValue("Total", total.toString())

            val progress = if (total > 0) {
                (used.toFloat() / total.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
                color = WalletOrange,
                trackColor = Color(0xFF30343A),
            )
            expiresAt?.takeIf { it.isNotBlank() }?.let {
                Text(
                    "Validade: ${formatWalletDate(it)}",
                    color = WalletMuted,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

@Composable
private fun WalletBoostCard(
    modifier: Modifier,
    onCreateCampaign: () -> Unit,
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = WalletSurface),
        border = androidx.compose.foundation.BorderStroke(1.dp, WalletStroke),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.RocketLaunch, null, tint = WalletOrange)
                Text(
                    "Impulsionamento",
                    color = WalletWhite,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.padding(start = 7.dp),
                )
            }
            Text(
                "Escolha um vídeo seu para iniciar uma campanha. O gasto real aparece automaticamente no extrato.",
                color = WalletMuted,
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(2.dp))
            Button(
                onClick = onCreateCampaign,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = WalletOrange,
                    contentColor = Color.Black,
                ),
                shape = RoundedCornerShape(13.dp),
            ) {
                Icon(Icons.Default.RocketLaunch, null, modifier = Modifier.size(18.dp))
                Text(
                    " Criar campanha",
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun WalletKeyValue(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            label,
            color = WalletMuted,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f),
        )
        Text(
            value,
            color = WalletWhite,
            fontWeight = FontWeight.Black,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun WalletHistoryTabs(
    selected: WalletHistoryFilter,
    onSelected: (WalletHistoryFilter) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        WalletHistoryFilter.entries.forEach { filter ->
            val active = filter == selected
            Surface(
                modifier = Modifier.clickable { onSelected(filter) },
                color = if (active) WalletOrange else WalletSurface,
                shape = RoundedCornerShape(50),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    if (active) WalletOrange else WalletStroke,
                ),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        when (filter) {
                            WalletHistoryFilter.ALL -> Icons.Default.History
                            WalletHistoryFilter.EARNED -> Icons.Default.Star
                            WalletHistoryFilter.SPENT -> Icons.Default.AccountBalanceWallet
                            WalletHistoryFilter.BOOST -> Icons.Default.RocketLaunch
                        },
                        null,
                        tint = if (active) Color.Black else WalletMuted,
                        modifier = Modifier.size(17.dp),
                    )
                    Text(
                        filter.label,
                        color = if (active) Color.Black else WalletMuted,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun WalletTransactionRow(transaction: PointTransaction) {
    val positive = transaction.delta >= 0
    val accent = if (positive) WalletGreen else WalletRed

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = WalletSurface),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF1F2227)),
        shape = RoundedCornerShape(17.dp),
    ) {
        Row(
            modifier = Modifier.padding(13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(45.dp)
                    .background(
                        walletReasonAccent(transaction.reason).copy(alpha = 0.13f),
                        CircleShape,
                    )
                    .border(
                        1.dp,
                        walletReasonAccent(transaction.reason).copy(alpha = 0.36f),
                        CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    walletReasonIcon(transaction.reason),
                    null,
                    tint = walletReasonAccent(transaction.reason),
                    modifier = Modifier.size(21.dp),
                )
            }

            Column(Modifier.weight(1f)) {
                Text(
                    walletReasonLabel(transaction.reason),
                    color = WalletWhite,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                transaction.createdAt?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        formatWalletTimestamp(it),
                        color = WalletMuted,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                transaction.refId?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        "Referência: ${it.take(8)}",
                        color = Color(0xFF6F747C),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }

            Text(
                (if (positive) "+" else "") + transaction.delta.toString(),
                color = accent,
                fontWeight = FontWeight.Black,
                fontSize = 20.sp,
            )
        }
    }
}

private fun walletReasonIcon(reason: String): ImageVector = when (reason) {
    "video_promotion" -> Icons.Default.RocketLaunch
    "live_gift" -> Icons.Default.Star
    "store_visit", "purchase" -> Icons.Default.AccountBalanceWallet
    else -> Icons.Default.History
}

private fun walletReasonAccent(reason: String): Color = when (reason) {
    "video_promotion" -> WalletBlue
    "live_gift" -> WalletRed
    "store_visit", "purchase" -> WalletOrange
    else -> WalletPurple
}

private fun walletReasonLabel(reason: String): String = when (reason) {
    "video_watch" -> "Recompensa por assistir vídeo"
    "video_promotion" -> "Impulsionamento de vídeo"
    "live_gift" -> "Presente em live"
    "store_visit" -> "Visita à loja"
    "purchase" -> "Compra"
    "ad_watched" -> "Anúncio assistido"
    else -> reason.replace('_', ' ').replaceFirstChar { it.uppercase() }
}

private suspend fun scrollToHistory(listState: LazyListState) {
    listState.animateScrollToItem(4)
}

private fun filterTransactionsByPeriod(
    transactions: List<PointTransaction>,
    period: WalletPeriod,
): List<PointTransaction> {
    val days = period.days ?: return transactions
    val today = LocalDate.now(ZoneId.systemDefault())
    val cutoff = today.minusDays(days - 1)

    return transactions.filter { transaction ->
        val date = parseWalletDate(transaction.createdAt)
        date == null || !date.isBefore(cutoff)
    }
}

private fun walletTrendSeries(
    transactions: List<PointTransaction>,
    currentBalance: Int,
    days: Long,
): List<Int> {
    val safeDays = days.coerceIn(7, 90).toInt()
    val today = LocalDate.now(ZoneId.systemDefault())
    val start = today.minusDays((safeDays - 1).toLong())

    val dailyDelta = transactions
        .mapNotNull { transaction ->
            parseWalletDate(transaction.createdAt)?.let { date -> date to transaction.delta }
        }
        .filter { (date, _) -> !date.isBefore(start) && !date.isAfter(today) }
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, values) -> values.sum() }

    val totalWindowDelta = dailyDelta.values.sum()
    var running = currentBalance - totalWindowDelta

    return List(safeDays) { index ->
        val date = start.plusDays(index.toLong())
        running += dailyDelta[date] ?: 0
        running
    }
}

private fun parseWalletDate(value: String?): LocalDate? =
    value
        ?.takeIf { it.length >= 10 }
        ?.take(10)
        ?.let { raw -> runCatching { LocalDate.parse(raw) }.getOrNull() }

private fun formatWalletDate(value: String): String {
    val raw = value.take(10)
    val parts = raw.split("-")
    return if (parts.size == 3) {
        "${parts[2]}/${parts[1]}/${parts[0]}"
    } else {
        raw
    }
}

private fun formatWalletTimestamp(value: String): String {
    val date = formatWalletDate(value)
    val time = value.substringAfter('T', "").take(5)
    return if (time.length == 5) "$date $time" else date
}
