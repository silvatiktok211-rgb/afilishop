package com.afilishop.app.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage

internal data class ChatThemePreset(
    val id: String,
    val name: String,
    val group: String,
    val bubble: Color,
    val sky: List<Color>,
    val accent: Color,
    val art: Int,
)

internal val chatThemePresets = listOf(
    ChatThemePreset("original", "AfiliShop", "Em destaque", Color(0xFF9C400F), listOf(Color(0xFF050505), Color(0xFF101217)), Color(0xFFFF853B), 0),
    ChatThemePreset("aurora", "Aurora", "Em destaque", Color(0xFF56317D), listOf(Color(0xFF0D152E), Color(0xFF17444C), Color(0xFF211130)), Color(0xFF72F2C9), 1),
    ChatThemePreset("orbit", "Órbita", "Em destaque", Color(0xFF184A85), listOf(Color(0xFF070E22), Color(0xFF101F4D)), Color(0xFF6CB4FF), 2),
    ChatThemePreset("ember", "Chama solar", "Em destaque", Color(0xFF91334E), listOf(Color(0xFF281322), Color(0xFF9C442A), Color(0xFF321B2B)), Color(0xFFFFC071), 3),
    ChatThemePreset("coast", "Costa azul", "Natureza", Color(0xFF075D63), listOf(Color(0xFF0C3339), Color(0xFF1A747C), Color(0xFF101F38)), Color(0xFFA1E2D5), 4),
    ChatThemePreset("mountains", "Montanhas", "Natureza", Color(0xFF394D76), listOf(Color(0xFF101C36), Color(0xFF866C93), Color(0xFF202C42)), Color(0xFFDCC4DF), 5),
    ChatThemePreset("desert", "Deserto", "Natureza", Color(0xFF8A3C29), listOf(Color(0xFF3C2431), Color(0xFFB87454), Color(0xFF372328)), Color(0xFFFFC99D), 5),
    ChatThemePreset("forest", "Floresta", "Natureza", Color(0xFF32604B), listOf(Color(0xFF0A2225), Color(0xFF24584C)), Color(0xFF88C9A0), 5),
    ChatThemePreset("prism", "Prisma", "Abstratos", Color(0xFF713B89), listOf(Color(0xFF211738), Color(0xFF60538C), Color(0xFF1A3447)), Color(0xFFE7ABFA), 1),
    ChatThemePreset("neon", "Neon", "Abstratos", Color(0xFF234C9A), listOf(Color(0xFF090C21), Color(0xFF202B63)), Color(0xFF6E93FF), 1),
    ChatThemePreset("graphite", "Grafite", "Mínimo", Color(0xFF484B55), listOf(Color(0xFF111317), Color(0xFF282C35)), Color(0xFF8E98AE), 4),
    ChatThemePreset("lavender", "Lavanda", "Mínimo", Color(0xFF664A89), listOf(Color(0xFF211D34), Color(0xFF51476E)), Color(0xFFBCA8E6), 4),
    ChatThemePreset("sand", "Areia", "Mínimo", Color(0xFF765644), listOf(Color(0xFF2C2625), Color(0xFF65554A)), Color(0xFFE4C5A6), 4),
)

internal fun chatPreset(id: String) = chatThemePresets.firstOrNull { it.id == id } ?: chatThemePresets.first()

internal data class ConversationAppearance(
    val bubbleId: String = "original",
    val wallpaperId: String = "original",
    val photoUri: String? = null,
) {
    val bubbleColor: Color get() = chatPreset(bubbleId).bubble
    companion object {
        fun read(context: Context, owner: String, conversation: String): ConversationAppearance {
            val prefs = context.getSharedPreferences("afilishop_conversation_themes", Context.MODE_PRIVATE)
            val key = "$owner:$conversation"
            return ConversationAppearance(
                chatPreset(prefs.getString("$key:bubble", "original").orEmpty()).id,
                chatPreset(prefs.getString("$key:wallpaper", "original").orEmpty()).id,
                prefs.getString("$key:photo", null),
            )
        }
    }
    fun save(context: Context, owner: String, conversation: String) {
        val key = "$owner:$conversation"
        context.getSharedPreferences("afilishop_conversation_themes", Context.MODE_PRIVATE).edit()
            .putString("$key:bubble", bubbleId)
            .putString("$key:wallpaper", wallpaperId)
            .putString("$key:photo", photoUri)
            .apply()
    }
}

