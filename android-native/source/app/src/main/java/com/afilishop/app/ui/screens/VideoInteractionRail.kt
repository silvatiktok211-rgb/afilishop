package com.afilishop.app.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage

private val VideoBrandOrange = Color(0xFFFF6A00)
private val RailBackground = Color.Black.copy(alpha = 0.30f)
private val RailBorder = Color.White.copy(alpha = 0.14f)

/**
 * Coluna de ações do feed com proporção próxima a apps de vídeo curto modernos.
 * O alvo de toque nunca fica abaixo de 48dp e o desenho cresce só até um limite
 * em telas grandes, evitando controles minúsculos em celulares compactos e
 * botões gigantes em tablets/dobráveis.
 */
@Composable
internal fun VideoInteractionRail(
    avatarUrl: String?,
    canOpenProfile: Boolean,
    liked: Boolean,
    saved: Boolean,
    likePending: Boolean,
    savePending: Boolean,
    likes: Int,
    comments: Int,
    shares: Int,
    saves: Int,
    onProfile: () -> Unit,
    onLike: () -> Unit,
    onComments: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
) {
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val dimensions = when {
        screenWidthDp <= 340 -> RailDimensions(
            touch = 48.dp,
            icon = 28.dp,
            avatar = 46.dp,
            gap = 6.dp,
            countSize = 11.sp,
        )
        screenWidthDp >= 600 -> RailDimensions(
            touch = 54.dp,
            icon = 32.dp,
            avatar = 52.dp,
            gap = 10.dp,
            countSize = 13.sp,
        )
        else -> RailDimensions(
            touch = 50.dp,
            icon = 30.dp,
            avatar = 48.dp,
            gap = 8.dp,
            countSize = 12.sp,
        )
    }

    val likeScale by animateFloatAsState(
        targetValue = if (liked) 1.08f else 1f,
        animationSpec = tween(180),
        label = "video-like-scale",
    )
    val saveScale by animateFloatAsState(
        targetValue = if (saved) 1.06f else 1f,
        animationSpec = tween(180),
        label = "video-save-scale",
    )

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        CreatorAvatarButton(
            avatarUrl = avatarUrl,
            size = dimensions.avatar,
            enabled = canOpenProfile,
            onClick = onProfile,
        )

        Spacer(Modifier.height(dimensions.gap + 2.dp))

        RailAction(
            icon = if (liked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            contentDescription = if (liked) "Remover curtida" else "Curtir",
            count = likes,
            tint = if (liked) VideoBrandOrange else Color.White,
            touchSize = dimensions.touch,
            iconSize = dimensions.icon,
            countSize = dimensions.countSize,
            enabled = !likePending,
            scale = likeScale,
            onClick = onLike,
        )

        Spacer(Modifier.height(dimensions.gap))

        RailAction(
            icon = Icons.Default.ChatBubbleOutline,
            contentDescription = "Comentários",
            count = comments,
            tint = Color.White,
            touchSize = dimensions.touch,
            iconSize = dimensions.icon,
            countSize = dimensions.countSize,
            onClick = onComments,
        )

        Spacer(Modifier.height(dimensions.gap))

        RailAction(
            icon = Icons.Default.Share,
            contentDescription = "Compartilhar",
            count = shares,
            tint = Color.White,
            touchSize = dimensions.touch,
            iconSize = dimensions.icon - 1.dp,
            countSize = dimensions.countSize,
            onClick = onShare,
        )

        Spacer(Modifier.height(dimensions.gap))

        RailAction(
            icon = if (saved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
            contentDescription = if (saved) "Remover dos salvos" else "Salvar",
            count = saves,
            tint = if (saved) VideoBrandOrange else Color.White,
            touchSize = dimensions.touch,
            iconSize = dimensions.icon,
            countSize = dimensions.countSize,
            enabled = !savePending,
            scale = saveScale,
            onClick = onSave,
        )
    }
}

@Composable
private fun CreatorAvatarButton(
    avatarUrl: String?,
    size: Dp,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        shape = CircleShape,
        color = RailBackground,
        shadowElevation = 5.dp,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .border(1.5.dp, Color.White.copy(alpha = 0.92f), CircleShape)
                .padding(2.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (!avatarUrl.isNullOrBlank()) {
                AsyncImage(
                    model = avatarUrl,
                    contentDescription = "Abrir perfil",
                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(Color(0xFF242424)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.Person,
                        contentDescription = "Abrir perfil",
                        tint = Color.White,
                        modifier = Modifier.size(size * 0.50f),
                    )
                }
            }
        }
    }
}

@Composable
private fun RailAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    count: Int,
    tint: Color,
    touchSize: Dp,
    iconSize: Dp,
    countSize: TextUnit,
    enabled: Boolean = true,
    scale: Float = 1f,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            modifier = Modifier
                .size(touchSize)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(CircleShape)
                .border(1.dp, RailBorder, CircleShape)
                .clickable(enabled = enabled, onClick = onClick),
            shape = CircleShape,
            color = RailBackground,
            shadowElevation = 4.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = if (enabled) tint else tint.copy(alpha = 0.52f),
                    modifier = Modifier.size(iconSize),
                )
            }
        }

        Text(
            text = compactVideoCount(count),
            color = Color.White,
            fontSize = countSize,
            lineHeight = countSize,
            fontWeight = FontWeight.SemiBold,
            style = androidx.compose.ui.text.TextStyle(
                shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.92f),
                    blurRadius = 5f,
                ),
            ),
            modifier = Modifier.padding(top = 3.dp),
        )
    }
}

private fun compactVideoCount(value: Int): String = when {
    value >= 1_000_000 -> String.format(java.util.Locale("pt", "BR"), "%.1f mi", value / 1_000_000.0)
    value >= 1_000 -> String.format(java.util.Locale("pt", "BR"), "%.1f mil", value / 1_000.0)
    else -> value.toString()
}

private data class RailDimensions(
    val touch: Dp,
    val icon: Dp,
    val avatar: Dp,
    val gap: Dp,
    val countSize: TextUnit,
)
