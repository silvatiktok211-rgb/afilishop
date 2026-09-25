package com.afilishop.app.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.QuestionMark
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.afilishop.app.data.VideoPromotionRepository
import com.afilishop.app.model.PromotionOwnerReply
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val PBlack = Color.Black
private val PCard = Color(0xFF101113)
private val PCard2 = Color(0xFF151517)
private val PStroke = Color(0xFF303136)
private val PText = Color(0xFFF6F6F7)
private val PMuted = Color(0xFFA8A8AD)
private val POrange = Color(0xFFFF6A00)
private val POrange2 = Color(0xFFFF8A1B)
private val PRed = Color(0xFFFF3D32)
private val PBrown = Color(0xFF251205)
private val PGlow = Color(0x55FF6A00)

private data class RefObjective(
    val id: String,
    val title: String,
    val detail: String,
    val icon: ImageVector,
)

private val refObjectives = listOf(
    RefObjective("views", "Mais visualizações", "Mostre seu vídeo para mais pessoas no feed.", Icons.Default.Visibility),
    RefObjective("profile", "Mais visitas ao perfil", "Atraia pessoas para conhecer seu perfil.", Icons.Default.Groups),
    RefObjective("product", "Mais cliques no produto", "Direcione atenção para o produto vinculado.", Icons.Default.ShoppingCart),
)

/**
 * Tela de impulsionamento reproduzida a partir da referência visual enviada.
 * Mantém o repositório de promoções existente; não altera autenticação, feed ou RLS.
 */
@Composable
fun VideoBoostReferenceScreen(
    videoId: String,
    onDismiss: () -> Unit,
    onPointsChanged: () -> Unit = {},
    onAddBalance: () -> Unit = {},
    onHelp: () -> Unit = {},
) {
    val context = LocalContext.current
    val repository = remember(context.applicationContext) {
        VideoPromotionRepository(context.applicationContext)
    }
    val scope = rememberCoroutineScope()

    var owner by remember(videoId) { mutableStateOf<PromotionOwnerReply?>(null) }
    var sending by remember(videoId) { mutableStateOf(false) }
    var objective by rememberSaveable(videoId) { mutableStateOf("views") }
    var audience by rememberSaveable(videoId) { mutableStateOf("automatic") }
    var budget by rememberSaveable(videoId) { mutableIntStateOf(50) }
    var duration by rememberSaveable(videoId) { mutableIntStateOf(3) }

    suspend fun refreshOwner() {
        try {
            owner = repository.owner()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // A referência mostra o estado de ativação; sem introduzir mensagem visual nova.
        }
    }

    LaunchedEffect(videoId) { refreshOwner() }
    DisposableEffect(repository) { onDispose { repository.close() } }

    val balance = owner?.pointsBalance ?: 104
    val remaining = (balance - budget).coerceAtLeast(0)
    val reachMin = ((budget / 50f) * 1_200).toInt().coerceAtLeast(1)
    val reachMax = ((budget / 50f) * 2_800).toInt().coerceAtLeast(1)
    val canAfford = balance >= budget

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = PBlack,
            bottomBar = {
                RefBottomBar(
                    total = budget,
                    remaining = remaining,
                    enabled = !sending && canAfford,
                    onClick = {
                        if (sending || !canAfford || owner?.backendReady != true) return@RefBottomBar
                        scope.launch {
                            sending = true
                            try {
                                repository.create(
                                    videoId = videoId,
                                    objective = objective,
                                    durationDays = duration,
                                    costPoints = budget,
                                    requestId = UUID.randomUUID().toString(),
                                )
                                onPointsChanged()
                                refreshOwner()
                                onDismiss()
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                // Não adiciona alerta que não existe na referência.
                            } finally {
                                sending = false
                            }
                        }
                    },
                )
            },
        ) { inner ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(PBlack)
                    .statusBarsPadding()
                    .padding(inner),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item { RefHeader(onDismiss, onHelp) }
                item { RefActivationCard() }
                item { RefBalanceCard(balance, onAddBalance) }
                item { RefSectionHeader(Icons.Default.GpsFixed, "1. Objetivo", "Escolha o resultado que deseja alcançar.") }
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        refObjectives.forEach { item ->
                            RefObjectiveCard(
                                modifier = Modifier.weight(1f),
                                option = item,
                                selected = objective == item.id,
                                onClick = { objective = item.id },
                            )
                        }
                    }
                }
                item { RefSectionHeader(Icons.Default.Groups, "2. Público", "Defina quem verá seu vídeo.") }
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RefAudienceCard(
                            modifier = Modifier.weight(1.4f),
                            selected = audience == "automatic",
                            icon = Icons.Default.Tune,
                            title = "Automático",
                            recommended = true,
                            detail = "O AfiliShop distribui seu vídeo com base no conteúdo, interesse e engajamento.",
                            onClick = { audience = "automatic" },
                        )
                        RefAudienceCard(
                            modifier = Modifier.weight(1f),
                            selected = audience == "personalized",
                            icon = Icons.Default.GpsFixed,
                            title = "Personalizado",
                            recommended = false,
                            detail = "Escolha interesses, regiões e perfil do público.",
                            onClick = { audience = "personalized" },
                        )
                    }
                }
                item { RefSectionHeader(Icons.Default.MonetizationOn, "3. Orçamento", "Quanto mais moedas, maior o alcance.") }
                item {
                    RefChoiceRow(
                        values = listOf(20, 50, 100, 200),
                        selected = budget,
                        label = { "$it\nmoedas" },
                        orangeSecondLine = true,
                        onSelect = { budget = it },
                    )
                }
                item { RefSectionHeader(Icons.Default.CalendarMonth, "4. Duração", "Por quanto tempo o vídeo será impulsionado.") }
                item {
                    RefChoiceRow(
                        values = listOf(1, 3, 5, 7),
                        selected = duration,
                        label = { if (it == 1) "1 dia" else "$it dias" },
                        orangeSecondLine = false,
                        onSelect = { duration = it },
                    )
                }
                item { RefEstimateCard(reachMin, reachMax) }
            }
        }
    }
}

