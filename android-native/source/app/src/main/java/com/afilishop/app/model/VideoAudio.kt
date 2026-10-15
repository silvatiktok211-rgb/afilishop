package com.afilishop.app.model

fun SocialVideo.audioKey(): String = (soundId?.takeIf(String::isNotBlank) ?: sound?.id?.takeIf(String::isNotBlank))
    ?.let { "sound:$it" } ?: "video:$id"
fun SocialVideo.audioSource(): String = soundSourceVideoUrl?.takeIf(String::isNotBlank)
    ?: sound?.sourceVideoUrl?.takeIf(String::isNotBlank) ?: videoUrl
fun SocialVideo.audioOwner(): String = soundOwnerName?.takeIf(String::isNotBlank)
    ?: sound?.ownerName?.takeIf(String::isNotBlank) ?: profile?.displayName?.takeIf(String::isNotBlank) ?: "Criador AfiliShop"
fun SocialVideo.audioTitle(): String = (soundTitle?.takeIf(String::isNotBlank) ?: sound?.title?.takeIf(String::isNotBlank))
    ?.let { if (it.startsWith("Som original - ")) "Som original" else it } ?: "Som original"
/** Flatten transient joined sound metadata before it is saved locally or passed to the editor. */
fun SocialVideo.forAudioReuse(): SocialVideo = copy(
    videoUrl = audioSource(),
    soundId = soundId?.takeIf(String::isNotBlank) ?: sound?.id,
    soundTitle = soundTitle?.takeIf(String::isNotBlank) ?: sound?.title,
    soundOwnerName = audioOwner(),
    soundSourceVideoUrl = audioSource(),
)
fun audioTime(milliseconds: Long): String {
    val seconds = milliseconds.coerceAtLeast(0) / 1_000
    return "${(seconds / 60).toString().padStart(2, '0')}:${(seconds % 60).toString().padStart(2, '0')}"
}
