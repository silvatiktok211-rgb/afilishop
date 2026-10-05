package com.afilishop.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.afilishop.app.data.ProfileFrameRepository
import com.afilishop.app.model.ProfileFrame
import com.afilishop.app.model.ProfileFrames

val LocalProfileFrames = staticCompositionLocalOf<ProfileFrameRepository?> { null }

@Composable
fun ProfileFrameProvider(content: @Composable () -> Unit) {
    val context = LocalContext.current.applicationContext
    val repository = remember(context) { ProfileFrameRepository(context) }
    DisposableEffect(repository) { onDispose { repository.close() } }
    CompositionLocalProvider(LocalProfileFrames provides repository, content = content)
}

/** The outer bounds include ornamentation; only the photo is clipped. */
@Composable
fun ProfileFrameAvatar(
    userId: String?,
    avatarUrl: String?,
    modifier: Modifier = Modifier,
    displayName: String? = null,
    description: String? = null,
    photoDiameter: Dp? = null,
) {
    val repository = LocalProfileFrames.current
    val flow = remember(repository, userId) { repository?.observe(userId) }
    val selection = flow?.collectAsStateWithLifecycle(initialValue = null)?.value
    LaunchedEffect(repository, userId) { repository?.request(userId) }
    FrameAvatarPreview(
        avatarUrl = avatarUrl,
        frame = ProfileFrames.visibleFrame(selection),
        modifier = modifier,
        description = description ?: displayName?.let { "Foto de $it" } ?: "Foto de perfil",
        photoDiameter = photoDiameter,
    )
}

@Composable
fun FrameAvatarPreview(
    avatarUrl: String?,
    frame: ProfileFrame?,
    modifier: Modifier = Modifier,
    description: String = "Prévia da moldura",
    photoDiameter: Dp? = null,
) {
    val asset = frame?.id?.let(profileFrameAssets::get)
    val photoFraction = asset?.photoFraction ?: 1f
    val outerModifier = if (photoDiameter != null) modifier.size(photoDiameter / photoFraction) else modifier
    BoxWithConstraints(
        modifier = outerModifier.semantics(mergeDescendants = true) {
            contentDescription = if (frame == null) description else "$description, ${frame.name}"
        },
        contentAlignment = Alignment.Center,
    ) {
        // The circular photo and decorative image must share a square canvas,
        // even when their caller supplies rectangular constraints.
        val side = when {
            constraints.hasBoundedWidth && constraints.hasBoundedHeight -> minOf(maxWidth, maxHeight)
            constraints.hasBoundedWidth -> maxWidth
            constraints.hasBoundedHeight -> maxHeight
            else -> 48.dp
        }
        Box(Modifier.size(side), contentAlignment = Alignment.Center) {
            if (asset != null) {
                AsyncImage(
                    model = asset.drawable,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            // Keep the actual photo above decorative insets, which otherwise
            // cover its upper/lower edge and make a round photo look oval.
            Box(
                Modifier.size(side * photoFraction)
                    .offset(x = side * ((asset?.photoCenterX ?: 0.5f) - 0.5f),
                        y = side * ((asset?.photoCenterY ?: 0.5f) - 0.5f))
                    .clip(CircleShape).background(Color(0xFF242424))
                    .testTag("profile-frame-photo"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Person, null, tint = Color(0xFFE6E6E6), modifier = Modifier.fillMaxSize(0.60f))
                if (!avatarUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = avatarUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}
