package com.afilishop.app.data

internal const val PROFILE_COVER_AUDIO_OWNER = "48883d13-bb16-4682-a38c-59f3fb75642e"
internal const val PROFILE_COVER_MAX_VIDEO_MS = 6_000L

data class ProfileCoverState(val url: String, val audioEnabled: Boolean)

internal fun isProfileCoverVideo(url: String?): Boolean =
    url?.substringBefore('?')?.substringBefore('#')?.endsWith(".mp4", ignoreCase = true) == true

internal fun profileCoverAudioAllowed(ownerId: String?, serverEnabled: Boolean): Boolean =
    ownerId == PROFILE_COVER_AUDIO_OWNER && serverEnabled

internal fun validProfileCoverPath(ownerId: String, path: String): Boolean =
    path.matches(Regex("${Regex.escape(ownerId)}/[0-9a-f-]{36}\\.(jpg|png|gif|webp|mp4)"))

internal fun requireProfileCoverVideoDuration(durationMs: Long) {
    require(durationMs in 1..PROFILE_COVER_MAX_VIDEO_MS) { "Escolha um vídeo de até 6 segundos." }
}
