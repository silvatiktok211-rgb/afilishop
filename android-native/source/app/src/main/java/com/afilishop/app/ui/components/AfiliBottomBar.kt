package com.afilishop.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

private data class BottomDestination(val route: String, val label: String, val icon: ImageVector)
private val destinations = listOf(
    BottomDestination("home", "Início", Icons.Outlined.Home),
    BottomDestination("videos", "Vídeos", Icons.Outlined.PlayCircleOutline),
    BottomDestination("upload", "Postar", AfiliCreateIcon),
    BottomDestination("community", "Mensagens", Icons.Outlined.ChatBubbleOutline),
    BottomDestination("account", "Perfil", Icons.Outlined.PersonOutline),
)

/** One geometry across routes; text can grow with the user's accessibility font size. */
@Composable
fun AfiliBottomBar(selectedRoute: String, unreadMessageCount: Int = 0, onNavigate: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val inboxStyle = selectedRoute == "community"
    val barColor = if (inboxStyle) Color(0xFF121218) else colors.surface
    val activeColor = if (inboxStyle) Color(0xFFFF7A1A) else colors.primary
    val inactiveColor = if (inboxStyle) Color(0xFF8A8A93) else colors.onSurfaceVariant
    Surface(color = barColor, tonalElevation = 0.dp) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .drawBehind { drawLine(if (inboxStyle) Color(0xFF2A2A32) else colors.outlineVariant, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .selectableGroup(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            destinations.forEach { item ->
                val selected = selectedRoute == item.route
                val tint = if (selected) activeColor else inactiveColor
                val interaction = remember(item.route) { MutableInteractionSource() }
                val pressed by interaction.collectIsPressedAsState()
                val scale by animateFloatAsState(if (pressed) .94f else 1f, tween(120), label = "nav-press")
                val selectionAlpha by animateFloatAsState(if (selected) .12f else 0f, tween(180), label = "nav-selection")
                val iconScale by animateFloatAsState(if (selected) 1.06f else 1f, tween(180), label = "nav-icon")
                Column(
                    modifier = Modifier.weight(1f)
                        .selectable(selected = selected, role = Role.Tab, interactionSource = interaction, indication = androidx.compose.foundation.LocalIndication.current, onClick = {
                            if (!selected || item.route == "community") onNavigate(item.route)
                        })
                        .heightIn(min = 74.dp).padding(horizontal = 2.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(Modifier.size(width = 52.dp, height = 40.dp).scale(scale), contentAlignment = Alignment.Center) {
                        if (item.route == "upload") {
                            AfiliCreateBadge(Modifier.size(width = 50.dp, height = 40.dp))
                        } else {
                            Box(Modifier.size(44.dp, 34.dp)
                                .background(activeColor.copy(alpha = selectionAlpha), RoundedCornerShape(14.dp)))
                            Icon(
                                if (selected && item.route == "home") Icons.Filled.Home else item.icon,
                                contentDescription = null, tint = tint, modifier = Modifier.size(24.dp).scale(iconScale),
                            )
                            if (item.route == "community" && unreadMessageCount > 0) {
                                val countLabel = if (unreadMessageCount > 99) "99+" else unreadMessageCount.toString()
                                Box(
                                    Modifier.align(Alignment.TopEnd)
                                        .widthIn(min = 18.dp).heightIn(min = 18.dp)
                                        .background(Color(0xFFFE2C55), CircleShape)
                                        .border(1.5.dp, barColor, CircleShape)
                                        .padding(horizontal = 4.dp, vertical = 1.dp)
                                        .testTag("bottom-unread-messages")
                                        .semantics { contentDescription = "$countLabel mensagens não lidas" },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(countLabel, color = Color.White, fontSize = 10.sp,
                                        lineHeight = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                        }
                    }
                    Text(
                        item.label, color = tint, textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected || item.route == "upload") FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}
