package com.afilishop.app

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import com.afilishop.app.model.ProfileFrame
import com.afilishop.app.model.ProfileFrames
import com.afilishop.app.ui.components.FrameAvatarPreview
import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ProfileFrameAvatarUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun allTwentyFramesKeepPhotosCircularAndTheFeedDiameterUnchanged() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val portrait = File(context.cacheDir, "frame-portrait-${UUID.randomUUID()}.png")
        val bitmap = Bitmap.createBitmap(32, 64, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.GREEN)
        portrait.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        val uri = Uri.fromFile(portrait).toString()
        val selected = mutableStateOf<ProfileFrame?>(null)
        val feed = mutableStateOf(false)
        val gallery = mutableStateOf(false)
        try {
            compose.setContent {
                Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                    if (gallery.value) {
                        Column(Modifier.fillMaxSize().testTag("frame-gallery").padding(12.dp)) {
                            Text("Molduras • teste circular", color = Color.White, fontSize = 18.sp)
                            Text("Foto de teste: 48 dp em todas as molduras", color = Color.Gray, fontSize = 12.sp)
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(4),
                                modifier = Modifier.fillMaxWidth().weight(1f),
                            ) {
                                items(ProfileFrames.all, key = { it.id }) { frame ->
                                    Column(
                                        Modifier.height(116.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                    ) {
                                        FrameAvatarPreview(uri, frame, photoDiameter = 48.dp)
                                        Text(frame.name, color = Color.White, fontSize = 10.sp, maxLines = 2)
                                    }
                                }
                            }
                        }
                    } else {
                        FrameAvatarPreview(
                            uri, selected.value,
                            modifier = if (feed.value) Modifier.testTag("frame-avatar")
                                else Modifier.size(88.dp, 112.dp).testTag("frame-avatar"),
                            photoDiameter = if (feed.value) 48.dp else null,
                        )
                    }
                }
            }
            val cases: List<ProfileFrame?> = listOf(null) + ProfileFrames.all
            for (feedMode in listOf(false, true)) {
                compose.runOnIdle { feed.value = feedMode }
                for (frame in cases) {
                    compose.runOnIdle { selected.value = frame }
                    compose.waitForIdle()
                    val photo = compose.onNodeWithTag("profile-frame-photo", useUnmergedTree = true)
                    val avatar = compose.onNodeWithTag("frame-avatar", useUnmergedTree = true)
                    val bounds = photo.fetchSemanticsNode().boundsInRoot
                    val parentBounds = avatar.fetchSemanticsNode().boundsInRoot
                    assertEquals("Photo must remain square for ${frame?.id}", bounds.width, bounds.height, 1.5f)
                    if (feedMode) {
                        val expected = 48f * context.resources.displayMetrics.density
                        assertEquals("Frames must not shrink the feed photo: ${frame?.id}", expected, bounds.width, 2f)
                    }
                    compose.waitUntil(20_000) {
                        val pixels = photo.captureToImage().toPixelMap()
                        val centre = pixels[pixels.width / 2, pixels.height / 2]
                        val photoReady = isPhotoGreen(centre)
                        val frameReady = if (frame == null) true else {
                            val rendered = avatar.captureToImage().toPixelMap()
                            val left = bounds.left - parentBounds.left
                            val top = bounds.top - parentBounds.top
                            var ink = false
                            for (y in 0 until rendered.height step 4) {
                                for (x in 0 until rendered.width step 4) {
                                    if (x < left - 2 || x > left + bounds.width + 2 ||
                                        y < top - 2 || y > top + bounds.height + 2) {
                                        val colour = rendered[x, y]
                                        if (maxOf(colour.red, colour.green, colour.blue) > 0.3f) ink = true
                                    }
                                }
                            }
                            ink
                        }
                        photoReady && frameReady
                    }
                    // Sample the actual photo edge after the real packaged overlay has loaded.
                    // Drawing ornaments over this circle used to obscure its top/bottom into an oval.
                    val pixels = photo.captureToImage().toPixelMap()
                    val cx = (pixels.width - 1) / 2f
                    val cy = (pixels.height - 1) / 2f
                    val radius = minOf(pixels.width, pixels.height) * 0.44f
                    for (point in 0 until 8) {
                        val angle = point * Math.PI / 4
                        val x = (cx + cos(angle) * radius).roundToInt().coerceIn(0, pixels.width - 1)
                        val y = (cy + sin(angle) * radius).roundToInt().coerceIn(0, pixels.height - 1)
                        assertTrue("Frame obscured the circular photo: ${frame?.id}, point $point",
                            isPhotoGreen(pixels[x, y]))
                    }
                    if (frame == null) assertFalse("Round photo must not fill square corners", isPhotoGreen(pixels[0, 0]))
                }
            }
            println("PROFILE_FRAME_AVATAR: all 20 original overlays keep a circular, unobscured photo; feed photo remains 48 dp PASS")
            compose.runOnIdle { gallery.value = true }
            compose.waitForIdle()
            val image = compose.onNodeWithTag("frame-gallery").captureToImage().asAndroidBitmap()
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "AfiliShop-Molduras-Circulares-Teste.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/AfiliShopCapture")
            }
            val output = requireNotNull(context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
            context.contentResolver.openOutputStream(output)!!.use { assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally { portrait.delete() }
    }

    private fun isPhotoGreen(colour: Color) = colour.green > 0.95f && colour.red < 0.05f && colour.blue < 0.05f
}
