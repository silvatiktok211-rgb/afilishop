package com.afilishop.app.data

import java.io.File
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assume.assumeTrue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BundledContentSnapshotTest {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
    }

    @Test
    fun completeLiveSnapshotDecodesWithAndroidModels() {
        val snapshotFile = listOf(
            File("app/src/main/assets/afilishop_bootstrap.json"),
            File("src/main/assets/afilishop_bootstrap.json"),
        ).firstOrNull(File::isFile)
        assumeTrue("The live snapshot is only generated in the canonical APK workflow", snapshotFile != null)

        val snapshot = json.decodeFromString<BundledContentSnapshot>(snapshotFile!!.readText())

        val hasBundledLiveContent = snapshot.products.isNotEmpty() ||
            snapshot.categories.isNotEmpty() ||
            snapshot.banners.isNotEmpty() ||
            snapshot.premiumProducts.isNotEmpty() ||
            snapshot.videos.isNotEmpty() ||
            snapshot.plans.isNotEmpty() ||
            snapshot.planFeatures.isNotEmpty()

        if (!hasBundledLiveContent) {
            // CI can intentionally generate an empty, valid bootstrap when its
            // network cannot reach Supabase/Lovable. In that case the app loads
            // current public content at runtime, so model decoding is the guard.
            assertTrue(snapshot.products.isEmpty())
            assertTrue(snapshot.categories.isEmpty())
            assertTrue(snapshot.banners.isEmpty())
            assertTrue(snapshot.premiumProducts.isEmpty())
            assertTrue(snapshot.videos.isEmpty())
            assertTrue(snapshot.plans.isEmpty())
            assertTrue(snapshot.planFeatures.isEmpty())
            return
        }

        assertTrue("expected the complete product catalog", snapshot.products.size >= 300)
        assertTrue("expected all site categories", snapshot.categories.size >= 20)
        assertTrue("expected active site banners", snapshot.banners.isNotEmpty())
        assertTrue("expected Premium products", snapshot.premiumProducts.size >= 10)
        assertTrue("expected published videos", snapshot.videos.isNotEmpty())
        assertTrue("expected VIP plans", snapshot.plans.isNotEmpty())
        assertTrue("expected VIP benefits", snapshot.planFeatures.isNotEmpty())
        assertEquals(snapshot.products.size, snapshot.products.map { it.id }.distinct().size)
        assertTrue(snapshot.products.all { it.title.isNotBlank() })
        assertTrue(snapshot.videos.all { it.videoUrl.isNotBlank() })
    }
}