@Composable
internal fun ThemeWallpaper(appearance: ConversationAppearance, modifier: Modifier = Modifier) {
    val preset = chatPreset(appearance.wallpaperId)
    Box(modifier.background(Color(0xFF101217))) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Brush.verticalGradient(preset.sky))
            val w = size.width
            val h = size.height
            val accent = preset.accent
            when (preset.art) {
                1 -> {
                    for (i in 0..4) {
                        val y = h * (0.19f + i * 0.13f)
                        val path = Path().apply {
                            moveTo(-w * 0.1f, y + h * 0.12f)
                            cubicTo(w * 0.35f, y - h * 0.28f, w * 0.57f, y + h * 0.27f, w * 1.1f, y - h * 0.12f)
                        }
                        drawPath(path, accent.copy(alpha = 0.12f), style = Stroke(width = w * 0.11f))
                        drawPath(path, accent.copy(alpha = 0.38f), style = Stroke(width = w * 0.018f))
                    }
                }
                2, 3 -> {
                    for (i in 0..48) {
                        val x = ((i * 37 + 13) % 101) / 100f * w
                        val y = ((i * 67 + 29) % 103) / 103f * h
                        drawCircle(accent.copy(alpha = 0.15f + (i % 4) * 0.09f), radius = (i % 3 + 1) * w * 0.002f, center = Offset(x, y))
                    }
                    val center = Offset(w * 0.67f, h * 0.57f)
                    val radius = w * 0.35f
                    drawCircle(brush = Brush.radialGradient(listOf(accent.copy(alpha = 0.65f), Color.Transparent), center, radius * 1.5f), radius = radius * 1.5f, center = center)
                    drawCircle(Color(0xFF111526), radius, center)
                    drawCircle(accent.copy(alpha = 0.8f), radius, center, style = Stroke(width = w * 0.012f))
                    drawCircle(accent.copy(alpha = 0.12f), radius * 1.28f, center, style = Stroke(width = w * 0.005f))
                }
                4 -> {
                    for (i in 0..3) {
                        val y = h * (0.37f + i * 0.18f)
                        val wave = Path().apply {
                            moveTo(0f, y)
                            cubicTo(w * 0.28f, y - h * 0.27f, w * 0.65f, y + h * 0.19f, w, y - h * 0.09f)
                            lineTo(w, h)
                            lineTo(0f, h)
                            close()
                        }
                        drawPath(wave, accent.copy(alpha = 0.06f + i * 0.04f))
                        drawPath(wave, accent.copy(alpha = 0.16f), style = Stroke(width = w * 0.004f))
                    }
                }
                5 -> {
                    drawCircle(accent.copy(alpha = 0.8f), w * 0.15f, Offset(w * 0.70f, h * 0.29f))
                    for (i in 0..3) {
                        val base = h * (0.49f + i * 0.14f)
                        val ridge = Path().apply {
                            moveTo(0f, base)
                            for (j in 1..9) {
                                val peak = ((j * 31 + i * 17) % 9) / 9f
                                lineTo(w * j / 9f, base - h * 0.17f * peak)
                            }
                            lineTo(w, h)
                            lineTo(0f, h)
                            close()
                        }
                        drawPath(ridge, Color(0xFF101823).copy(alpha = 0.35f + i * 0.16f))
                    }
                }
            }
        }
        appearance.photoUri?.let { photo ->
            AsyncImage(
                model = photo,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (appearance.photoUri != null) 0.28f else 0.12f)))
    }
}