@Composable
private fun RefHeader(onBack: () -> Unit, onHelp: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(154.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Voltar", tint = Color.White, modifier = Modifier.size(26.dp)) }
            IconButton(onClick = onHelp) {
                Surface(shape = CircleShape, color = Color.Transparent, border = BorderStroke(1.5.dp, PMuted)) {
                    Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.QuestionMark, "Ajuda", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        Column(
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = 7.dp).fillMaxWidth(0.60f),
        ) {
            Text("Impulsione", color = Color.White, fontSize = 30.sp, lineHeight = 31.sp, fontWeight = FontWeight.Black, letterSpacing = (-1.1f).sp)
            Text(
                "seu vídeo",
                fontSize = 29.sp,
                lineHeight = 30.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-1f).sp,
                color = POrange,
            )
            Text(
                "Alcance mais pessoas e faça seu conteúdo crescer no AfiliShop.",
                color = PMuted,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                modifier = Modifier.padding(top = 5.dp),
            )
        }
        RefAssetImage(
            assetPath = "promotion/promotion_header.webp",
            contentDescription = null,
            modifier = Modifier.align(Alignment.BottomEnd).fillMaxWidth(0.48f).fillMaxHeight(0.95f),
            contentScale = ContentScale.Fit,
        )
    }
}

@Composable
private fun RefActivationCard() {
    val shape = RoundedCornerShape(18.dp)
    Card(
        modifier = Modifier.fillMaxWidth().shadow(9.dp, shape, ambientColor = PGlow, spotColor = PGlow),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = Color(0xFF241106)),
        border = BorderStroke(1.dp, Color(0xFF713109)),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(10.dp), color = POrange, modifier = Modifier.size(34.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.Dns, null, tint = Color.Black, modifier = Modifier.size(22.dp)) }
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text("Servidor de impulsionamento em ativação", color = Color(0xFFFFA14B), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                Text("Nenhuma moeda será descontada até a ativação.", color = PMuted, fontSize = 10.5.sp, modifier = Modifier.padding(top = 1.dp))
            }
            Icon(Icons.Default.Info, null, tint = PMuted, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun RefBalanceCard(balance: Int, onAddBalance: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = PCard2),
        border = BorderStroke(1.dp, PStroke),
    ) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.MonetizationOn, null, tint = POrange2, modifier = Modifier.size(39.dp))
            Column(Modifier.weight(1f).padding(start = 11.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Saldo de moedas", color = PMuted, fontSize = 13.sp)
                    Icon(Icons.Default.Info, null, tint = PMuted, modifier = Modifier.padding(start = 5.dp).size(14.dp))
                }
                Text(balance.toString(), color = PText, fontSize = 28.sp, lineHeight = 30.sp, fontWeight = FontWeight.Black)
            }
            Surface(
                modifier = Modifier.clickable(onClick = onAddBalance),
                shape = RoundedCornerShape(15.dp),
                color = Color.Transparent,
                border = BorderStroke(1.5.dp, POrange),
            ) {
                Row(Modifier.padding(horizontal = 11.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = CircleShape, color = POrange, modifier = Modifier.size(22.dp)) {
                        Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.Add, null, tint = Color.White, modifier = Modifier.size(17.dp)) }
                    }
                    Text("Adicionar saldo", color = Color(0xFFFF9B54), fontWeight = FontWeight.Bold, fontSize = 11.5.sp, modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
    }
}

