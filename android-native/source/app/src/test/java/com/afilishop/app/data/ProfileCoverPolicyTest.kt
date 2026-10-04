package com.afilishop.app.data

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream

class ProfileCoverPolicyTest {
    @Test fun onlyTheConfiguredAdministratorMayBeAudible() {
        assertTrue(profileCoverAudioAllowed(PROFILE_COVER_AUDIO_OWNER, true))
        assertFalse(profileCoverAudioAllowed(PROFILE_COVER_AUDIO_OWNER, false))
        assertFalse(profileCoverAudioAllowed("90000000-0000-0000-0000-000000000002", true))
        assertFalse(profileCoverAudioAllowed(null, true))
    }
    @Test fun videosUpToEightSecondsAreAcceptedButLongVideosAreRejected() {
        requireProfileCoverVideoDuration(5735)
        requireProfileCoverVideoDuration(6000)
        requireProfileCoverVideoDuration(6001)
        requireProfileCoverVideoDuration(7999)
        requireProfileCoverVideoDuration(8000)
        assertThrows(IllegalArgumentException::class.java) { requireProfileCoverVideoDuration(8001) }
        assertThrows(IllegalArgumentException::class.java) { requireProfileCoverVideoDuration(0) }
    }
    @Test fun videoReferencesCannotEscapeTheOwnersStorageFolder() {
        val path = "$PROFILE_COVER_AUDIO_OWNER/90000000-0000-0000-0000-000000000011.mp4"
        assertTrue(validProfileCoverPath(PROFILE_COVER_AUDIO_OWNER, path))
        assertTrue(isProfileCoverVideo("https://example.invalid/$path?cache=1"))
        assertFalse(validProfileCoverPath("90000000-0000-0000-0000-000000000002", path))
        assertFalse(validProfileCoverPath(PROFILE_COVER_AUDIO_OWNER, "$PROFILE_COVER_AUDIO_OWNER/../evil.mp4"))
        assertFalse(isProfileCoverVideo("https://example.invalid/cover.gif"))
    }
    @Test fun mp4IsDetectedFromItsContainerHeaderRatherThanAProviderMimeType() {
        val bytes = byteArrayOf(0,0,0,24) + "ftypisom".toByteArray()
        val media = readProfileCoverMedia(ByteArrayInputStream(bytes))
        assertEquals("video/mp4", media.contentType)
        assertEquals("mp4", media.extension)
        assertArrayEquals(bytes, media.bytes)
    }
}

