package com.afilishop.app.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.ExifInterface
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Real Android decoders and pixel dimensions, independent of a hosted backend. */
@RunWith(AndroidJUnit4::class)
class PhotoProcessorDeviceTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun jpegPngAndWebpProduceCleanNaturalAspectJpegs() = runBlocking {
        for (format in listOf(Bitmap.CompressFormat.JPEG, Bitmap.CompressFormat.PNG, Bitmap.CompressFormat.WEBP)) {
            val input = File(context.cacheDir, "photo-format-${format.name}.image")
            val bitmap = Bitmap.createBitmap(600, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
            input.outputStream().use { assertTrue(bitmap.compress(format, 95, it)) }
            bitmap.recycle()
            var output: File? = null
            try {
                val photo = PhotoProcessor.prepare(context, Uri.fromFile(input))
                output = File(Uri.parse(photo.frameUri).path!!)
                val result = BitmapFactory.decodeFile(output.path)
                assertEquals(600, result.width)
                assertEquals(300, result.height)
                assertEquals(photo.width, result.width)
                assertEquals(photo.height, result.height)
                // A non-9:16 image has no baked padding/backdrop at its corners.
                assertTrue(Color.red(result.getPixel(0, 0)) > 240)
                assertTrue(Color.green(result.getPixel(0, 0)) < 15)
                assertTrue(Color.blue(result.getPixel(0, 0)) < 15)
                result.recycle()
            } finally { input.delete(); output?.delete() }
        }
    }

    @Test fun exifRotationIsAppliedBeforeDeterminingAspectRatio() = runBlocking {
        val input = File(context.cacheDir, "photo-exif.jpg")
        val bitmap = Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        input.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        bitmap.recycle()
        ExifInterface(input.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }
        var output: File? = null
        try {
            val photo = PhotoProcessor.prepare(context, Uri.fromFile(input))
            output = File(Uri.parse(photo.frameUri).path!!)
            assertEquals(100, photo.width)
            assertEquals(200, photo.height)
        } finally { input.delete(); output?.delete() }
    }
}
