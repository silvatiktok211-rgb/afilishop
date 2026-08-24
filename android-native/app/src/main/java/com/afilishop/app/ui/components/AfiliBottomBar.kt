package com.afilishop.app.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class BottomDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val featured: Boolean = false,
)

@Composable
fun AfiliBottomBar(selectedRoute: String, onNavigate: (String) -> Unit) {
    val videoMode = selectedRoute == "videos"
    val items = listOf(
        BottomDestination("home", "Início", Icons.Filled.Home),
        BottomDestination("videos", "Vídeos", Icons.Filled.PlayCircle),
        BottomDestination("upload", "Postar", Icons.Filled.Add, featured = true),
        BottomDestination("vip", "VIP", Icons.Filled.LocalOffer),
        BottomDestination("profile", "Perfil", Icons.Filled.AccountCircle),
    )

    NavigationBar(
        containerColor = if (videoMode) Color.Black.copy(alpha = 0.96f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
        tonalElevation = 8.dp,
    ) {
        items.forEach { item ->
            val selected = selectedRoute == item.route
            val scale by animateFloatAsState(
                targetValue = if (selected) 1.06f else 1f,
                animationSpec = spring(
                    stiffness = 520f,
                    dampingRatio = 0.82f,
                ),
                label = "bottom-${item.route}",
            )
            val lift by animateFloatAsState(
                targetValue = if (selected) -4f else 0f,
                animationSpec = spring(
                    stiffness = Spring.StiffnessMedium,
                    dampingRatio = Spring.DampingRatioNoBouncy,
                ),
                label = "bottom-lift-${item.route}",
            )
            val colors = if (videoMode) {
                NavigationBarItemDefaults.colors(
                    selectedIconColor = Color.White,
                    selectedTextColor = Color.White,
                    unselectedIconColor = Color.White.copy(alpha = 0.62f),
                    unselectedTextColor = Color.White.copy(alpha = 0.62f),
                    indicatorColor = Color(0xFFFF6A00).copy(alpha = 0.3f),
                )
            } else {
                NavigationBarItemDefaults.colors(
                    selectedIconColor = Color(0xFFFF6A00),
                    selectedTextColor = Color(0xFFFF6A00),
                    indicatorColor = Color(0xFFFF6A00).copy(alpha = 0.12f),
                )
            }

            NavigationBarItem(
                selected = selected,
                onClick = { if (!selected) onNavigate(item.route) },
                alwaysShowLabel = true,
                icon = {
                    Box(
                        modifier = Modifier
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationY = lift
                            }
                            .then(
                                if (item.featured) {
                                    Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (videoMode) Color.White else Color(0xFF151515))
                                } else {
                                    Modifier.size(34.dp)
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (item.featured) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .size(width = 7.dp, height = 34.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(0xFF25F4EE)),
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .size(width = 7.dp, height = 34.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(0xFFFE2C55)),
                            )
                            Icon(
                                imageVector = item.icon,
                                contentDescription = item.label,
                                tint = if (videoMode) Color.Black else Color.White,
                                modifier = Modifier.size(28.dp),
                            )
                        } else {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = item.label,
                                modifier = Modifier.size(23.dp),
                            )
                        }
                    }
                },
                label = {
                    Text(
                        text = item.label,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                    )
                },
                colors = colors,
            )
        }
    }
}
