package com.afilishop.app

import android.content.Context
import android.content.ContentValues
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import androidx.compose.ui.test.onNodeWithText
import android.net.Uri
import android.provider.MediaStore
import android.view.TextureView
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.afilishop.app.data.*
import com.afilishop.app.ui.components.ProfileCoverVideo
import com.afilishop.app.ui.components.AfiliVideoPlayerView
import com.afilishop.app.ui.screens.ProfileCoverHeader
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

@androidx.annotation.OptIn(UnstableApi::class)
class ProfileCoverVideoUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private fun sample(name: String = "profile_cover_sample.mp4"): File = File(context.cacheDir, "cover-fixture-${UUID.randomUUID()}.mp4").also { f ->
        InstrumentationRegistry.getInstrumentation().context.assets.open(name).use { input ->
            f.outputStream().use { input.copyTo(it) }
        }
    }
    @Test fun zoomedVideoFadesInsideItsHeaderAndCannotPaintOverFollowerMetrics() {
        val input = sample("profile_cover_red.mp4")
        try {
            compose.setContent {
                Column(Modifier.fillMaxSize().background(Color.Black)) {
                    ProfileCoverHeader(Uri.fromFile(input).toString(), PROFILE_COVER_AUDIO_OWNER,
                        null, false, true, { false }, true,
                        Modifier.fillMaxWidth().height(160.dp), {})
                    Box(Modifier.fillMaxWidth().height(72.dp), contentAlignment = Alignment.Center) {
                        Text("5 Seguindo     9 Seguidores     70.5k Curtidas", color = Color.White)
                    }
                }
            }
            lateinit var native: AfiliVideoPlayerView
            var left = 0; var top = 0; var width = 0; var height = 0
            compose.runOnIdle {
                native = compose.activity.findViewById(R.id.profile_cover_player)
                assertTrue("The cover must use a composited, clipped video surface", native.videoSurfaceView is TextureView)
                val location = IntArray(2)
                native.getLocationOnScreen(location)
                left = location[0]; top = location[1]; width = native.width; height = native.height
            }
            compose.onNodeWithText("Trocar capa").assertDoesNotExist()
            val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
            // Check the real window pixels so a blank/unrendered video cannot make the test pass.
            compose.waitUntil(30_000) {
                val frame = automation.takeScreenshot()
                if (frame == null) false else {
                    val pixel = frame.getPixel(left + width / 2, top + height / 3)
                    frame.recycle()
                    android.graphics.Color.red(pixel) > 150 && android.graphics.Color.green(pixel) < 40
                }
            }
            val frame = requireNotNull(automation.takeScreenshot())
            try {
                val fadePixel = frame.getPixel(left + width / 2, top + height * 3 / 4)
                assertTrue("The real video must blend progressively into the profile", android.graphics.Color.red(fadePixel) in 60..200)
                // The last pixels of the actual cover must have faded into the black profile.
                for (x in left + 8 until left + width - 8 step 8) {
                    val pixel = frame.getPixel(x, top + height - 2)
                    assertTrue("Cover gradient must end in black", android.graphics.Color.red(pixel) < 40)
                }
                // Zoom increases the native video's height. Its overflow used to appear below the fade.
                for (y in top + height + 4 until top + height + 28 step 2) {
                    for (x in left + 8 until left + width - 8 step 8) {
                        val pixel = frame.getPixel(x, y)
                        val r = android.graphics.Color.red(pixel)
                        assertFalse("Video leaked over follower metrics at ($x,$y)", r > 80 &&
                            r > android.graphics.Color.green(pixel) + 40 && r > android.graphics.Color.blue(pixel) + 40)
                    }
                }
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, "AfiliShop-Capa-Recorte-Teste.png")
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/AfiliShopCapture")
                }
                val uri = requireNotNull(context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
                context.contentResolver.openOutputStream(uri)!!.use { assertTrue(frame.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                println("PROFILE_COVER_VIDEO: actual cover gradient black at edge, no video overflow over follower metrics PASS")
            } finally { frame.recycle() }
        } finally { input.delete() }
    }
    @Test fun compressionKeepsOwnerAudioAndPhysicallyRemovesOtherUsersAudio() = runBlocking {
        val input = sample()
        var audible: PreparedProfileCoverVideo? = null
        var silent: PreparedProfileCoverVideo? = null
        try {
            assertTrue(inspectProfileCoverVideo(input).hasAudio)
            audible = prepareProfileCoverVideo(context, input, true)
            silent = prepareProfileCoverVideo(context, input, false)
            assertTrue(inspectProfileCoverVideo(audible.file).hasAudio)
            assertFalse(inspectProfileCoverVideo(silent.file).hasAudio)
            for (export in listOf(requireNotNull(audible), requireNotNull(silent))) {
                assertTrue(export.durationMs in 1..PROFILE_COVER_MAX_VIDEO_MS)
                assertTrue(export.file.length() < input.length())
                assertTrue(export.file.length() < 1_000_000)
            }
            println("PROFILE_COVER_VIDEO: owner audio retained, ordinary audio track absent, compressed outputs PASS")
        } finally { audible?.file?.delete(); silent?.file?.delete(); input.delete() }
    }
    @Test fun eightSecondVideoIsExportedWithoutTruncatingToSixSeconds() = runBlocking {
        val input = sample("profile_cover_eight_seconds.mp4")
        var exported: PreparedProfileCoverVideo? = null
        try {
            val metadata = MediaMetadataRetriever()
            val containerDuration = try {
                metadata.setDataSource(input.absolutePath)
                metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
            } finally { metadata.release() }
            assertTrue("Fixture includes the AAC container padding", containerDuration >= 8_000L)
            assertEquals("Use video-track duration instead of AAC padding", 8_000L, inspectProfileCoverVideo(input).durationMs)
            exported = prepareProfileCoverVideo(context, input, false)
            assertTrue("Eight-second input must keep its full duration", exported.durationMs in 7_900L..8_000L)
            val info = inspectProfileCoverVideo(exported.file)
            assertTrue(info.durationMs in 7_900L..8_100L)
            assertFalse(info.hasAudio)
            assertTrue(exported.file.length() in 1..PROFILE_COVER_MAX_BYTES.toLong())
            println("PROFILE_COVER_VIDEO: eight-second export keeps full duration, removes audio and respects 8 MB PASS")
        } finally { exported?.file?.delete(); input.delete() }
    }
    @Test fun firstVisitAudioStopsAfterOneLoopAndDoesNotRestartWhenCoverReturns() {
        val input = sample()
        val visible = mutableStateOf(true)
        val volume = AtomicReference(0f)
        val playing = AtomicBoolean(false)
        val claims = AtomicInteger(0)
        try {
            compose.setContent {
                ProfileCoverVideo(Uri.fromFile(input).toString(), PROFILE_COVER_AUDIO_OWNER, null, true,
                    visible.value, { claims.incrementAndGet(); true }, Modifier.fillMaxSize(),
                    onPlayerCreated = { player -> player.addListener(object : Player.Listener {
                        override fun onVolumeChanged(v: Float) { volume.set(v) }
                        override fun onIsPlayingChanged(p: Boolean) { playing.set(p) }
                    }) })
            }
            compose.waitUntil(30_000) { volume.get() > 0f && playing.get() }
            compose.waitUntil(10_000) { volume.get() == 0f && playing.get() }
            compose.runOnIdle { visible.value = false }
            compose.waitUntil(5_000) { !playing.get() && volume.get() == 0f }
            compose.runOnIdle { visible.value = true }
            compose.waitUntil(5_000) { playing.get() }
            assertEquals(0f, volume.get(), 0f)
            assertEquals(1, claims.get())
            println("PROFILE_COVER_VIDEO: first pass audible, loop and returning cover silent, hidden cover paused PASS")
        } finally { input.delete() }
    }
    @Test fun anotherProfileCannotPlayAudioEvenWithAnIncorrectServerFlag() {
        val input = sample()
        val volume = AtomicReference(0f)
        val playing = AtomicBoolean(false)
        val claims = AtomicInteger(0)
        try {
            compose.setContent {
                ProfileCoverVideo(Uri.fromFile(input).toString(), "90000000-0000-0000-0000-000000000002", null, true,
                    true, { claims.incrementAndGet(); true }, Modifier.fillMaxSize(),
                    onPlayerCreated = { player -> player.addListener(object : Player.Listener {
                        override fun onVolumeChanged(v: Float) { volume.set(v) }
                        override fun onIsPlayingChanged(p: Boolean) { playing.set(p) }
                    }) })
            }
            compose.waitUntil(30_000) { playing.get() }
            assertEquals(0f, volume.get(), 0f)
            assertEquals(0, claims.get())
            println("PROFILE_COVER_VIDEO: non-owner stays silent even with forged flag PASS")
        } finally { input.delete() }
    }
    @Test fun anonymousFirstVisitIsAtomicAndSurvivesReopeningTheStore() = runBlocking {
        val file = File(context.cacheDir, "cover-visits-${UUID.randomUUID()}.preferences_pb")
        val firstScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val secondScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        try {
            val first = ProfileCoverAudioVisits(PreferenceDataStoreFactory.create(scope = firstScope) { file })
            val results = (1..12).map { async(Dispatchers.IO) { first.claimAnonymous(PROFILE_COVER_AUDIO_OWNER) } }.awaitAll()
            assertEquals(1, results.count { it })
            firstScope.coroutineContext[Job]!!.cancelAndJoin()
            val reopened = ProfileCoverAudioVisits(PreferenceDataStoreFactory.create(scope = secondScope) { file })
            assertFalse(reopened.claimAnonymous(PROFILE_COVER_AUDIO_OWNER))
            assertFalse(reopened.claimAnonymous("90000000-0000-0000-0000-000000000002"))
            println("PROFILE_COVER_VIDEO: anonymous concurrent claim and persistent first visit PASS")
        } finally {
            firstScope.coroutineContext[Job]!!.cancelAndJoin()
            secondScope.coroutineContext[Job]!!.cancelAndJoin()
            file.delete()
        }
    }
}
