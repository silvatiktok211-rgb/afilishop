package com.afilishop.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.afilishop.app.media.PhotoDraft
import com.afilishop.app.model.PhotoAlbum

@Composable
fun PhotoDraftPreview(
    photos: List<PhotoDraft>,
    editable: Boolean = false,
    onCrop: (String) -> Unit = {},
    onRemove: (String) -> Unit = {},
    onMove: (String, Int) -> Unit = { _, _ -> },
    onAdd: () -> Unit = {},
) {
    if (photos.isEmpty()) return
    val pager = rememberPagerState(pageCount = { photos.size })
    var editedPhotoId by remember { mutableStateOf<String?>(null) }
    val current = pager.currentPage.coerceIn(photos.indices)
    // Only an explicit edit can request a programmatic page adjustment. Swipes
    // are otherwise the sole navigation: no timer, zoom, transition or filter.
    LaunchedEffect(photos.map { it.id }, editedPhotoId) {
        val id = editedPhotoId ?: return@LaunchedEffect
        val index = photos.indexOfFirst { it.id == id }
        if (index >= 0) pager.scrollToPage(index)
        editedPhotoId = null
    }
    Column(Modifier.fillMaxSize().background(Color.Black)
        .padding(top = if (editable) 64.dp else 0.dp, bottom = if (editable) 76.dp else 0.dp)) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val viewportWidth = minOf(maxWidth, maxHeight * (9f / 16f))
            Box(Modifier.width(viewportWidth).aspectRatio(9f / 16f)) {
                HorizontalPager(
                    state = pager,
                    key = { photos[it].id },
                    userScrollEnabled = photos.size > 1,
                    modifier = Modifier.fillMaxSize().testTag("photo-draft-pager"),
                ) { page ->
                    AsyncImage(
                        model = photos[page].frameUri,
                        contentDescription = "Foto ${page + 1} de ${photos.size}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Text(
                    "${current + 1}/${photos.size}", color = Color.White,
                    modifier = Modifier.align(Alignment.TopEnd).padding(10.dp)
                        .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(20.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp).testTag("photo-draft-position"),
                )
            }
        }
        if (editable) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                IconButton(enabled = current > 0 && !pager.isScrollInProgress, onClick = {
                    val id = photos[current].id
                    editedPhotoId = id
                    onMove(id, -1)
                }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Mover foto antes", tint = Color.White) }
                IconButton(enabled = current < photos.lastIndex && !pager.isScrollInProgress, onClick = {
                    val id = photos[current].id
                    editedPhotoId = id
                    onMove(id, 1)
                }) { Icon(Icons.AutoMirrored.Filled.ArrowForward, "Mover foto depois", tint = Color.White) }
                IconButton(onClick = { onCrop(photos[current].id) }) {
                    Icon(Icons.Default.Crop, "Cortar foto", tint = Color.White)
                }
                IconButton(onClick = {
                    editedPhotoId = (photos.getOrNull(current + 1) ?: photos.getOrNull(current - 1))?.id
                    onRemove(photos[current].id)
                }) { Icon(Icons.Default.DeleteOutline, "Remover foto", tint = Color.White) }
                IconButton(onClick = onAdd, enabled = photos.size < PhotoAlbum.MAX_PHOTOS) {
                    Icon(Icons.Default.AddPhotoAlternate, "Adicionar fotos", tint = Color.White)
                }
            }
        }
    }
}
