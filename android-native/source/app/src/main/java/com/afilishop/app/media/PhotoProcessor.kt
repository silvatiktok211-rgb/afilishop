package com.afilishop.app.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

object PhotoProcessor {
    const val FRAME_WIDTH = 1080
    const val FRAME_HEIGHT = 1920
    private data class DecodedPhoto(val bitmap: Bitmap, val mimeType: String?)
    private val heifMimeTypes = setOf("image/heic", "image/heif", "image/heic-sequence", "image/heif-sequence")

    suspend fun loadUpright(context: Context, uri: Uri, maxEdge: Int = 2048): Bitmap =
        decodeUpright(context, uri, maxEdge).bitmap

    private suspend fun decodeUpright(context: Context, uri: Uri, maxEdge: Int = 2048): DecodedPhoto = withContext(Dispatchers.IO) {
        require(maxEdge > 0)
        val mime = context.contentResolver.getType(uri)?.substringBefore(';')?.lowercase()
        // HEIF decoding starts on API 28; the capability-query API starts on 29.
        // Android 9 tries its decoder, so a supported device is not rejected.
        if (mime in heifMimeTypes && (Build.VERSION.SDK_INT < 28 ||
                (Build.VERSION.SDK_INT >= 29 && !ImageDecoder.isMimeTypeSupported("image/heif")))) {
            throw PhotoPreparationException("Este aparelho não consegue abrir HEIC/HEIF. Escolha uma foto JPEG, PNG ou WebP.")
        }
        var detectedMime: String? = mime
        val decoded = if (Build.VERSION.SDK_INT >= 28) {
            try {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                    detectedMime = info.mimeType
                    val scale = min(1f, maxEdge.toFloat() / max(info.size.width, info.size.height))
                    decoder.setTargetSize(max(1, (info.size.width * scale).roundToInt()), max(1, (info.size.height * scale).roundToInt()))
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            } catch (failure: Exception) {
                if (failure is kotlinx.coroutines.CancellationException) throw failure
                if (mime in heifMimeTypes || detectedMime in heifMimeTypes) {
                    throw PhotoPreparationException("Não foi possível abrir esta foto HEIC/HEIF neste aparelho. Escolha JPEG, PNG ou WebP.")
                }
                throw failure
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Não foi possível abrir esta foto." }
            detectedMime = bounds.outMimeType
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / sample > maxEdge) sample *= 2
            val bitmap = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: error("Não foi possível ler esta foto.")
            val orientation = runCatching {
                context.contentResolver.openInputStream(uri)?.use {
                    ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                }
            }.getOrNull()
            val matrix = Matrix().apply {
                when (orientation) {
                    ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> setScale(-1f, 1f)
                    ExifInterface.ORIENTATION_ROTATE_180 -> setRotate(180f)
                    ExifInterface.ORIENTATION_FLIP_VERTICAL -> setScale(1f, -1f)
                    ExifInterface.ORIENTATION_TRANSPOSE -> { setRotate(90f); postScale(-1f, 1f) }
                    ExifInterface.ORIENTATION_ROTATE_90 -> setRotate(90f)
                    ExifInterface.ORIENTATION_TRANSVERSE -> { setRotate(270f); postScale(-1f, 1f) }
                    ExifInterface.ORIENTATION_ROTATE_270 -> setRotate(270f)
                }
            }
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also {
                if (it !== bitmap) bitmap.recycle()
            }
        }
        DecodedPhoto(decoded, detectedMime)
    }

    suspend fun prepare(context: Context, uri: Uri, crop: PhotoCrop = PhotoCrop(), id: String = UUID.randomUUID().toString()): PhotoDraft =
        withContext(Dispatchers.IO) {
            val decoded = decodeUpright(context, uri)
            val source = decoded.bitmap
            val output = File(context.cacheDir, "afilishop_photo_frame_${UUID.randomUUID()}.jpg")
            var frame: Bitmap? = null
            try {
                ensureActive()
                val rect = Rect(
                    (crop.left * source.width).toInt().coerceIn(0, source.width - 1),
                    (crop.top * source.height).toInt().coerceIn(0, source.height - 1),
                    (crop.right * source.width).roundToInt().coerceIn(1, source.width),
                    (crop.bottom * source.height).roundToInt().coerceIn(1, source.height),
                )
                rect.right = max(rect.left + 1, rect.right)
                rect.bottom = max(rect.top + 1, rect.bottom)
                val size = fittedPhotoSize(rect.width(), rect.height(), FRAME_WIDTH, FRAME_HEIGHT)
                val canvasBitmap = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
                frame = canvasBitmap
                val canvas = Canvas(canvasBitmap)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                // Alpha is composited on the app's black background. All other
                // pixels keep their color; no filter or automatic crop is applied.
                canvas.drawColor(Color.BLACK)
                canvas.drawBitmap(source, rect, Rect(0, 0, size.width, size.height), paint)
                output.outputStream().use { check(canvasBitmap.compress(Bitmap.CompressFormat.JPEG, 93, it)) }
                ensureActive()
                PhotoDraft(
                    id, uri.toString(), Uri.fromFile(output).toString(), crop,
                    width = size.width, height = size.height,
                    sourceMimeType = decoded.mimeType,
                )
            } catch (failure: Throwable) {
                output.delete()
                throw failure
            } finally {
                frame?.recycle()
                source.recycle()
            }
        }
}

class PhotoPreparationException(message: String) : Exception(message)
