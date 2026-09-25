package com.afilishop.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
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
    )
}

@Composable
fun FrameAvatarPreview(
    avatarUrl: String?,
    frame: ProfileFrame?,
    modifier: Modifier = Modifier,
    description: String = "Prévia da moldura",
) {
    val asset = frame?.id?.let(profileFrameAssets::get)
    BoxWithConstraints(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = if (frame == null) description else "$description, ${frame.name}"
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.fillMaxSize(asset?.photoFraction ?: 1f)
                .offset(x = maxWidth * ((asset?.photoCenterX ?: 0.5f) - 0.5f),
                    y = maxHeight * ((asset?.photoCenterY ?: 0.5f) - 0.5f))
                .clip(CircleShape).background(Color(0xFF242424)),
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
        if (asset != null) {
            AsyncImage(
                model = asset.drawable,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

