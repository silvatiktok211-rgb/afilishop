package com.afilishop.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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

private data class BottomDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val featured: Boolean = false,
)

/** Barra inferior do APK canônico com toque elástico, elevação e ícones vivos. */
@Composable
fun AfiliBottomBar(selectedRoute: String, onNavigate: (String) -> Unit) {
    val videoMode = selectedRoute == "videos"
    val items = listOf(
        BottomDestination("home", "Início", Icons.Filled.Home),
        BottomDestination("videos", "Vídeos", Icons.Filled.VideoLibrary),
        BottomDestination("upload", "Postar", Icons.Filled.Add, featured = true),
        BottomDestination("vip", "VIP", Icons.Outlined.WorkspacePremium),
        BottomDestination("account", "Conta", Icons.Outlined.AccountCircle),
    )

    Surface(
        color = if (videoMode) Color.Black else MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
        tonalElevation = 0.dp,
        shadowElevation = if (videoMode) 0.dp else 14.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(if (videoMode) 64.dp else 72.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            items.forEach { item ->
                BottomItem(
                    item = item,
                    selected = selectedRoute == item.route,
                    videoMode = videoMode,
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
    videoMode: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val selectedProgress by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = 430f,
        ),
        label = "bottom-progress-${item.route}",
    )
    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> 0.86f
            selected -> if (videoMode) 1.02f else 1.09f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = if (pressed) Spring.DampingRatioNoBouncy else Spring.DampingRatioMediumBouncy,
            stiffness = if (pressed) 780f else 420f,
        ),
        label = "bottom-scale-${item.route}",
    )
    val lift by animateFloatAsState(
        targetValue = when {
            pressed -> 1.5f
            selected -> if (videoMode) 0f else -3.5f
            else -> 0f
        },
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 480f),
        label = "bottom-lift-${item.route}",
    )
    val rotation by animateFloatAsState(
        targetValue = when {
            pressed && item.featured -> if (videoMode) 8f else 22f
            pressed -> -7f
            selected && item.featured -> if (videoMode) 0f else 90f
            else -> 0f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = 520f,
        ),
        label = "bottom-rotation-${item.route}",
    )
    val contentColor by animateColorAsState(
        targetValue = if (videoMode) {
            if (selected) Color.White else Color.White.copy(alpha = 0.62f)
        } else if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 520f),
        label = "bottom-color-${item.route}",
    )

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
                    .offset(y = if (videoMode) 5.dp else (-14).dp)
                    .size(
                        width = if (videoMode) 50.dp else 58.dp,
                        height = if (videoMode) 34.dp else 58.dp,
                    )
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationY = lift
                        shadowElevation = 6f + (selectedProgress * 8f)
                    },
                shape = if (videoMode) RoundedCornerShape(9.dp) else CircleShape,
                color = MaterialTheme.colorScheme.primary,
                shadowElevation = if (videoMode) 2.dp else 9.dp,
                border = BorderStroke(
                    if (videoMode) 2.dp else 4.dp,
                    if (videoMode) Color.White.copy(alpha = 0.92f) else MaterialTheme.colorScheme.surface,
                ),
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = item.label,
                    tint = Color.White,
                    modifier = Modifier
                        .padding(if (videoMode) 7.dp else 14.dp)
                        .graphicsLayer { rotationZ = rotation },
                )
            }
            BottomLabel(
                text = item.label,
                color = contentColor,
                selected = selected,
                progress = selectedProgress,
                videoMode = videoMode,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (videoMode) 2.dp else 7.dp),
            )
        } else {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (videoMode) 3.dp else 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(
                            width = if (videoMode) 40.dp else 44.dp,
                            height = if (videoMode) 28.dp else 31.dp,
                        )
                        .clip(CircleShape)
                        .background(
                            if (videoMode) Color.Transparent
                            else MaterialTheme.colorScheme.primaryContainer.copy(alpha = selectedProgress),
                        )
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
                        modifier = Modifier
                            .size(if (videoMode) 22.dp else 23.dp)
                            .graphicsLayer {
                                rotationZ = rotation
                                alpha = 0.82f + (selectedProgress * 0.18f)
                            },
                    )
                }
                BottomLabel(
                    text = item.label,
                    color = contentColor,
                    selected = selected,
                    progress = selectedProgress,
                    videoMode = videoMode,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            if (!videoMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 4.dp)
                        .size(
                            width = (4f + 14f * selectedProgress).dp,
                            height = 3.dp,
                        )
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .graphicsLayer { alpha = selectedProgress },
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
    progress: Float,
    videoMode: Boolean,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        modifier = modifier.graphicsLayer {
            alpha = 0.72f + (progress * 0.28f)
            scaleX = 0.96f + (progress * 0.04f)
            scaleY = 0.96f + (progress * 0.04f)
        },
        color = color,
        fontSize = if (videoMode) 9.sp else 10.sp,
        lineHeight = if (videoMode) 11.sp else 12.sp,
        fontWeight = if (selected) FontWeight.Black else FontWeight.SemiBold,
    )
}
