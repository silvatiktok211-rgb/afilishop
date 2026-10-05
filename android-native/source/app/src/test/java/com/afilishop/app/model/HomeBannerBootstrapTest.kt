package com.afilishop.app.model

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class HomeBannerBootstrapTest {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

    @Test fun liveBootstrapKeepsVideoAndImagesInServerOrder() {
        val payload = json.decodeFromString<HomeBannerBootstrap>("""
            {"generatedAt":"2026-10-05T15:15:08Z","products":[],"profile_covers":[{"id":"profile"}],
             "banners":[{"id":"video","type":"video","media_url":"https://cdn.example/banner.mp4","title":null},
                        {"id":"gif","type":"image","media_url":"https://cdn.example/banner.gif"}],"warnings":[]}
        """)
        assertEquals(listOf("video", "gif"), payload.requireBanners().map { it.id })
        assertTrue(payload.requireBanners().first().isVideo())
        assertFalse(payload.requireBanners().last().isVideo())
    }

    @Test fun administratorRemovingEveryBannerIsAnAuthoritativeEmptyList() {
        assertTrue(json.decodeFromString<HomeBannerBootstrap>("""{"banners":[],"warnings":[]}""").requireBanners().isEmpty())
    }

    @Test fun aBannerQueryWarningMustNotEraseAnAlreadyLoadedBanner() {
        assertThrows(IllegalStateException::class.java) {
            json.decodeFromString<HomeBannerBootstrap>("""{"banners":[],"warnings":["banners"]}""").requireBanners()
        }
    }

    @Test fun missingBannersAndBootstrapFailureAreNotValidEmptyResponses() {
        listOf("{}", """{"banners":[],"warnings":["bootstrap"]}""").forEach { body ->
            assertThrows(IllegalStateException::class.java) { json.decodeFromString<HomeBannerBootstrap>(body).requireBanners() }
        }
    }

    @Test fun anUnrelatedVideoFeedWarningDoesNotDiscardValidHomeBanners() {
        assertEquals("home", json.decodeFromString<HomeBannerBootstrap>(
            """{"banners":[{"id":"home","media_url":"/banner.png"}],"warnings":["videos"]}""",
        ).requireBanners().single().id)
    }

    @Test fun videoDetectionAcceptsSignedUrlsUppercasePathsAndMimeTypes() {
        listOf(
            Banner("a", mediaUrl = "https://cdn.example/BANNER.MP4?token=signature#fragment", type = "image"),
            Banner("b", mediaUrl = "/media/clip", type = " VIDEO "),
            Banner("c", mediaUrl = "/media/clip", type = "video/mp4"),
        ).forEach { assertTrue(it.isVideo()) }
        assertFalse(Banner("image", mediaUrl = "https://cdn.example/banner.gif?redirect=clip.mp4", type = "image").isVideo())
    }

    @Test fun commonImageFormatsStayInTheImageDecoder() {
        listOf("jpg", "jpeg", "png", "webp", "gif").forEach { extension ->
            assertFalse(Banner(extension, mediaUrl = "https://cdn.example/banner.$extension?version=2").isVideo())
        }
    }

    @Test fun mediaAndLinksResolveAgainstTheExistingSiteWithoutLosingSignatures() {
        val site = "https://afilishop.lovable.app"
        assertEquals("https://afilishop.lovable.app/banners/a.gif", Banner("a", mediaUrl = "/banners/a.gif").resolvedMediaUrl(site))
        assertEquals("https://cdn.example/a.mp4?token=abc%2B123", Banner("b", mediaUrl = "//cdn.example/a.mp4?token=abc%2B123").resolvedMediaUrl(site))
        assertEquals("https://afilishop.lovable.app/produto/123?ref=banner", Banner("c", linkUrl = "/produto/123?ref=banner").resolvedLinkUrl(site))
    }

    @Test fun invalidMediaUrlsFailSafelyWithoutOpeningOtherSchemes() {
        val site = "https://afilishop.lovable.app"
        listOf(null, "", "javascript:alert(1)", "file:///private/file", "https://", "https://bad host/a.png").forEach {
            assertNull(Banner("bad", mediaUrl = it, linkUrl = it).resolvedMediaUrl(site))
            assertNull(Banner("bad", mediaUrl = it, linkUrl = it).resolvedLinkUrl(site))
        }
    }

    @Test fun malformedBootstrapDoesNotBecomeAnEmptySuccessfulRefresh() {
        assertThrows(Exception::class.java) { json.decodeFromString<HomeBannerBootstrap>("<html>erro</html>").requireBanners() }
    }
}
