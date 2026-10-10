package com.afilishop.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.FilterChip
import com.afilishop.app.model.FrameStyle
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import com.afilishop.app.ui.components.AfiliButton as Button
import com.afilishop.app.ui.components.AfiliCard as Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.afilishop.app.model.ProfileFrameSelection
import com.afilishop.app.model.ProfileFrames
import com.afilishop.app.ui.components.FrameAvatarPreview
import com.afilishop.app.ui.components.LocalProfileFrames
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun ProfileFramePicker(userId: String, avatarUrl: String?, onDismiss: () -> Unit) {
    val repository = LocalProfileFrames.current
    val scope = rememberCoroutineScope()
    var current by remember(userId) { mutableStateOf<ProfileFrameSelection?>(null) }
    var selected by remember(userId) { mutableStateOf<String?>(null) }
    var loading by remember(userId) { mutableStateOf(true) }
    var saving by remember(userId) { mutableStateOf(false) }
    var errorMessage by remember(userId) { mutableStateOf<String?>(null) }
    var refreshKey by remember(userId) { mutableStateOf(0) }

    LaunchedEffect(userId, refreshKey, repository) {
        loading = true
        errorMessage = null
        try {
            val loaded = repository?.refresh(userId) ?: error("As molduras ainda não estão disponíveis.")
            current = loaded
            selected = ProfileFrames.visibleFrame(loaded)?.id
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            current = null
            errorMessage = failure.message ?: "Não foi possível carregar. Tente novamente."
        } finally { loading = false }
    }

    var styleFilter by remember { mutableStateOf<FrameStyle?>(null) }
    val level = current?.level ?: 0
    val allowed = current != null && (selected == null || current?.benefitsActive == true) && ProfileFrames.canSelect(selected, level)
    Dialog(
        onDismissRequest = { if (!saving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = !saving, dismissOnClickOutside = !saving),
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(0.94f).fillMaxHeight(0.90f),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF101014),
            contentColor = Color.White,
        ) {
            Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Moldura de perfil", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    IconButton(onClick = onDismiss, enabled = !saving) { Icon(Icons.Default.Close, "Fechar") }
                }
                FrameAvatarPreview(avatarUrl, ProfileFrames.find(selected), Modifier.size(96.dp))
                Text(
                    if (current != null) "Nível $level · ${ProfileFrames.levelName(level)}" else "Escolha seu estilo",
                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                    color = Color(0xFFFFBA61),
                )
                Text("Veja a prévia e escolha uma moldura liberada.", style = MaterialTheme.typography.bodySmall, color = Color(0xFFBEBEC8))
                if (loading) CircularProgressIndicator(Modifier.padding(8.dp).size(24.dp))
                errorMessage?.let { message ->
                    Text(message, color = Color(0xFFFFB5B5), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                    TextButton(onClick = { refreshKey++ }, enabled = !loading && !saving) { Text("Tentar novamente") }
                }
                current?.let { progress ->
                    Text("Nível ${progress.level} · ${progress.xp} XP", fontWeight = FontWeight.Bold)
                    progress.nextLevelXp?.let { target -> Text("Próxima moldura: $target XP", style = MaterialTheme.typography.bodySmall) }
                    Text("Ganhe XP acessando o app, assistindo, comentando e interagindo. Após 4 dias sem acesso, as molduras ficam pausadas até você voltar.", style = MaterialTheme.typography.bodySmall)
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(null, FrameStyle.MASCULINE, FrameStyle.FEMININE).forEach { style ->
                        item {
                            FilterChip(
                                selected = styleFilter == style,
                                onClick = { styleFilter = style },
                                label = { Text(style?.label ?: "Todas") },
                            )
                        }
                    }
                }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(96.dp),
                    modifier = Modifier.weight(1f).padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        TextButton(onClick = { selected = null }, enabled = !saving) {
                            if (selected == null) Icon(Icons.Default.Check, null, Modifier.size(18.dp))
                            Text("Sem moldura", Modifier.padding(start = 6.dp))
                        }
                    }
                    for (group in 1..4) {
                        item(key = "level-$group", span = { GridItemSpan(maxLineSpan) }) {
                            Text("Nível $group · ${ProfileFrames.levelName(group)}", fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 6.dp))
                        }
                        items(ProfileFrames.all.filter { it.minimumLevel == group && (styleFilter == null || it.style == styleFilter) }, key = { it.id }) { frame ->
                            val unlocked = current?.benefitsActive == true && ProfileFrames.canSelect(frame.id, level)
                            Card(
                                onClick = { selected = frame.id },
                                enabled = !saving,
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF1B1B23)),
                                border = BorderStroke(if (selected == frame.id) 2.dp else 1.dp, if (selected == frame.id) Color(frame.color) else Color(0xFF30303A)),
                            ) {
                                Column(Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    FrameAvatarPreview(avatarUrl, frame, Modifier.size(66.dp))
                                    Text(frame.name, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(if (unlocked) Icons.Default.Check else Icons.Default.Lock, null, Modifier.size(12.dp), tint = Color(0xFFBCBCC9))
                                        Text(if (unlocked) "Liberada" else "Nível $group", style = MaterialTheme.typography.labelSmall, color = Color(0xFFBCBCC9), modifier = Modifier.padding(start = 3.dp))
                                    }
                                }
                            }
                        }
                    }
                }
                val selectedFrame = ProfileFrames.find(selected)
                if (current != null && !allowed && selectedFrame != null) {
                    Text("Disponível no nível ${selectedFrame.minimumLevel}.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 6.dp))
                }
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    enabled = allowed && !loading && !saving && selected != current?.selectedFrameId,
                    onClick = {
                        saving = true
                        errorMessage = null
                        scope.launch {
                            try {
                                repository?.select(userId, selected) ?: error("As molduras ainda não estão disponíveis.")
                                onDismiss()
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (failure: Exception) {
                                errorMessage = failure.message ?: "Não foi possível salvar. Tente novamente."
                            } finally { saving = false }
                        }
                    },
                ) {
                    Text(if (saving) "Salvando…" else if (selected == null) "Remover moldura" else "Usar moldura")
                }
            }
        }
    }
}

