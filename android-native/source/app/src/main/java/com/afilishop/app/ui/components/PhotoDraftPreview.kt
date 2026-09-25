package com.afilishop.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.afilishop.app.media.PhotoDraft
import com.afilishop.app.model.PhotoAlbum
import kotlinx.coroutines.launch

@Composable
fun PhotoDraftPreview(
    photos: List<PhotoDraft>,
    editable: Boolean = false,
    onCrop: (String) -> Unit = {},
    onRemove: (String) -> Unit = {},
    onMove: (Int, Int) -> Unit = { _, _ -> },
    onAdd: () -> Unit = {},
) {
    if (photos.isEmpty()) return
    val pager = rememberPagerState(pageCount = { photos.size })
    val scope = rememberCoroutineScope()
    val current = pager.currentPage.coerceIn(photos.indices)
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(state = pager, key = { photos[it].id }, modifier = Modifier.fillMaxSize()) { page ->
            AsyncImage(
                model = photos[page].frameUri,
                contentDescription = "Foto ${page + 1} de ${photos.size}",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Text(
            "${current + 1}/${photos.size}", color = Color.White,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = if (editable) 104.dp else 10.dp, end = 14.dp)
                .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(20.dp)).padding(horizontal = 10.dp, vertical = 5.dp),
        )
        if (editable) {
            Column(
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 78.dp, start = 8.dp, end = 8.dp)
                    .background(Color.Black.copy(alpha = 0.78f), RoundedCornerShape(16.dp)),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(horizontalArrangement = Arrangement.Center) {
                    TextButton(onClick = { onCrop(photos[current].id) }) { Text("Cortar foto") }
                    TextButton(onClick = { onRemove(photos[current].id) }) { Text("Remover") }
                    TextButton(onClick = onAdd, enabled = photos.size < PhotoAlbum.MAX_PHOTOS) { Text("+ Fotos") }
                }
                if (photos.size > 1) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(enabled = current > 0, onClick = {
                            onMove(current, current - 1)
                            scope.launch { pager.scrollToPage(current - 1) }
                        }) { Text("← Antes") }
                        Text("Ordem das fotos", color = Color.White)
                        TextButton(enabled = current < photos.lastIndex, onClick = {
                            onMove(current, current + 1)
                            scope.launch { pager.scrollToPage(current + 1) }
                        }) { Text("Depois →") }
                    }
                }
            }
        }
    }
}