@Composable
internal fun ConversationThemeDialog(
    current: ConversationAppearance,
    onDismiss: () -> Unit,
    onApply: (ConversationAppearance) -> Unit,
) {
    val context = LocalContext.current
    var draft by remember(current) { mutableStateOf(current) }
    var mode by remember { mutableStateOf(0) }
    var photoError by remember { mutableStateOf(false) }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            photoError = false
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                draft = draft.copy(photoUri = uri.toString())
            } catch (_: SecurityException) {
                photoError = true
            }
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF101216),
            contentColor = Color.White,
        ) {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.ArrowBack, "Voltar", tint = Color.White) }
                    Text("Tema da conversa", modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 22.sp)
                    TextButton(onClick = { onApply(draft) }) { Text("Aplicar", color = Color(0xFFFF9654)) }
                }
                ThemePreview(draft, Modifier.fillMaxWidth().height(155.dp), sample = true)
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Temas", "Balão", "Papel de parede").forEachIndexed { index, label ->
                        FilterChip(selected = mode == index, onClick = { mode = index }, label = { Text(label, maxLines = 1, fontSize = 12.sp) })
                    }
                }
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (mode == 1) {
                        item {
                            Text("Cor do balão", color = Color.White, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                chatThemePresets.chunked(5).forEach { colors ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                                        colors.forEach { preset ->
                                            val selected = draft.bubbleId == preset.id
                                            Box(
                                                Modifier.size(45.dp).clip(CircleShape).background(preset.bubble)
                                                    .border(if (selected) 2.dp else 0.dp, if (selected) Color.White else Color.Transparent, CircleShape)
                                                    .clickable { draft = draft.copy(bubbleId = preset.id) },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                if (selected) Icon(Icons.Default.Check, preset.name, tint = Color.White)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        if (mode == 2) {
                            item {
                                OutlinedButton(onClick = { photoPicker.launch(arrayOf("image/*")) }, modifier = Modifier.fillMaxWidth()) {
                                    Icon(Icons.Default.Image, null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Escolher foto da galeria")
                                }
                                if (photoError) Text("Não foi possível manter acesso a esta foto.", color = Color(0xFFFFB5A4), fontSize = 12.sp)
                            }
                        }
                        chatThemePresets.groupBy { it.group }.forEach { (group, presets) ->
                            item(key = group) {
                                Text(group, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFE0E1E6))
                                Spacer(Modifier.height(8.dp))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(presets, key = { it.id }) { preset ->
                                        val selected = draft.wallpaperId == preset.id && draft.photoUri == null && (mode == 2 || draft.bubbleId == preset.id)
                                        val preview = ConversationAppearance(if (mode == 2) draft.bubbleId else preset.id, preset.id)
                                        Column(Modifier.width(105.dp).clickable {
                                            draft = if (mode == 2) draft.copy(wallpaperId = preset.id, photoUri = null)
                                            else ConversationAppearance(preset.id, preset.id)
                                        }) {
                                            Box {
                                                ThemePreview(preview, Modifier.fillMaxWidth().height(148.dp).border(if (selected) 2.dp else 0.dp, if (selected) Color(0xFFFF9654) else Color.Transparent, RoundedCornerShape(14.dp)))
                                                if (selected) Icon(Icons.Default.Check, "Selecionado", tint = Color.White, modifier = Modifier.align(Alignment.TopEnd).padding(5.dp).size(20.dp).background(Color(0xFF9C400F), CircleShape))
                                            }
                                            Text(preset.name, color = Color.White, fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        TextButton(onClick = { draft = ConversationAppearance() }) { Text("Restaurar padrão", color = Color(0xFFFF9654)) }
                        Text("O tema é visível apenas para você neste aparelho.", color = Color(0xFFA7ABB3), fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemePreview(appearance: ConversationAppearance, modifier: Modifier, sample: Boolean = false) {
    Box(modifier.clip(RoundedCornerShape(14.dp))) {
        ThemeWallpaper(appearance, Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().padding(if (sample) 14.dp else 9.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.align(Alignment.Start).fillMaxWidth(if (sample) 0.58f else 0.76f).background(Color(0xFF22252C), RoundedCornerShape(topStart = 2.dp, topEnd = 12.dp, bottomStart = 12.dp, bottomEnd = 12.dp)).padding(9.dp)) {
                if (sample) Text("Olá! Tudo bem?", color = Color.White, fontSize = 13.sp)
                else Spacer(Modifier.height(16.dp))
            }
            Box(Modifier.align(Alignment.End).fillMaxWidth(if (sample) 0.68f else 0.78f).background(appearance.bubbleColor, RoundedCornerShape(topStart = 12.dp, topEnd = 2.dp, bottomStart = 12.dp, bottomEnd = 12.dp)).padding(9.dp)) {
                if (sample) Text("Tudo ótimo! ✨", color = Color.White, fontSize = 13.sp)
                else Spacer(Modifier.height(16.dp))
            }
        }
    }
}
