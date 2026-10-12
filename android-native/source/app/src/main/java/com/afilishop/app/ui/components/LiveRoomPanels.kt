package com.afilishop.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import com.afilishop.app.model.*
import com.afilishop.app.ui.LiveSessionController
import com.afilishop.app.ui.NativeLiveState
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.util.Locale

internal fun liveNumber(value: Number): String = NumberFormat.getIntegerInstance(Locale.forLanguageTag("pt-BR")).format(value)

/** Reserve the ornament separately. The photo diameter never depends on keyboard height. */
@Composable
internal fun LiveProfileAvatar(id: String?, photo: String?, name: String?, diameter: Dp = 32.dp) {
    Box(Modifier.requiredSize(diameter / minimumProfileFramePhotoFraction), contentAlignment = Alignment.Center) {
        ProfileFrameAvatar(id, photo, displayName = name, photoDiameter = diameter)
    }
}

@Composable
internal fun KeepLiveScreenAwake(enabled: Boolean) {
    val view = LocalView.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(view, lifecycle, enabled) {
        val previous = view.keepScreenOn
        fun update() { view.keepScreenOn = enabled && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) }
        val observer = LifecycleEventObserver { _, _ -> update() }
        lifecycle.addObserver(observer); update()
        onDispose { lifecycle.removeObserver(observer); view.keepScreenOn = previous }
    }
}

