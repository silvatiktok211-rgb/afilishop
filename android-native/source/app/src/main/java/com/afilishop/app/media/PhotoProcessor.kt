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
import android.graphics.RectF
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

    suspend fun loadUpright(context: Context, uri: Uri, maxEdge: Int = 2048): Bitmap = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                val scale = min(1f, maxEdge.toFloat() / max(info.size.width, info.size.height))
                decoder.setTargetSize(max(1, (info.size.width * scale).roundToInt()), max(1, (info.size.height * scale).roundToInt()))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Não foi possível abrir esta foto." }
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
    }

    suspend fun prepare(context: Context, uri: Uri, crop: PhotoCrop = PhotoCrop(), id: String = UUID.randomUUID().toString()): PhotoDraft =
        withContext(Dispatchers.IO) {
            val source = loadUpright(context, uri)
            val output = File(context.cacheDir, "afilishop_photo_frame_${UUID.randomUUID()}.jpg")
            var frame: Bitmap? = null
            var backdrop: Bitmap? = null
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
                val canvasBitmap = Bitmap.createBitmap(FRAME_WIDTH, FRAME_HEIGHT, Bitmap.Config.ARGB_8888)
                frame = canvasBitmap
                val canvas = Canvas(canvasBitmap)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                // Only the selected crop contributes to the soft background. Pixels outside
                // a crop must never reappear in a published image, even as a blurred backdrop.
                val background = Bitmap.createBitmap(24, 42, Bitmap.Config.ARGB_8888)
                backdrop = background
                Canvas(background).drawBitmap(source, rect, Rect(0, 0, 24, 42), paint)
                canvas.drawColor(Color.BLACK)
                canvas.drawBitmap(background, null, Rect(0, 0, FRAME_WIDTH, FRAME_HEIGHT), paint)
                canvas.drawColor(0x66000000)
                val scale = min(FRAME_WIDTH.toFloat() / rect.width(), FRAME_HEIGHT.toFloat() / rect.height())
                val width = rect.width() * scale
                val height = rect.height() * scale
                val left = (FRAME_WIDTH - width) / 2f
                val top = (FRAME_HEIGHT - height) / 2f
                canvas.drawBitmap(source, rect, RectF(left, top, left + width, top + height), paint)
                output.outputStream().use { check(canvasBitmap.compress(Bitmap.CompressFormat.JPEG, 93, it)) }
                ensureActive()
                PhotoDraft(id, uri.toString(), Uri.fromFile(output).toString(), crop)
            } catch (failure: Throwable) {
                output.delete()
                throw failure
            } finally {
                backdrop?.recycle()
                frame?.recycle()
                source.recycle()
            }
        }
}
