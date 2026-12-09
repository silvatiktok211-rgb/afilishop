package com.afilishop.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal enum class VideoSafetyNotice(
    val code: String,
    val event: String,
    val title: String,
    val tint: Color,
    val background: Color,
    val icon: ImageVector,
) {
    Generated("ai_generated", "video_safety_ai", "Conteúdo gerado por IA", Color(0xFFBBD8FF), Color(0xE622426A), Icons.Default.AutoAwesome),
    Sensitive("sensitive_conflict", "video_safety_sensitive", "Conteúdo sensível", Color(0xFFFFDF85), Color(0xE65A471B), Icons.Default.Info),
    Dangerous("dangerous_activity", "video_safety_danger", "Atividade perigosa", Color(0xFFFFC59F), Color(0xE66B361E), Icons.Default.Warning),
    Adults("age_18", "video_safety_age", "Conteúdo para maiores de 18 anos", Color(0xFFE6CEFF), Color(0xE64B316D), Icons.Default.Lock),
    Review("under_review", "video_safety_review", "Publicação em revisão", Color(0xFFFFB4AB), Color(0xE66C2926), Icons.Default.Shield);

    companion object {
        fun forEvent(event: String?): VideoSafetyNotice? = entries.firstOrNull { it.event == event }
    }
}

// Only confirmed, server-owned notices. Never derive a label from caption, views,
// or a local model. This component has no dismiss or edit action.
@Composable
internal fun VideoSafetyLabels(codes: List<String>, modifier: Modifier = Modifier) {
    val notices = VideoSafetyNotice.entries.filter { it != VideoSafetyNotice.Review && it.code in codes }
    if (notices.isEmpty()) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        notices.forEach { notice ->
            Row(
                modifier = Modifier.background(notice.background, RoundedCornerShape(4.dp))
                    .heightIn(min = 20.dp).padding(horizontal = 6.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(notice.icon, contentDescription = null, tint = notice.tint, modifier = Modifier.size(12.dp))
                Text(notice.title, color = notice.tint, fontSize = 11.sp, lineHeight = 14.sp)
            }
        }
    }
}