@Composable
internal fun LiveEntranceBanner(notice: LiveEntranceNotice?, visible: Boolean, onFinished: (String) -> Unit) {
    LaunchedEffect(notice?.id) { notice?.let { delay(3_500); onFinished(it.id) } }
    AnimatedContent(
        targetState = notice?.takeIf { visible }, label = "Entrada na live",
        transitionSpec = { (fadeIn() + slideInHorizontally { -it / 3 }) togetherWith fadeOut() },
    ) { entry ->
        if (entry != null) Row(
            Modifier.fillMaxWidth().padding(bottom = 6.dp)
                .background(Brush.horizontalGradient(listOf(Color(0xFF663421), Color(0xE623232A))), RoundedCornerShape(20.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LiveProfileAvatar(entry.person.id, entry.person.avatarUrl, entry.person.displayName, 28.dp)
            Column(Modifier.weight(1f)) {
                Text(entry.person.displayName ?: "Participante", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (entry.follow) "Começou a seguir o criador" else "Chegou na live · boas-vindas!", color = Color(0xFFFFD0B8), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(if (entry.follow) Icons.Default.Favorite else Icons.Default.WavingHand, null, tint = Color(0xFFFFB78B), modifier = Modifier.size(20.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LiveAudienceSheet(room: LiveRoom, people: List<LivePerson>, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().heightIn(max = LocalConfiguration.current.screenHeightDp.dp * .72f).navigationBarsPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Público da live", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AudienceMetric("Assistindo agora", room.viewerCount?.let { liveNumber(it.coerceAtLeast(0)) } ?: "—", Icons.Default.Visibility, Modifier.weight(1f))
                AudienceMetric("Pico de público", room.peakViewers?.let { liveNumber(it.coerceAtLeast(0)) } ?: "—", Icons.Default.Groups, Modifier.weight(1f))
            }
            Text("Entradas recentes", style = MaterialTheme.typography.titleSmall)
            Text("Quem chegou enquanto você acompanhava. Essa lista não representa todo o público conectado.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (people.isEmpty()) Text("As próximas entradas aparecerão aqui.", Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(people, key = { it.id }) { person -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LiveProfileAvatar(person.id, person.avatarUrl, person.displayName)
                    Text(person.displayName ?: "Participante", Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                } }
            }
        }
    }
}

@Composable
private fun AudienceMetric(label: String, value: String, icon: ImageVector, modifier: Modifier) {
    Surface(modifier, shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LiveGiftSheet(state: NativeLiveState, controller: LiveSessionController, initialGift: String?, onDismiss: () -> Unit) {
    var selected by rememberSaveable { mutableStateOf(initialGift ?: state.gifts.firstOrNull()?.id) }
    var quantity by rememberSaveable { mutableIntStateOf(1) }
    val gift = state.gifts.firstOrNull { it.id == selected }
    val cost = gift?.totalCost(quantity) ?: 0L
    val insufficient = !state.balanceError && state.giftBalance?.let { cost > it } == true
    LaunchedEffect(Unit) { controller.prepareGifts() }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().heightIn(max = LocalConfiguration.current.screenHeightDp.dp * .84f).navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Um presente, um carinho", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("Para ${state.active?.live?.host?.displayName ?: "o criador"}", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Default.CardGiftcard, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
            }
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Toll, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Text(when { state.balanceLoading -> "Consultando saldo…"; state.balanceError -> "Saldo indisponível"; state.giftBalance != null -> "Seu saldo: ${liveNumber(state.giftBalance)} pontos"; else -> "Consultar saldo" }, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                    IconButton(onClick = { controller.refreshGiftBalance(force = true) }, enabled = !state.balanceLoading && !state.sendingGift) { Icon(Icons.Default.Refresh, "Atualizar saldo") }
                }
            }
            if (state.gifts.isEmpty()) Text("Nenhum presente disponível agora.", Modifier.padding(vertical = 24.dp))
            LazyVerticalGrid(GridCells.Adaptive(94.dp), Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 350.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.gifts, key = { it.id }) { item ->
                    val chosen = item.id == selected
                    Surface(onClick = { selected = item.id; controller.clearError() }, enabled = !state.sendingGift, shape = RoundedCornerShape(18.dp), border = BorderStroke(if (chosen) 2.dp else 1.dp, if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant), color = if (chosen) MaterialTheme.colorScheme.primaryContainer.copy(alpha = .5f) else MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Box(Modifier.fillMaxWidth().height(66.dp), contentAlignment = Alignment.Center) {
                                val artwork = state.giftImages[item.id] ?: item.imageUrl
                                var imageReady by remember(artwork) { mutableStateOf(false) }
                                if (!imageReady) Text(item.emoji ?: "🎁", fontSize = 36.sp)
                                artwork?.let { AsyncImage(it, null, Modifier.size(62.dp), contentScale = ContentScale.Fit, onSuccess = { imageReady = true }, onError = { imageReady = false }) }
                                if (chosen) Icon(Icons.Default.CheckCircle, null, Modifier.align(Alignment.TopEnd).size(18.dp), tint = MaterialTheme.colorScheme.primary)
                            }
                            Text(item.name, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                Icon(Icons.Default.Toll, null, Modifier.size(12.dp), tint = MaterialTheme.colorScheme.primary)
                                Text(liveNumber(item.costPoints), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
            if (gift != null) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Quantidade", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                    listOf(1, 5, 10).forEach { count -> FilterChip(selected = quantity == count, onClick = { quantity = count; controller.clearError() }, enabled = !state.sendingGift, label = { Text("×$count") }) }
                }
                state.giftReceipt?.let { Text("✓ ${it.name} ×${it.quantity} enviado!", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall) }
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                if (insufficient) Text("Saldo insuficiente. Atualize seu saldo se você acabou de receber pontos.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${gift.name} ×$quantity", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${liveNumber(cost)} pontos", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                AfiliButton(onClick = { controller.sendGift(gift, quantity) }, Modifier.fillMaxWidth().heightIn(min = 50.dp), enabled = !state.sendingGift && !insufficient) {
                    if (state.sendingGift) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(if (state.sendingGift) " Enviando…" else "Enviar presente")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LiveSettingsSheet(
    isHost: Boolean, mic: Boolean, camera: Boolean, quality: LiveVideoQuality,
    showEntrances: Boolean, showGifts: Boolean, effectSound: Boolean, keepAwake: Boolean,
    onMic: (Boolean) -> Unit, onCamera: (Boolean) -> Unit, onFlip: () -> Unit, onQuality: (LiveVideoQuality) -> Unit,
    onEntrances: (Boolean) -> Unit, onGifts: (Boolean) -> Unit, onSound: (Boolean) -> Unit, onAwake: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = LocalConfiguration.current.screenHeightDp.dp * .8f).navigationBarsPadding(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item { Text(if (isHost) "Controles do criador" else "Sua experiência na live", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 10.dp)) }
            if (isHost) {
                item { LiveSettingToggle(Icons.Default.Mic, "Microfone", if (mic) "Seu áudio está sendo transmitido" else "Seu áudio está desligado", mic, onMic) }
                item { LiveSettingToggle(Icons.Default.Videocam, "Câmera", if (camera) "Sua câmera está ligada" else "Seu vídeo está desligado", camera, onCamera) }
                item { OutlinedButton(onClick = onFlip, enabled = camera, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Cameraswitch, null); Spacer(Modifier.width(8.dp)); Text("Alternar câmera") } }
                item { Text("Qualidade da transmissão", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)) }
                items(LiveVideoQuality.entries) { option -> Row(Modifier.fillMaxWidth().clickable { onQuality(option) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = quality == option, onClick = { onQuality(option) })
                    Column { Text(option.title, fontWeight = FontWeight.Medium); Text(option.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                } }
                item { Text("A qualidade se adapta às condições da conexão e do aparelho.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            item { HorizontalDivider(Modifier.padding(vertical = 12.dp)); Text("Na sua tela", style = MaterialTheme.typography.titleSmall) }
            item { LiveSettingToggle(Icons.Default.WavingHand, "Boas-vindas", "Exibir entradas e animações de chegada", showEntrances, onEntrances) }
            item { LiveSettingToggle(Icons.Default.AutoAwesome, "Efeitos de presentes", "Mostrar as animações neste aparelho", showGifts, onGifts) }
            item { LiveSettingToggle(Icons.Default.VolumeUp, "Som dos efeitos", "Ouvir presentes e entradas neste aparelho", effectSound, onSound) }
            item { LiveSettingToggle(Icons.Default.LightMode, "Manter tela acesa", "Enquanto você acompanha esta live", keepAwake, onAwake) }
        }
    }
}

@Composable
private fun LiveSettingToggle(icon: ImageVector, title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.bodyLarge); Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Switch(checked = checked, onCheckedChange = onChange, modifier = Modifier.semantics { contentDescription = title })
    }
}
