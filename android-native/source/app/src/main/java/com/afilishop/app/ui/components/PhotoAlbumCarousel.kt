package com.afilishop.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.TransformableState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage

/** Photo pages advance only by a horizontal user gesture, independently of audio. */
@Composable
internal fun PhotoAlbumCarousel(
    publicationId: String,
    imageUrls: List<String>,
    mediaGestures: Modifier,
    userScrollEnabled: Boolean,
    modifier: Modifier = Modifier,
    imageTransform: GraphicsLayerScope.() -> Unit = {},
) {
    if (imageUrls.isEmpty()) return
    key(publicationId) {
        val pager = rememberPagerState(pageCount = { imageUrls.size })
        Box(modifier.fillMaxSize()) {
            HorizontalPager(
                state = pager,
                userScrollEnabled = userScrollEnabled && imageUrls.size > 1,
                modifier = Modifier.fillMaxSize().clipToBounds().testTag("photo-album-pager"),
            ) { page ->
                var failed by remember(imageUrls[page]) { mutableStateOf(false) }
                var retry by remember(imageUrls[page]) { mutableIntStateOf(0) }
                Box(mediaGestures.clipToBounds(), contentAlignment = Alignment.Center) {
                    key(retry) {
                        AsyncImage(
                            model = imageUrls[page],
                            contentDescription = "Foto ${page + 1} de ${imageUrls.size}",
                            contentScale = ContentScale.Fit,
                            onError = { failed = true },
                            onSuccess = { failed = false },
                            modifier = Modifier.fillMaxSize().graphicsLayer(imageTransform),
                        )
                    }
                    if (failed) {
                        TextButton(onClick = { failed = false; retry++ }) {
                            Text("Tentar carregar foto", color = Color.White)
                        }
                    }
                }
            }
            Text(
                "${pager.currentPage + 1}/${imageUrls.size}", color = Color.White,
                modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding()
                    .padding(top = 56.dp, end = 14.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
                    .testTag("photo-album-position"),
            )
        }
    }
}

// Reused by both videos and albums: taps/zoom cannot swallow horizontal page drags.
internal fun Modifier.feedMediaGestures(
    gestureKey: Any,
    transformState: TransformableState,
    canPan: () -> Boolean,
    onTap: () -> Unit,
    onDoubleTap: () -> Unit,
    onLongPress: () -> Unit,
): Modifier = fillMaxSize()
    .transformable(state = transformState, canPan = { canPan() })
    .pointerInput(gestureKey) {
        detectTapGestures(onTap = { onTap() }, onDoubleTap = { onDoubleTap() }, onLongPress = { onLongPress() })
    }
