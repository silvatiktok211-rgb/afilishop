package com.afilishop.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private val PremiumOrange = Color(0xFFFF7A1A)
private val PremiumRed = Color(0xFFFF4D70)
private class PremiumPalette(val dark: Boolean) {
    val text = if (dark) Color(0xFFF7F7FA) else Color(0xFF202126)
    val muted = if (dark) Color(0xFFB3BAC5) else Color(0xFF5F626B)
    val border = if (dark) Color(0xFF434B56) else Color(0xFFD1D4DC)
    val accent = if (dark) PremiumOrange else Color(0xFFAB4200)
    val destructive = if (dark) PremiumRed else Color(0xFFB51D40)
    val panel = Brush.verticalGradient(if (dark) listOf(Color(0xFF1D2630), Color(0xFF15191F), Color(0xFF111418)) else listOf(Color.White, Color(0xFFF3F4F7)))
    val neutral = Brush.verticalGradient(if (dark) listOf(Color(0xFF2C333D), Color(0xFF1D2229)) else listOf(Color(0xFFF9F9FB), Color(0xFFE9EBF0)))
    val field = if (dark) Color(0xFF15191F) else Color(0xFFF8F9FB)
}

@Composable
private fun PremiumPanel(
    dark: Boolean,
    modifier: Modifier = Modifier,
    radius: Int = 24,
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = PremiumPalette(dark)
    val shape = RoundedCornerShape(radius.dp)
    Column(modifier.clip(shape).background(p.panel).border(1.dp, p.border, shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

@Composable
internal fun PremiumActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    dark: Boolean = true,
    primary: Boolean = false,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val p = PremiumPalette(dark)
    val shape = RoundedCornerShape(16.dp)
    val brush = if (!primary) p.neutral else if (enabled) {
        Brush.verticalGradient(listOf(Color(0xFFFF800C), Color(0xFFCE4B00)))
    } else Brush.verticalGradient(listOf(Color(0xFF815032), Color(0xFF633B26)))
    Row(
        modifier.clip(shape).background(brush).border(1.dp, if (primary) PremiumOrange.copy(alpha = if (enabled) .75f else .22f) else p.border, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).heightIn(min = 48.dp)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        val foreground = if (primary) Color.White.copy(alpha = if (enabled) 1f else .58f) else p.text
        if (icon != null) {
            Icon(icon, null, Modifier.size(20.dp), tint = foreground)
            Spacer(Modifier.width(8.dp))
        }
        Text(label, color = foreground, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}

@Composable
private fun PremiumDialog(
    dark: Boolean,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 24.dp).imePadding(), contentAlignment = Alignment.Center) {
            val availableHeight = (maxHeight - 32.dp).coerceAtLeast(120.dp)
            PremiumPanel(dark, Modifier.widthIn(max = 420.dp).fillMaxWidth()) {
                Column(Modifier.heightIn(max = availableHeight).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
            }
        }
    }
}

@Composable
private fun PremiumField(
    value: String,
    onValueChange: (String) -> Unit,
    dark: Boolean,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    singleLine: Boolean = false,
    minLines: Int = 1,
    maxLines: Int = 4,
) {
    val p = PremiumPalette(dark)
    OutlinedTextField(
        value = value, onValueChange = onValueChange, modifier = modifier.fillMaxWidth(),
        label = label?.let { { Text(it) } },
        placeholder = placeholder?.let { { Text(it, color = p.muted) } },
        singleLine = singleLine, minLines = minLines, maxLines = if (singleLine) 1 else maxLines,
        shape = RoundedCornerShape(16.dp),
        textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = p.field, unfocusedContainerColor = p.field,
            focusedTextColor = p.text, unfocusedTextColor = p.text,
            focusedLabelColor = p.accent, unfocusedLabelColor = p.muted,
            focusedBorderColor = p.accent, unfocusedBorderColor = p.border,
            cursorColor = p.accent,
        ),
    )
}

@Composable
internal fun PremiumReportDialog(
    reason: String,
    onReasonChange: (String) -> Unit,
    dark: Boolean,
    canReport: Boolean,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit,
) {
    val p = PremiumPalette(dark)
    PremiumDialog(dark, onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(15.dp)).background(PremiumOrange.copy(alpha = .15f)),
                contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Flag, null, Modifier.size(27.dp), tint = p.accent)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Denunciar usuário", color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("Informe o motivo da denúncia.", color = p.muted, fontSize = 14.sp)
            }
        }
        PremiumField(reason, onReasonChange, dark, placeholder = "Ex.: spam, golpe, assédio...", minLines = 3, maxLines = 5)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PremiumActionButton("Cancelar", onDismiss, Modifier.weight(1f), dark = dark)
            PremiumActionButton("Denunciar", onSubmit, Modifier.weight(1f), dark = dark,
                primary = true, enabled = reason.isNotBlank() && canReport)
        }
    }
}

