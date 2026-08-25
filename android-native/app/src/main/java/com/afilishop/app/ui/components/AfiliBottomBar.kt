package com.afilishop.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.afilishop.app.ui.theme.AfiliColors

private data class BottomDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val featured: Boolean = false,
)

/** Barra inferior canônica recuperada do APK, com resposta elástica curta. */
@Composable
fun AfiliBottomBar(selectedRoute: String, onNavigate: (String) -> Unit) {
    val items = listOf(
        BottomDestination("home", "Início", Icons.Filled.Home),
        BottomDestination("videos", "Vídeos", Icons.Filled.VideoLibrary),
        BottomDestination("upload", "Postar", Icons.Filled.Add, featured = true),
        BottomDestination("vip", "VIP", Icons.Outlined.WorkspacePremium),
        BottomDestination("account", "Conta", Icons.Outlined.AccountCircle),
    )

    Surface(
        color = Color.White.copy(alpha = 0.98f),
        tonalElevation = 0.dp,
        shadowElevation = 14.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(72.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            items.forEach { item ->
                BottomItem(
                    item = item,
                    selected = selectedRoute == item.route,
                    onClick = { if (selectedRoute != item.route) onNavigate(item.route) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun BottomItem(
    item: BottomDestination,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.06f else 1f,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = 520f),
        label = "bottom-scale-${item.route}",
    )
    val lift by animateFloatAsState(
        targetValue = if (selected) -2f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 560f),
        label = "bottom-lift-${item.route}",
    )
    val contentColor = if (selected) AfiliColors.Orange else AfiliColors.Muted

    Box(
        modifier = modifier
            .fillMaxHeight()
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            ),
    ) {
        if (item.featured) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = (-14).dp)
                    .size(58.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationY = lift
                    },
                shape = CircleShape,
                color = AfiliColors.Orange,
                shadowElevation = 9.dp,
                border = BorderStroke(4.dp, Color.White),
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = item.label,
                    tint = Color.White,
                    modifier = Modifier.padding(14.dp),
                )
            }
            BottomLabel(
                text = item.label,
                color = contentColor,
                selected = selected,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 7.dp),
            )
        } else {
            Column(
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 44.dp, height = 31.dp)
                        .clip(CircleShape)
                        .background(if (selected) AfiliColors.OrangeSoft else Color.Transparent)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationY = lift
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.label,
                        tint = contentColor,
                        modifier = Modifier.size(23.dp),
                    )
                }
                BottomLabel(
                    text = item.label,
                    color = contentColor,
                    selected = selected,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 4.dp)
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(AfiliColors.Orange),
                )
            }
        }
    }
}

@Composable
private fun BottomLabel(
    text: String,
    color: Color,
    selected: Boolean,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        modifier = modifier,
        color = color,
        fontSize = 10.sp,
        lineHeight = 12.sp,
        fontWeight = if (selected) FontWeight.Black else FontWeight.SemiBold,
    )
}
