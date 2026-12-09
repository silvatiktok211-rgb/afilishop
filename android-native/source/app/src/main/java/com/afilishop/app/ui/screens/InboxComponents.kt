package com.afilishop.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.DpOffset
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.HeadsetMic
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

internal object InboxTokens {
    val Background = Color(0xFF000000)
    val Chip = Color(0xFF1F1F1F)
    val SelectedBackground = Color(0xFF0B3C4C)
    val SelectedText = Color(0xFF20D5EC)
    val Secondary = Color(0xFF8A8A8A)
    val Badge = Color(0xFFFE2C55)
    val Star = Color(0xFFFFC93C)
}

@Composable
internal fun InboxHeader(
    activityStatus: Boolean?,
    onAdd: () -> Unit,
    onSearch: () -> Unit,
    onStatus: () -> Unit,
    onOptions: () -> Unit,
    statusMenu: @Composable () -> Unit,
    optionsMenu: @Composable () -> Unit,
) {
    Box(Modifier.fillMaxWidth().height(56.dp).background(InboxTokens.Background).padding(horizontal = 12.dp)) {
        IconButton(onClick = onAdd, modifier = Modifier.align(Alignment.CenterStart)) {
            Icon(Icons.Default.PersonAdd, "Nova conversa", tint = Color.White, modifier = Modifier.size(26.dp))
        }
        Row(Modifier.align(Alignment.Center).padding(start = 8.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Mensagens", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Box {
                Row(Modifier.clip(RoundedCornerShape(8.dp)).background(InboxTokens.Chip).clickable(onClick = onStatus)
                    .height(22.dp).padding(horizontal = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(if (activityStatus == true) Color(0xFF19F2A0) else InboxTokens.Secondary))
                    Icon(Icons.Default.ArrowDropDown, "Status de atividade", tint = InboxTokens.Secondary, modifier = Modifier.size(16.dp))
                }
                statusMenu()
            }
        }
        Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onSearch, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Default.Search, "Pesquisar", tint = Color.White, modifier = Modifier.size(26.dp))
            }
            Box {
                IconButton(onClick = onOptions, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Default.MoreHoriz, "Mais opções", tint = Color.White, modifier = Modifier.size(26.dp))
                }
                optionsMenu()
            }
        }
    }
}

/** Compact status popover, anchored to the activity indicator in InboxHeader. */
@Composable
internal fun InboxActivityStatusMenu(
    expanded: Boolean,
    activityStatus: Boolean?,
    enabled: Boolean,
    onDismiss: () -> Unit,
    onSelect: (Boolean) -> Unit,
) {
    val green = Color(0xFF19E6A0)
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier.width(216.dp),
        offset = DpOffset(0.dp, 6.dp),
        shape = RoundedCornerShape(16.dp),
        containerColor = Color(0xFF191C21),
        tonalElevation = 0.dp,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, Color(0xFF363A40)),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp).selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf(true, false).forEachIndexed { index, active ->
                val selected = activityStatus == active
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 4.dp),
                        color = Color(0xFF45494F),
                        thickness = 0.75.dp,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (!selected) Color.Transparent
                            else if (active) Color(0xFF1B332F)
                            else Color(0xFF30343B)
                        )
                        .selectable(selected = selected, enabled = enabled, role = Role.RadioButton) {
                            onSelect(active)
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                        if (active) {
                            Box(Modifier.size(11.dp).clip(CircleShape).background(green))
                        } else {
                            Icon(Icons.Default.VisibilityOff, contentDescription = null,
                                tint = Color(0xFFE2E5EA), modifier = Modifier.size(22.dp))
                        }
                    }
                    Text(
                        text = if (active) "Ativo" else "Ocultar status",
                        modifier = Modifier.weight(1f),
                        color = if (enabled) Color.White else Color(0xFF888C93),
                        fontSize = 16.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                    Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
                        if (selected) {
                            Box(
                                Modifier.size(22.dp).clip(CircleShape)
                                    .background(if (active) Color(0xFF079B64) else Color(0xFF606A76)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null,
                                    tint = Color.White, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun InboxUnreadBadge(count: Int) {
    if (count <= 0) return
    Box(Modifier.height(22.dp).widthIn(min = 22.dp).clip(CircleShape).background(InboxTokens.Badge).padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center) {
        Text(if (count >= 100) "99+" else count.toString(), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

internal enum class InboxFixedKind { ACTIVITY, SYSTEM, SUPPORT }

@Composable
internal fun InboxFixedRow(title: String, preview: String, time: String?, unread: Int, kind: InboxFixedKind, onClick: () -> Unit) {
    val icon = when (kind) {
        InboxFixedKind.ACTIVITY -> Icons.Default.Bolt
        InboxFixedKind.SYSTEM -> Icons.Default.Inbox
        InboxFixedKind.SUPPORT -> Icons.Default.HeadsetMic
    }
    val timeLabel = time?.let { runCatching {
        val instant = OffsetDateTime.parse(it).toInstant()
        val minutes = ChronoUnit.MINUTES.between(instant, Instant.now()).coerceAtLeast(0)
        when {
            minutes < 1 -> "agora"
            minutes < 60 -> "${minutes}m"
            minutes < 1440 -> "${minutes / 60}h"
            minutes < 2880 -> "1 dia"
            minutes < 10080 -> "${minutes / 1440} dias"
            else -> DateTimeFormatter.ofPattern("dd/MM").withZone(ZoneId.systemDefault()).format(instant)
        }
    }.getOrNull() }
    Row(Modifier.fillMaxWidth().heightIn(min = 76.dp).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(if (kind == InboxFixedKind.ACTIVITY) InboxTokens.Badge else Color(0xFF2B2B33)),
            contentAlignment = Alignment.Center) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(29.dp)) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color.White,
                fontWeight = if (unread > 0) FontWeight.SemiBold else FontWeight.Normal)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(preview.ifBlank { "Nenhuma novidade" }, color = if (unread > 0) Color.White else InboxTokens.Secondary,
                    fontWeight = if (unread > 0) FontWeight.SemiBold else FontWeight.Normal, fontSize = 15.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (timeLabel != null) Text(" · $timeLabel", color = InboxTokens.Secondary, fontSize = 14.sp, maxLines = 1)
            }
        }
        if (unread > 0 && kind == InboxFixedKind.SYSTEM) Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(InboxTokens.Badge))
        } else if (unread > 0) InboxUnreadBadge(unread)
        else Spacer(Modifier.width(22.dp))
    }
}

internal fun inboxPreview(raw: String?): String {
    val value = raw?.trim().orEmpty()
    return when (value.lowercase()) {
        "", "toque para abrir" -> "Nenhuma mensagem ainda"
        "image", "[image]", "foto", "[foto]" -> "Enviou uma foto"
        "audio", "[audio]", "áudio", "[áudio]" -> "Enviou um áudio"
        "video", "[video]", "vídeo", "[vídeo]" -> "Enviou um vídeo"
        else -> value
    }
}
