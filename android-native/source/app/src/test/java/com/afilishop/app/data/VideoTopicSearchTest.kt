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

    @Test fun trendsUseDistinctActualVideos() {
        val one = SocialVideo(id = "1", videoUrl = "https://example.test/1", caption = "#viagem #viagem #praia")
        val two = SocialVideo(id = "2", videoUrl = "https://example.test/2", caption = "#viagem")
        val hidden = SocialVideo(id = "3", videoUrl = "https://example.test/3", caption = "#oculto", isActive = false)
        assertEquals(listOf("#viagem", "#praia"), recentVideoHashtags(listOf(one, one, two, hidden)))
    }
}
