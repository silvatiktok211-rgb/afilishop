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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.outlined.AccountCircle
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

private val VideoAccent = Color(0xFFFF6A00)

@Composable
fun AfiliBottomBar(selectedRoute: String, onNavigate: (String) -> Unit) {
    val videoMode = selectedRoute == "videos"
    val darkMode = selectedRoute != "home"
    val items = listOf(
        BottomDestination("home", "Início", Icons.Filled.Home),
        BottomDestination("videos", "Vídeos", Icons.Filled.PlayCircle),
        BottomDestination("upload", "Postar", Icons.Filled.Add, featured = true),
        BottomDestination("community", "Mensagens", Icons.Filled.ChatBubble),
        BottomDestination("account", "Perfil", Icons.Outlined.AccountCircle),
    )

    Surface(
        color = if (darkMode) Color.Black else MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        shadowElevation = if (darkMode) 0.dp else 8.dp,
        border = if (darkMode) {
            BorderStroke(0.5.dp, Color.White.copy(alpha = 0.08f))
        } else {
            BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.42f))
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(if (videoMode) 60.dp else 68.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            items.forEach { item ->
                BottomItem(
                    item = item,
                    selected = selectedRoute == item.route,
                    videoMode = videoMode,
                    darkMode = darkMode,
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
    darkMode: Boolean,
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
            pressed -> 0.9f
            selected -> 1.05f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = if (pressed) Spring.DampingRatioNoBouncy else Spring.DampingRatioMediumBouncy,
            stiffness = if (pressed) 760f else 420f,
        ),
        label = "bottom-scale-${item.route}",
    )
    val lift by animateFloatAsState(
        targetValue = when {
            pressed -> 1f
            selected && !videoMode -> -2f
            else -> 0f
        },
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 500f),
        label = "bottom-lift-${item.route}",
    )
    val contentColor by animateColorAsState(
        targetValue = if (darkMode) {
            if (selected) VideoAccent else Color.White.copy(alpha = 0.76f)
        } else if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = spring(dampingRatio = 0.86f, stiffness = 520f),
        label = "bottom-color-${item.route}",
    )

    Box(
        modifier = modifier
            .fillMaxHeight()
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            ),
    ) {
        if (item.featured) {
            if (darkMode) {
                VideoPostButton(
                    scale = scale,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = if (videoMode) 7.dp else 10.dp),
                )
                BottomLabel(
                    text = item.label,
                    color = if (selected) VideoAccent else Color.White.copy(alpha = 0.88f),
                    selected = selected,
                    progress = selectedProgress,
                    videoMode = videoMode,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = if (videoMode) 3.dp else 6.dp),
                )
            } else {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = (-10).dp)
                        .size(52.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationY = lift
                        },
                    shape = RoundedCornerShape(17.dp),
                    color = MaterialTheme.colorScheme.primary,
                    shadowElevation = 6.dp,
                    border = BorderStroke(3.dp, MaterialTheme.colorScheme.surface),
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.label,
                        tint = Color.White,
                        modifier = Modifier.padding(13.dp),
                    )
                }
                BottomLabel(
                    text = item.label,
                    color = contentColor,
                    selected = selected,
                    progress = selectedProgress,
                    videoMode = false,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 5.dp),
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (videoMode) 3.dp else 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(
                            width = if (videoMode) 40.dp else 44.dp,
                            height = if (videoMode) 27.dp else 30.dp,
                        )
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (darkMode) Color.Transparent
                            else MaterialTheme.colorScheme.primary.copy(alpha = 0.10f * selectedProgress),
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
                        modifier = Modifier.size(if (videoMode) 22.dp else 24.dp),
                    )
                }
                BottomLabel(
                    text = item.label,
                    color = contentColor,
                    selected = selected,
                    progress = selectedProgress,
                    videoMode = videoMode,
                    modifier = Modifier.padding(top = 1.dp),
                )
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 3.dp)
                        .size(width = 18.dp, height = 3.dp)
                        .clip(CircleShape)
                        .background(if (darkMode) VideoAccent else MaterialTheme.colorScheme.primary),
                )
            }
        }
    }
}

@Composable
private fun VideoPostButton(scale: Float, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .width(48.dp)
            .height(30.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .width(39.dp)
                .height(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(VideoAccent),
        )
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .width(39.dp)
                .height(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White.copy(alpha = 0.82f)),
        )
        Box(
            Modifier
                .width(39.dp)
                .height(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.Add,
                contentDescription = "Postar",
                tint = Color.Black,
                modifier = Modifier.size(20.dp),
            )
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
            scaleX = 0.97f + (progress * 0.03f)
            scaleY = 0.97f + (progress * 0.03f)
        },
        color = color,
        fontSize = if (videoMode) 9.sp else 10.sp,
        lineHeight = if (videoMode) 11.sp else 12.sp,
        fontWeight = if (selected) FontWeight.Black else FontWeight.SemiBold,
    )
}
