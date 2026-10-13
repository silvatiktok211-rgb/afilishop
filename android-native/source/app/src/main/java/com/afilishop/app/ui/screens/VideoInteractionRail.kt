package com.afilishop.app.ui.screens

import com.afilishop.app.ui.components.ProfileFrameAvatar
import com.afilishop.app.ui.components.minimumProfileFramePhotoFraction
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Share
import com.afilishop.app.ui.components.AfiliButton as Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import com.afilishop.app.R
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage

private val VideoBrandOrange = Color(0xFFFF6A00)

/**
 * Coluna lateral do feed inspirada no comportamento de apps de vídeo curto.
 * Círculos grafite com contagem abaixo; a área de toque inclui círculo e texto.
 * As molduras mantêm seu espaço próprio e o disco continua no final da coluna.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VideoInteractionRail(
    avatarUrl: String?,
    userId: String? = null,
    canOpenProfile: Boolean,
    liked: Boolean,
    saved: Boolean,
    likePending: Boolean,
    savePending: Boolean,
    likes: Int,
    comments: Int,
    shares: Int,
    saves: Int,
    soundTitle: String? = null,
    onProfile: () -> Unit,
    onLike: () -> Unit,
    onComments: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onMore: () -> Unit,
    onSound: () -> Unit = {},
) {
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    var showAudioPanel by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val dimensions = when {
        screenWidthDp <= 340 -> RailDimensions(
            touch = 48.dp,
            icon = 26.dp,
            avatar = 34.dp,
            disc = 40.dp,
            gap = 5.dp,
            countSize = 11.sp,
            bottomLift = 8.dp,
        )
        screenWidthDp >= 600 -> RailDimensions(
            touch = 56.dp,
            icon = 29.dp,
            avatar = 42.dp,
            disc = 48.dp,
            gap = 8.dp,
            countSize = 13.sp,
            bottomLift = 14.dp,
        )
        else -> RailDimensions(
            touch = 50.dp,
            icon = 27.dp,
            avatar = 36.dp,
            disc = 44.dp,
            gap = 6.dp,
            countSize = 12.sp,
            bottomLift = 10.dp,
        )
    }

    val likeScale by animateFloatAsState(
        targetValue = if (liked) 1.10f else 1f,
        animationSpec = tween(180),
        label = "video-like-scale",
    )
    val saveScale by animateFloatAsState(
        targetValue = if (saved) 1.06f else 1f,
        animationSpec = tween(180),
        label = "video-save-scale",
    )

    if (showAudioPanel) {
        ModalBottomSheet(
            onDismissRequest = { showAudioPanel = false },
            sheetState = sheetState,
            containerColor = Color(0xFF090909),
            contentColor = Color.White,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AudioDisc(
                    avatarUrl = avatarUrl,
                    size = 76.dp,
                    title = soundTitle,
                    onClick = {},
                )
                Text(
                    text = soundTitle?.takeIf { it.isNotBlank() } ?: "Áudio original",
                    color = Color.White,
                    fontSize = 18.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Áudio desta publicação",
                    color = Color.White.copy(alpha = 0.68f),
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                )
                Button(
                    onClick = {
                        showAudioPanel = false
                        onSound()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = VideoBrandOrange),
                ) {
                    Text("Usar este áudio", fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }

    val railScroll = rememberScrollState()
    Column(
        modifier = Modifier.verticalScroll(railScroll, enabled = railScroll.maxValue > 0)
            .padding(bottom = dimensions.bottomLift),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CreatorAvatarButton(
            userId = userId,
            avatarUrl = avatarUrl,
            size = dimensions.avatar,
            enabled = canOpenProfile,
            onClick = onProfile,
            onMore = onMore,
        )

        Spacer(Modifier.height(dimensions.gap + 3.dp))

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
            icon = ImageVector.vectorResource(R.drawable.ic_feed_comment),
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
            icon = Icons.Default.Bookmark,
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

        Spacer(Modifier.height(dimensions.gap))

        RailAction(
            icon = ImageVector.vectorResource(R.drawable.ic_feed_share),
            contentDescription = "Compartilhar",
            count = shares,
            tint = Color.White,
            touchSize = dimensions.touch,
            iconSize = dimensions.icon - 1.dp,
            countSize = dimensions.countSize,
            onClick = onShare,
        )

        Spacer(Modifier.height(dimensions.gap + 5.dp))

        AudioDisc(
            avatarUrl = avatarUrl,
            size = dimensions.disc,
            title = soundTitle,
            onClick = { showAudioPanel = true },
        )
    }
}

@Composable
private fun CreatorAvatarButton(
    avatarUrl: String?,
    userId: String?,
    size: Dp,
    enabled: Boolean,
    onClick: () -> Unit,
    onMore: () -> Unit,
) {
    Box(
        modifier = Modifier.size(size / minimumProfileFramePhotoFraction)
            .combinedClickable(enabled = enabled, role = Role.Button, onClick = onClick,
                onLongClickLabel = "Mais ações", onLongClick = onMore),
        contentAlignment = Alignment.Center,
    ) {
        ProfileFrameAvatar(
            userId = userId,
            avatarUrl = avatarUrl,
            photoDiameter = size,
            description = "Abrir perfil",
        )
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
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier.width(touchSize).heightIn(min = 48.dp)
            .clickable(enabled = enabled, role = Role.Button, interactionSource = interaction,
                indication = null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Box(
            modifier = Modifier.size(touchSize - 10.dp)
                .clip(CircleShape).background(Color(0xD927292C))
                .border(.8.dp, Color.White.copy(alpha = .72f), CircleShape)
                .indication(interaction, ripple(bounded = true, color = Color.White)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription, tint = if (enabled) tint else tint.copy(alpha = .52f),
                modifier = Modifier.size(iconSize).graphicsLayer { scaleX = scale; scaleY = scale })
        }
        Text(compactVideoCount(count), color = Color.White, fontSize = countSize, lineHeight = countSize,
            fontWeight = FontWeight.Medium,
            style = TextStyle(shadow = Shadow(color = Color.Black.copy(alpha = .85f), blurRadius = 4f)))
    }
}

@Composable
private fun AudioDisc(
    avatarUrl: String?,
    size: Dp,
    title: String?,
    onClick: () -> Unit,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "audio-disc")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4_600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "audio-disc-rotation",
    )

    Box(Modifier.size(size.coerceAtLeast(48.dp)).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center) {
    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer { rotationZ = rotation }
            .clip(CircleShape)
            .background(Color(0xFF191C21))
            .border(1.5.dp, VideoBrandOrange, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (!avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = title ?: "Abrir áudio",
                modifier = Modifier
                    .size(size * 0.58f)
                    .clip(CircleShape),
                contentScale = ContentScale.Crop,
            )
        } else {
            Icon(
                Icons.Default.MusicNote,
                contentDescription = title ?: "Abrir áudio",
                tint = Color.White,
                modifier = Modifier.size(size * 0.46f),
            )
        }
    }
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
    val disc: Dp,
    val gap: Dp,
    val countSize: TextUnit,
    val bottomLift: Dp,
)
