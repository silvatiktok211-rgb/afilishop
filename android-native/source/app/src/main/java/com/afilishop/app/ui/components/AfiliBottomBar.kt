package com.afilishop.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

private data class BottomDestination(val route: String, val label: String, val icon: ImageVector)
private val destinations = listOf(
    BottomDestination("home", "Início", Icons.Outlined.Home),
    BottomDestination("videos", "Vídeos", Icons.Outlined.PlayCircleOutline),
    BottomDestination("upload", "Postar", Icons.Filled.Add),
    BottomDestination("community", "Mensagens", Icons.Outlined.ChatBubbleOutline),
    BottomDestination("account", "Perfil", Icons.Outlined.PersonOutline),
)

/** One geometry across routes; text can grow with the user's accessibility font size. */
@Composable
fun AfiliBottomBar(selectedRoute: String, onNavigate: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(color = colors.background, border = BorderStroke(0.5.dp, colors.outlineVariant)) {
        Row(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().selectableGroup(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            destinations.forEach { item ->
                val selected = selectedRoute == item.route
                val tint = if (selected) colors.primary else colors.onSurfaceVariant
                Column(
                    modifier = Modifier.weight(1f)
                        .selectable(selected = selected, role = Role.Tab, onClick = {
                            if (!selected) onNavigate(item.route)
                        })
                        .heightIn(min = 66.dp).padding(horizontal = 2.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(Modifier.size(width = 44.dp, height = 28.dp), contentAlignment = Alignment.Center) {
                        if (item.route == "upload") {
                            Surface(
                                shape = RoundedCornerShape(10.dp), color = colors.primary,
                                contentColor = colors.onPrimary, modifier = Modifier.size(38.dp, 28.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) { Icon(item.icon, null, Modifier.size(23.dp)) }
                            }
                        } else {
                            Icon(
                                if (selected && item.route == "home") Icons.Filled.Home else item.icon,
                                contentDescription = null, tint = tint, modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                    Text(
                        item.label, color = tint, textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}
