package com.afilishop.app

import android.content.Context
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.afilishop.app.data.*
import com.afilishop.app.ui.components.ProfileCoverVideo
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
    private fun sample(): File = File(context.cacheDir, "cover-fixture-${UUID.randomUUID()}.mp4").also { f ->
        InstrumentationRegistry.getInstrumentation().context.assets.open("profile_cover_sample.mp4").use { input ->
            f.outputStream().use { input.copyTo(it) }
        }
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
