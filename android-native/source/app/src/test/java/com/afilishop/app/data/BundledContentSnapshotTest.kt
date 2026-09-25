package com.afilishop.app.data

import java.io.File
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonObject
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

        val rawSnapshot = snapshotFile!!.readText()
        val snapshotObject = json.parseToJsonElement(rawSnapshot).jsonObject
        val requiredSections = listOf(
            "products",
            "categories",
            "banners",
            "premiumProducts",
            "profiles",
            "videos",
            "plans",
            "planFeatures",
            "siteSettings",
            "contentSettings",
        )

        requiredSections.forEach { section ->
            assertTrue(
                "snapshot must include array section: $section",
                snapshotObject[section] is JsonArray,
            )
        }

        val snapshot = json.decodeFromString<BundledContentSnapshot>(rawSnapshot)
        val isOfflineBootstrap = requiredSections.all { section ->
            (snapshotObject[section] as JsonArray).isEmpty()
        }

        if (isOfflineBootstrap) {
            assertTrue(
                "offline bootstrap must include generatedAt",
                !snapshot.generatedAt.isNullOrBlank(),
            )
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
