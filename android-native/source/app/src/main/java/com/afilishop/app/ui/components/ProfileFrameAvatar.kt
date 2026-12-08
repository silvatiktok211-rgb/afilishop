package com.afilishop.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.afilishop.app.data.ProfileFrameRepository
import com.afilishop.app.model.ProfileFrame

// Compatibility symbols for existing callers. The feature is disabled globally,
// including historical selections and administrator accounts.
val LocalProfileFrames = staticCompositionLocalOf<ProfileFrameRepository?> { null }

@Composable
fun ProfileFrameProvider(content: @Composable () -> Unit) {
    content()
}

@Suppress("UNUSED_PARAMETER")
@Composable
fun ProfileFrameAvatar(
    userId: String?,
    avatarUrl: String?,
    modifier: Modifier = Modifier,
    displayName: String? = null,
    description: String? = null,
    photoDiameter: Dp? = null,
) {
    FrameAvatarPreview(avatarUrl, null, modifier,
        description ?: displayName?.let { "Foto de $it" } ?: "Foto de perfil",
        photoDiameter)
}

@Suppress("UNUSED_PARAMETER")
@Composable
fun FrameAvatarPreview(
    avatarUrl: String?,
    frame: ProfileFrame?,
    modifier: Modifier = Modifier,
    description: String = "Foto de perfil",
    photoDiameter: Dp? = null,
) {
    val outerModifier = if (photoDiameter != null) modifier.size(photoDiameter) else modifier
    BoxWithConstraints(
        modifier = outerModifier.semantics(mergeDescendants = true) { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        val side = when {
            constraints.hasBoundedWidth && constraints.hasBoundedHeight -> minOf(maxWidth, maxHeight)
            constraints.hasBoundedWidth -> maxWidth
            constraints.hasBoundedHeight -> maxHeight
            else -> 48.dp
        }
        Box(Modifier.size(side).clip(CircleShape).background(Color(0xFF242424))
            .testTag("profile-frame-photo"), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Person, null, tint = Color(0xFFE6E6E6), modifier = Modifier.fillMaxSize(.60f))
            if (!avatarUrl.isNullOrBlank()) {
                AsyncImage(model = avatarUrl, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize())
            }
        }
    }
}
