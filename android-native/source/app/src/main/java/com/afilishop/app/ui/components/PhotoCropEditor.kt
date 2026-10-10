package com.afilishop.app.ui.components

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import com.afilishop.app.ui.components.AfiliButton as Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.afilishop.app.media.CropHandle
import com.afilishop.app.media.PhotoCrop
import com.afilishop.app.media.PhotoDraft
import com.afilishop.app.media.PhotoProcessor
import kotlin.math.min
import kotlinx.coroutines.CancellationException

@Composable
fun PhotoCropEditor(
    photo: PhotoDraft,
    busy: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onConfirm: (PhotoCrop) -> Unit,
) {
    val context = LocalContext.current
    var bitmap by remember(photo.id) { mutableStateOf<Bitmap?>(null) }
    var loadError by remember(photo.id) { mutableStateOf<String?>(null) }
    var crop by remember(photo.id) { mutableStateOf(photo.crop) }
    var aspect by remember(photo.id) { mutableStateOf<Float?>(null) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var handle by remember { mutableStateOf(CropHandle.MOVE) }
    val handleRadius = with(LocalDensity.current) { 28.dp.toPx() }

    LaunchedEffect(photo.sourceUri) {
        try {
            bitmap = PhotoProcessor.loadUpright(context, Uri.parse(photo.sourceUri), 1600)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            loadError = "Não foi possível abrir esta foto. Escolha a imagem novamente."
        }
    }
    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = !busy),
    ) {
        Column(Modifier.fillMaxSize().background(Color.Black).padding(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancelar") }
                Text("Cortar foto", color = Color.White)
                Button(onClick = { onConfirm(crop) }, enabled = bitmap != null && !busy) { Text("Aplicar") }
            }
            Text("Arraste os cantos para cortar ou o centro para mover.", color = Color.LightGray, modifier = Modifier.padding(vertical = 12.dp))
            Box(Modifier.fillMaxWidth().weight(1f).onSizeChanged { viewport = it }, contentAlignment = Alignment.Center) {
                val source = bitmap
                if (source == null) {
                    if (loadError == null) CircularProgressIndicator()
                } else {
                    Image(source.asImageBitmap(), "Área de recorte", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    val scale = min(viewport.width.toFloat() / source.width, viewport.height.toFloat() / source.height)
                    val width = source.width * scale
                    val height = source.height * scale
                    val origin = Offset((viewport.width - width) / 2f, (viewport.height - height) / 2f)
                    Canvas(
                        Modifier.fillMaxSize().pointerInput(photo.id, viewport, aspect, busy) {
                            if (busy || width <= 0f || height <= 0f) return@pointerInput
                            detectDragGestures(
                                onDragStart = { point ->
                                    val corners = listOf(
                                        CropHandle.TOP_LEFT to Offset(crop.left, crop.top),
                                        CropHandle.TOP_RIGHT to Offset(crop.right, crop.top),
                                        CropHandle.BOTTOM_LEFT to Offset(crop.left, crop.bottom),
                                        CropHandle.BOTTOM_RIGHT to Offset(crop.right, crop.bottom),
                                    )
                                    val nearest = corners.minByOrNull { (_, corner) ->
                                        (point - origin - Offset(corner.x * width, corner.y * height)).getDistance()
                                    }
                                    handle = if (nearest != null &&
                                        (point - origin - Offset(nearest.second.x * width, nearest.second.y * height)).getDistance() <= handleRadius
                                    ) nearest.first else CropHandle.MOVE
                                },
                                onDrag = { change, drag ->
                                    change.consume()
                                    crop = crop.drag(handle, drag.x / width, drag.y / height, aspect?.div(source.width.toFloat() / source.height))
                                },
                            )
                        },
                    ) {
                        val left = origin.x + crop.left * width
                        val right = origin.x + crop.right * width
                        val top = origin.y + crop.top * height
                        val bottom = origin.y + crop.bottom * height
                        val shade = Color.Black.copy(alpha = 0.62f)
                        drawRect(shade, size = Size(size.width, top))
                        drawRect(shade, Offset(0f, bottom), Size(size.width, size.height - bottom))
                        drawRect(shade, Offset(0f, top), Size(left, bottom - top))
                        drawRect(shade, Offset(right, top), Size(size.width - right, bottom - top))
                        drawRect(Color.White, Offset(left, top), Size(right - left, bottom - top), style = Stroke(2.dp.toPx()))
                        for (step in 1..2) {
                            val x = left + (right - left) * step / 3f
                            val y = top + (bottom - top) * step / 3f
                            drawLine(Color.White.copy(alpha = 0.5f), Offset(x, top), Offset(x, bottom))
                            drawLine(Color.White.copy(alpha = 0.5f), Offset(left, y), Offset(right, y))
                        }
                        listOf(Offset(left, top), Offset(right, top), Offset(left, bottom), Offset(right, bottom)).forEach {
                            drawCircle(Color.White, 5.dp.toPx(), it)
                        }
                    }
                }
                if (busy) CircularProgressIndicator(modifier = Modifier.size(40.dp))
            }
            (error ?: loadError)?.let { Text(it, color = Color.White, modifier = Modifier.padding(vertical = 8.dp)) }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Livre" to null, "9:16" to 9f / 16f, "4:5" to 4f / 5f, "1:1" to 1f).forEach { (label, ratio) ->
                    FilterChip(
                        selected = aspect == ratio,
                        onClick = {
                            aspect = ratio
                            bitmap?.let { if (ratio != null) crop = PhotoCrop.centered(it.width.toFloat() / it.height, ratio) }
                        },
                        enabled = !busy && bitmap != null,
                        label = { Text(label) },
                    )
                }
            }
            TextButton(onClick = { crop = PhotoCrop(); aspect = null }, enabled = !busy) { Text("Restaurar original") }
        }
    }
}

