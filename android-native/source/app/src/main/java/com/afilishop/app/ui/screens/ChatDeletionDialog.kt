package com.afilishop.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private val DeleteAccent = Color(0xFFFF7900)
private val DeleteMuted = Color(0xFFC0C0C5)

/** Approved AfiliShop destructive-action design; actual deletion semantics stay server-owned. */
@Composable
internal fun ChatDeletionDialog(
    conversation: Boolean,
    busy: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false,
            dismissOnBackPress = !busy, dismissOnClickOutside = !busy),
    ) {
        val shape = RoundedCornerShape(24.dp)
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp)
                .widthIn(max = 420.dp).clip(shape)
                .background(Brush.verticalGradient(listOf(Color(0xFF382017), Color(0xFF171719), Color(0xFF171719), Color(0xFF281B17))))
                .border(1.dp, Brush.linearGradient(listOf(DeleteAccent, Color(0xFF6E4940), Color(0xFFB75B37))), shape),
        ) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.padding(top = 8.dp).size(68.dp).clip(RoundedCornerShape(20.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFFFC790A), Color(0xFF963000))))
                        .border(1.5.dp, Color(0xFFFFA134), RoundedCornerShape(20.dp)),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Outlined.Delete, null, tint = Color.White, modifier = Modifier.size(36.dp)) }
                Spacer(Modifier.height(12.dp))
                Text(if (conversation) "Excluir conversa?" else "Excluir mensagem?",
                    color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center, lineHeight = 28.sp)
                Spacer(Modifier.height(8.dp))
                Text(
                    if (conversation) "A conversa sairá da sua lista. Se chegar uma nova mensagem, ela pode aparecer novamente."
                    else "A mensagem que você enviou deixará de aparecer na conversa para os dois participantes.",
                    color = DeleteMuted, fontSize = 15.sp, lineHeight = 21.sp, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF202023))
                        .border(1.dp, Color(0xFF39393D), RoundedCornerShape(16.dp)).padding(12.dp),
                ) {
                    DeletionInfoRow(Icons.Outlined.VerifiedUser, "Registros de segurança",
                        "Dados podem ser preservados para denúncias e moderação.")
                    HorizontalDivider(Modifier.padding(vertical = 10.dp), color = Color(0xFF3A3A3F))
                    DeletionInfoRow(Icons.Outlined.Lock, "Sua privacidade",
                        if (conversation) "A exclusão apenas remove a conversa da sua lista."
                        else "A exclusão vale somente para mensagens que você enviou.")
                }
                error?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(it, color = Color(0xFFFF9A90), fontSize = 13.sp, lineHeight = 18.sp)
                }
                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val buttonShape = RoundedCornerShape(14.dp)
                    Box(
                        Modifier.weight(1f).heightIn(min = 48.dp).clip(buttonShape)
                            .background(Color(0xFF2C2C30)).border(1.dp, Color(0xFF48484B), buttonShape)
                            .clickable(enabled = !busy, role = Role.Button, onClick = onDismiss).padding(8.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text("Cancelar", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
                    Row(
                        Modifier.weight(1f).heightIn(min = 48.dp).clip(buttonShape)
                            .background(Brush.verticalGradient(listOf(Color(0xFFFF9B15), Color(0xFFF06405))))
                            .border(1.dp, Color(0xFFFFA333), buttonShape)
                            .clickable(enabled = !busy, role = Role.Button, onClick = onConfirm).padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                        else Icon(Icons.Outlined.Delete, null, tint = Color.White, modifier = Modifier.size(19.dp))
                        Text(if (busy) "Excluindo…" else "Excluir", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            IconButton(onClick = onDismiss, enabled = !busy,
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(32.dp)
                    .clip(CircleShape).background(Color.White.copy(alpha = .08f))) {
                Icon(Icons.Default.Close, "Fechar", tint = Color.White, modifier = Modifier.size(19.dp))
            }
        }
    }
}

@Composable
private fun DeletionInfoRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, description: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, null, tint = DeleteAccent, modifier = Modifier.size(27.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(description, color = DeleteMuted, fontSize = 13.sp, lineHeight = 18.sp)
        }
    }
}
