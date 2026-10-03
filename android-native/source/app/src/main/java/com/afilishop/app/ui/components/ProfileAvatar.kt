package com.afilishop.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage

@Composable
fun ProfileAvatar(
    avatarUrl: String?,
    displayName: String?,
    frameUrl: String?,
    modifier: Modifier = Modifier,
    backgroundColor: Color = MaterialTheme.colorScheme.primaryContainer,
    borderColor: Color? = null,
    borderWidth: Dp = 0.dp,
    frameAvatarScale: Float = 0.82f,
    fallback: @Composable (() -> Unit)? = null,
) {
    val hasFrame = !frameUrl.isNullOrBlank()
    val avatarScale = if (hasFrame) frameAvatarScale.coerceIn(0.5f, 1f) else 1f

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        var avatarModifier = Modifier
            .fillMaxSize(avatarScale)
            .clip(CircleShape)
            .background(backgroundColor)

        if (!hasFrame && borderColor != null && borderWidth > 0.dp) {
            avatarModifier = avatarModifier.border(borderWidth, borderColor, CircleShape)
        }

        Box(
            modifier = avatarModifier,
            contentAlignment = Alignment.Center,
        ) {
            if (!avatarUrl.isNullOrBlank()) {
                AsyncImage(
                    model = avatarUrl,
                    contentDescription = displayName?.let { "Foto de $it" } ?: "Foto de perfil",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                fallback?.invoke()
            }
        }

        if (hasFrame) {
            AsyncImage(
                model = frameUrl,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
            )
        }
    }
}
