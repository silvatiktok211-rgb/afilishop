package com.afilishop.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.HeadsetMic
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

private data class FloatingDestination(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

@Composable
fun AfiliFloatingActions(
    showMenu: Boolean,
    showAdmin: Boolean,
    onAdmin: () -> Unit,
    onPostVideo: () -> Unit,
    onLive: () -> Unit,
    onCommunity: () -> Unit,
    onSupport: () -> Unit,
    onWhatsApp: (() -> Unit)? = null,
) {
    var open by remember { mutableStateOf(false) }
    val rotation by animateFloatAsState(
        targetValue = if (open) 135f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = 520f,
        ),
        label = "fab-rotation",
    )
    val destinations = listOf(
        FloatingDestination("Postar vídeo", Icons.Default.Videocam, onPostVideo),
        FloatingDestination("Iniciar live", Icons.Default.LiveTv, onLive),
        FloatingDestination("Comunidade", Icons.Default.People, onCommunity),
        FloatingDestination("Suporte", Icons.Default.HeadsetMic, onSupport),
    )

    Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AnimatedVisibility(
            visible = showMenu && open,
            enter = fadeIn() + slideInHorizontally { it / 2 },
            exit = fadeOut() + slideOutHorizontally { it / 2 },
        ) {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (showAdmin) {
                    FloatingMenuItem("Admin", Icons.Default.Shield) {
                        open = false
                        onAdmin()
                    }
                }
                destinations.forEach { destination ->
                    FloatingMenuItem(destination.label, destination.icon) {
                        open = false
                        destination.onClick()
                    }
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!open && onWhatsApp != null) {
                SmallFloatingActionButton(
                    onClick = onWhatsApp,
                    containerColor = Color(0xFF25D366),
                    contentColor = Color.White,
                ) {
                    Icon(Icons.Default.ChatBubble, "Falar no WhatsApp")
                }
            }
            if (showMenu) {
                FloatingActionButton(onClick = { open = !open }) {
                    Icon(
                        imageVector = if (open) Icons.Default.Close else Icons.Default.Add,
                        contentDescription = if (open) "Fechar atalhos" else "Abrir atalhos",
                        modifier = Modifier.graphicsLayer { rotationZ = rotation },
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingMenuItem(label: String, icon: ImageVector, onClick: () -> Unit) {
    ExtendedFloatingActionButton(
        onClick = onClick,
        icon = { Icon(icon, null) },
        text = { Text(label) },
        modifier = Modifier.padding(horizontal = 2.dp),
    )
}