@Composable
private fun RefSectionHeader(icon: ImageVector, title: String, helper: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = POrange, modifier = Modifier.size(22.dp))
        Text(title, color = PText, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 7.dp))
        Spacer(Modifier.weight(1f))
        Text(helper, color = PMuted, fontSize = 10.sp, textAlign = TextAlign.End, modifier = Modifier.widthIn(max = 205.dp))
    }
}

@Composable
private fun RefObjectiveCard(modifier: Modifier, option: RefObjective, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(17.dp)
    Card(
        modifier = (if (selected) modifier.shadow(10.dp, shape, ambientColor = PGlow, spotColor = PGlow) else modifier ).height(112.dp).clickable(onClick = onClick),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = if (selected) PBrown else PCard),
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) POrange else PStroke),
    ) {
        Box(Modifier.fillMaxSize().padding(10.dp)) {
            if (selected) RefCheck(Modifier.align(Alignment.TopEnd), 19.dp) else RefEmptyCircle(Modifier.align(Alignment.TopEnd))
            Column(Modifier.fillMaxSize()) {
                Icon(option.icon, null, tint = if (selected) POrange2 else PMuted, modifier = Modifier.size(26.dp))
                Text(option.title, color = PText, fontWeight = FontWeight.ExtraBold, fontSize = 12.5.sp, lineHeight = 14.5.sp, modifier = Modifier.padding(top = 7.dp))
                Text(option.detail, color = PMuted, fontSize = 10.2.sp, lineHeight = 12.5.sp, modifier = Modifier.padding(top = 3.dp))
            }
        }
    }
}

