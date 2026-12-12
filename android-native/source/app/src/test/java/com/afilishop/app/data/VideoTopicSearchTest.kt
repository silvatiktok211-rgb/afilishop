package com.afilishop.app.data

import com.afilishop.app.model.SocialVideo
import org.junit.Assert.*
import org.junit.Test

class VideoTopicSearchTest {
    @Test fun acceptsLovableProfilesWithoutIds() {
        val result = decodeVideoTopicResponse("""{"videos":[{"id":"v1","user_id":"u1","video_url":"https://example.test/v.mp4","profile":{"display_name":"Ana","avatar_url":null}}],"creators":[],"semantic":true}""")
        assertEquals("u1", result.videos.single().profile?.id)
        assertEquals("Ana", result.videos.single().profile?.displayName)
        assertTrue(result.semantic)
    }

    @Test fun termsAreSafeAndIgnoreStopWords() {
        assertEquals(listOf("café", "viagem"), videoTopicTerms("#Café de viagem%, café"))
        assertTrue(videoTopicTerms("%_,").isEmpty())
    }

    @Test fun spellingAlternativesMatchRobotsAndAccents() {
        assertTrue("robôs" in videoSearchVariants("robo"))
        assertTrue("café" in videoSearchVariants("cafe"))
        assertTrue(videoSearchVariants("x),foo").isEmpty())
        assertTrue(videoSearchVariants("tecnologia").size <= 16)
    }

    @Test fun recentFallbackRecognizesTypoAndAccentsWithoutReturningUnrelatedPosts() {
        val videos = listOf(
            SocialVideo(id = "1", videoUrl = "https://example.test/1", caption = "quem manda shereks"),
            SocialVideo(id = "2", videoUrl = "https://example.test/2", caption = "Sherekis"),
            SocialVideo(id = "3", videoUrl = "https://example.test/3", caption = "filme Netflix"),
            SocialVideo(id = "4", videoUrl = "https://example.test/4", aiTopics = listOf("ginásio")),
            SocialVideo(id = "5", videoUrl = "https://example.test/5", caption = "Shrek", isActive = false)
        )
        assertEquals(listOf("1", "2"), matchRecentVideoSearch("shrek", videos).map { it.id })
        assertEquals(listOf("3"), matchRecentVideoSearch("NETFLIX", videos).map { it.id })
        assertEquals(listOf("4"), matchRecentVideoSearch("ginasio", videos).map { it.id })
        assertTrue(matchRecentVideoSearch("shrek netflix", videos).isEmpty())
        assertFalse(nearVideoSearchPrefix("ab", "ac"))
        assertTrue(nearVideoSearchPrefix("shrek", "shereks"))
        assertTrue(nearVideoSearchPrefix("shrek", "shrek"))
    }

    @Test fun partialResultsKeepCreatorsAndAvoidDuplicates() {
        val video = SocialVideo(id = "v", videoUrl = "https://example.test/v", userId = "u", aiTopics = listOf("robôs"))
        val first = VideoTopicSearchResult(listOf(video), listOf(VideoTopicCreator("u", "Ana")))
        val next = VideoTopicSearchResult(listOf(video.copy(aiTopics = emptyList())), semantic = true)
        val merged = mergeTopicSearch(first, next)
        assertEquals(1, merged.videos.size)
        assertEquals(listOf("robôs"), merged.videos.single().aiTopics)
        assertEquals("Ana", merged.creators.single().displayName)
        assertTrue(merged.semantic)
    }

    @Test fun trendsUseDistinctActualVideos() {
        val one = SocialVideo(id = "1", videoUrl = "https://example.test/1", caption = "#viagem #viagem #praia")
        val two = SocialVideo(id = "2", videoUrl = "https://example.test/2", caption = "#viagem")
        val hidden = SocialVideo(id = "3", videoUrl = "https://example.test/3", caption = "#oculto", isActive = false)
        assertEquals(listOf("#viagem", "#praia"), recentVideoHashtags(listOf(one, one, two, hidden)))
    }
}