@Composable
private fun PremiumMenuRow(label: String, icon: ImageVector, onClick: () -> Unit, destructive: Boolean = false) {
    val p = PremiumPalette(true)
    val shape = RoundedCornerShape(14.dp)
    val fill = if (destructive) Brush.horizontalGradient(listOf(Color(0xFF351921), Color(0xFF26161A))) else p.neutral
    Row(Modifier.fillMaxWidth().clip(shape).background(fill)
        .border(1.dp, if (destructive) PremiumRed.copy(alpha = .5f) else p.border, shape)
        .clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Icon(icon, null, Modifier.size(24.dp), tint = if (destructive) p.destructive else p.accent)
        Text(label, Modifier.weight(1f), color = if (destructive) p.destructive else p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Icon(Icons.Default.ChevronRight, null, Modifier.size(20.dp), tint = if (destructive) p.destructive else p.muted)
    }
}

@Composable
internal fun PremiumConversationMenu(
    title: String,
    pinned: Boolean,
    favorite: Boolean,
    muted: Boolean,
    quickActions: Boolean,
    onDismiss: () -> Unit,
    onPin: () -> Unit,
    onFavorite: () -> Unit,
    onMute: () -> Unit,
    onDelete: () -> Unit,
) {
    PremiumDialog(true, onDismiss) {
        Text(title, Modifier.fillMaxWidth().padding(vertical = 4.dp), color = Color.White, fontSize = 20.sp,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        if (!quickActions) {
            PremiumMenuRow(if (pinned) "Desafixar" else "Fixar", Icons.Outlined.PushPin, onPin)
            PremiumMenuRow(if (favorite) "Remover dos favoritos" else "Favoritar", Icons.Outlined.StarBorder, onFavorite)
        }
        PremiumMenuRow(if (muted) "Ativar notificações" else "Silenciar",
            if (muted) Icons.Outlined.Notifications else Icons.Outlined.NotificationsOff, onMute)
        PremiumMenuRow("Excluir", Icons.Outlined.DeleteOutline, onDelete, destructive = true)
        HorizontalDivider(color = Color.White.copy(alpha = .10f))
        PremiumActionButton("Cancelar", onDismiss, Modifier.fillMaxWidth(), dark = true)
    }
}

@Composable
private fun ProfileEditorAction(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Row(modifier.clip(RoundedCornerShape(10.dp)).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .heightIn(min = 44.dp).padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val color = PremiumOrange.copy(alpha = if (enabled) 1f else .48f)
        Icon(icon, null, Modifier.size(21.dp), tint = color)
        Text(label, Modifier.weight(1f, fill = false), color = color, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun PremiumProfileEditor(
    displayName: String,
    bio: String,
    onDisplayNameChange: (String) -> Unit,
    onBioChange: (String) -> Unit,
    hasCover: Boolean,
    coverSaving: Boolean,
    uploading: Boolean,
    accountMessage: String?,
    onChooseCover: () -> Unit,
    onRemoveCover: () -> Unit,
    onChooseFrame: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = PremiumPalette(true)
    PremiumPanel(true, modifier, radius = 20) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(4.dp).height(23.dp).clip(RoundedCornerShape(4.dp)).background(PremiumOrange))
            Text("Editar perfil", color = p.text, fontWeight = FontWeight.Bold, fontSize = 21.sp)
        }
        Text("Toque na câmera da foto para alterar sua imagem.", color = p.muted, fontSize = 13.sp)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ProfileEditorAction(if (coverSaving) "Salvando capa…" else "Imagem ou GIF de capa", Icons.Outlined.Image,
                onChooseCover, Modifier.weight(1f), enabled = !coverSaving)
            if (hasCover) {
                Box(Modifier.width(1.dp).height(24.dp).background(p.border))
                ProfileEditorAction("Remover", Icons.Outlined.DeleteOutline, onRemoveCover, enabled = !coverSaving)
            }
        }
        HorizontalDivider(color = p.border.copy(alpha = .6f))
        ProfileEditorAction("Escolher moldura", Icons.Outlined.WorkspacePremium, onChooseFrame, Modifier.fillMaxWidth())
        PremiumField(displayName, onDisplayNameChange, true, label = "Nome de exibição", singleLine = true)
        PremiumField(bio, onBioChange, true, label = "Bio", maxLines = 4)
        Text("${bio.length}/160", color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(start = 10.dp))
        PremiumActionButton(if (uploading) "Enviando foto…" else "Salvar alterações", onSave, Modifier.fillMaxWidth(),
            dark = true, primary = true, enabled = displayName.trim().length >= 2 && !uploading, icon = Icons.Default.Check)
        accountMessage?.let { Text(it, color = p.accent, fontSize = 13.sp) }
    }
}

@Composable
internal fun PremiumVisitButton(onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(Modifier.clip(shape).background(Brush.verticalGradient(listOf(Color(0xFF352317), Color(0xFF201A17))))
        .border(1.dp, PremiumOrange.copy(alpha = .45f), shape).clickable(role = Role.Button, onClick = onClick)
        .heightIn(min = 42.dp).padding(horizontal = 14.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Visibility, null, Modifier.size(19.dp), tint = PremiumOrange)
        Text("Visitas", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}