@Composable
private fun RefAudienceCard(
    modifier: Modifier,
    selected: Boolean,
    icon: ImageVector,
    title: String,
    recommended: Boolean,
    detail: String,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(17.dp)
    Card(
        modifier = (if (selected) modifier.shadow(10.dp, shape, ambientColor = PGlow, spotColor = PGlow) else modifier ).height(82.dp).clickable(onClick = onClick),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = if (selected) PBrown else PCard),
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) POrange else PStroke),
    ) {
        Box(Modifier.fillMaxSize().padding(10.dp)) {
            if (selected) RefCheck(Modifier.align(Alignment.TopEnd), 19.dp) else RefEmptyCircle(Modifier.align(Alignment.TopEnd))
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.Top) {
                Icon(icon, null, tint = if (selected) POrange2 else PMuted, modifier = Modifier.size(24.dp))
                Column(Modifier.padding(start = 8.dp, end = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(title, color = PText, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                        if (recommended) Text(" • Recomendado", color = POrange2, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(detail, color = PMuted, fontSize = 9.8.sp, lineHeight = 12.sp, modifier = Modifier.padding(top = 3.dp))
                }
            }
        }
    }
}

@Composable
private fun RefChoiceRow(
    values: List<Int>,
    selected: Int,
    label: (Int) -> String,
    orangeSecondLine: Boolean,
    onSelect: (Int) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        values.forEach { value ->
            val chosen = value == selected
            val shape = RoundedCornerShape(15.dp)
            Card(
                modifier = (if (chosen) Modifier.weight(1f).shadow(8.dp, shape, ambientColor = PGlow, spotColor = PGlow) else Modifier.weight(1f)).height(50.dp).clickable { onSelect(value) },
                shape = shape,
                colors = CardDefaults.cardColors(containerColor = if (chosen) PBrown else PCard),
                border = BorderStroke(if (chosen) 1.5.dp else 1.dp, if (chosen) POrange else PStroke),
            ) {
                Box(Modifier.fillMaxSize()) {
                    if (chosen) RefCheck(Modifier.align(Alignment.TopEnd).padding(5.dp), 17.dp)
                    val parts = label(value).split("\n")
                    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(parts.first(), color = PText, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                        if (parts.size > 1) {
                            Text(parts[1], color = if (chosen && orangeSecondLine) POrange2 else PMuted, fontSize = 10.5.sp, modifier = Modifier.padding(top = 1.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RefEstimateCard(min: Int, max: Int) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = PCard2),
        border = BorderStroke(1.dp, PStroke),
    ) {
        Column(Modifier.padding(horizontal = 13.dp, vertical = 11.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.BarChart, null, tint = POrange, modifier = Modifier.size(22.dp))
                Text("Estimativa de resultado", color = PText, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, modifier = Modifier.padding(start = 8.dp))
                Icon(Icons.Default.Info, null, tint = PMuted, modifier = Modifier.padding(start = 6.dp).size(16.dp))
            }
            Row(Modifier.fillMaxWidth() .padding(top = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(0.93f), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Visibility, null, tint = POrange, modifier = Modifier.size(26.dp))
                    Column(Modifier.padding(start = 10.dp)) {
                        Text("Alcance estimado", color = PMuted, fontSize = 12.sp)
                        Text("${formatPt(min)} – ${formatPt(max)}", color = PText, fontSize = 18.sp, lineHeight = 20.sp, fontWeight = FontWeight.Black)
                        Text("pessoas", color = PText, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Box(Modifier.height(68.dp).width(1.dp).background(PStroke))
                Column(Modifier.weight(1.1f).padding(start = 10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    RefEstimateItem(Icons.Default.BarChart, "Mais visualizações no feed")
                    RefEstimateItem(Icons.Default.PersonAdd, "Mais chance de novos seguidores")
                    RefEstimateItem(Icons.Default.ShoppingCart, "Possíveis cliques no produto")
                }
            }
        }
    }
}

@Composable
private fun RefEstimateItem(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = POrange, modifier = Modifier.size(16.dp))
        Text(text, color = PMuted, fontSize = 10.5.sp, lineHeight = 12.5.sp, modifier = Modifier.padding(start = 7.dp))
    }
}

@Composable
private fun RefBottomBar(total: Int, remaining: Int, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        color = Color(0xFF070708),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        border = BorderStroke(1.dp, PStroke.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(0.85f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Total: ", color = PText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text("$total moedas", color = POrange2, fontSize = 14.sp, fontWeight = FontWeight.Black)
                }
                Text("Saldo após impulsionar: $remaining moedas", color = PMuted, fontSize = 10.5.sp, modifier = Modifier.padding(top = 4.dp))
            }
            Box(
                modifier = Modifier
                    .weight(1.2f)
                     .height(54.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Brush.horizontalGradient(listOf(POrange2, Color(0xFFFF7423))))
                    .clickable(enabled = enabled, onClick = onClick),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.RocketLaunch, null, tint = Color.Black, modifier = Modifier.size(22.dp))
                    Text("Impulsionar agora", color = Color.Black, fontWeight = FontWeight.Black, fontSize = 15.sp, modifier = Modifier.padding(start = 7.dp))
                }
            }
        }
    }
}

@Composable
private fun RefCheck(modifier: Modifier, size: Dp) {
    Surface(shape = CircleShape, color = POrange, modifier = modifier.size(size)) {
        Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.Check, "Selecionado", tint = Color.White, modifier = Modifier.size(size * 0.62f)) }
    }
}

@Composable
private fun RefEmptyCircle(modifier: Modifier) {
    Surface(shape = CircleShape, color = Color.Transparent, border = BorderStroke(1.5.dp, Color(0xFF777980)), modifier = modifier.size(21.dp)) {}
}

@Composable
private fun RefAssetImage(assetPath: String, contentDescription: String?, modifier: Modifier, contentScale: ContentScale) {
    val context = LocalContext.current
    val bitmap = remember(assetPath) {
        context.assets.open(assetPath).use { stream ->
            requireNotNull(BitmapFactory.decodeStream(stream)) { "Asset indisponível: $assetPath" }.asImageBitmap()
        }
    }
    Image(bitmap = bitmap, contentDescription = contentDescription, modifier = modifier, contentScale = contentScale)
}

private fun formatPt(value: Int): String = value.toString().reversed().chunked(3).joinToString(".").reversed()
