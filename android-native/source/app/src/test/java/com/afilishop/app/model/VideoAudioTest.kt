package com.afilishop.app.model

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class VideoAudioTest {
    private val sound = VideoSound(
        id = "sound-a", ownerName = "Criadora", sourceVideoId = "original",
        sourceVideoUrl = "https://example.test/original.mp4", title = "Meu som",
    )

    @Test fun reusedVideosShareOneBookmarkButUnknownSoundsStaySeparate() {
        val original = SocialVideo("original", videoUrl = sound.sourceVideoUrl, sound = sound)
        val reuse = SocialVideo("reuse", videoUrl = "https://example.test/remix.mp4", soundId = sound.id)
        assertEquals(original.audioKey(), reuse.audioKey())
        assertNotEquals(original.copy(sound = null).audioKey(), reuse.copy(soundId = null).audioKey())
    }

    @Test fun blankFlatFieldsDoNotHideJoinedSoundMetadata() {
        val video = SocialVideo("reuse", videoUrl = "remix", soundId = "", soundTitle = " ", soundSourceVideoUrl = "", sound = sound)
        assertEquals("sound:sound-a", video.audioKey())
        assertEquals("Meu som", video.audioTitle())
        assertEquals(sound.sourceVideoUrl, video.audioSource())
        assertEquals("Criadora", video.audioOwner())
    }

    @Test fun savedSoundKeepsOriginalSourceAfterSerializationDropsTransientJoin() {
        val video = SocialVideo("reuse", videoUrl = "https://example.test/remix.mp4", sound = sound)
        val stored = Json.decodeFromString<SocialVideo>(Json.encodeToString(video.forAudioReuse()))
        assertNull(stored.sound)
        assertEquals(video.audioKey(), stored.audioKey())
        assertEquals(sound.sourceVideoUrl, stored.videoUrl)
        assertEquals(sound.sourceVideoUrl, stored.audioSource())
        assertEquals("Meu som", stored.audioTitle())
        assertEquals("Criadora", stored.audioOwner())
        assertEquals("https://example.test/remix.mp4", video.videoUrl)
    }

    @Test fun flatOriginalSourceWinsAndReuseIsIdempotent() {
        val video = SocialVideo("reuse", videoUrl = "remix", soundSourceVideoUrl = "canonical", sound = sound)
        assertEquals("canonical", video.forAudioReuse().videoUrl)
        assertEquals(video.forAudioReuse(), video.forAudioReuse().forAudioReuse())
    }

    @Test fun unregisteredVideoCanStillBePreviewedAndReused() {
        val video = SocialVideo("new", videoUrl = "https://example.test/new.mp4")
        assertEquals(video.videoUrl, video.audioSource())
        assertEquals("video:new", video.audioKey())
        assertEquals("Som original", video.audioTitle())
        assertEquals("Som original", video.copy(soundTitle = "Som original - castiel").audioTitle())
    }

    @Test fun playbackTimeHandlesUnknownAndLongDurationsWithoutOverflow() {
        assertEquals("00:00", audioTime(-1))
        assertEquals("00:12", audioTime(12_999))
        assertEquals("01:30", audioTime(90_000))
        assertEquals("60:01", audioTime(3_601_000))
    }
}
