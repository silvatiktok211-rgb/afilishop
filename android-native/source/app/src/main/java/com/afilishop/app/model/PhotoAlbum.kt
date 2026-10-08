package com.afilishop.app.model

import java.net.URI
import java.util.UUID

/** Versioned storage bundle: JPEG pages plus an MP4 fallback for older clients. */
data class PhotoAlbum private constructor(val directoryUrl: String, val count: Int) {
    val publicationId: String get() = directoryUrl.substringAfterLast('/').removePrefix("photos-v1-$count-")
    val imageUrls: List<String> get() = (1..count).map { "$directoryUrl/$it.jpg" }
    val storageDirectory: String get() = URI(directoryUrl).rawPath.substringAfter("/storage/v1/object/public/videos/")
    val storagePaths: List<String> get() = imagePaths(storageDirectory, count) + "$storageDirectory/video.mp4"

    companion object {
        const val MAX_PHOTOS = 35
        const val PHOTO_DURATION_MS = 6_000L
        private val directoryPattern = Regex("photos-v1-([1-9]|[12][0-9]|3[0-5])-([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})")

        fun imagePaths(directory: String, count: Int): List<String> {
            require(count in 1..MAX_PHOTOS)
            return (1..count).map { "$directory/$it.jpg" }
        }

        fun storageDirectory(userId: String, count: Int, id: UUID = UUID.randomUUID()): String {
            require(count in 1..MAX_PHOTOS)
            require(userId.isNotBlank() && '/' !in userId && '\\' !in userId)
            return "$userId/posts/photos-v1-$count-$id"
        }

        fun fromVideoUrl(url: String): PhotoAlbum? = runCatching {
            val uri = URI(url)
            if (uri.scheme != "https" || uri.host.isNullOrBlank() || uri.rawQuery != null ||
                uri.rawFragment != null || uri.rawUserInfo != null) return@runCatching null
            val parts = uri.rawPath.split('/')
            if (parts.size != 10 || parts.take(6) != listOf("", "storage", "v1", "object", "public", "videos") ||
                parts[6].isBlank() || parts[7] != "posts" || parts.last() != "video.mp4") return@runCatching null
            if (UUID.fromString(parts[6]).toString() != parts[6]) return@runCatching null
            val match = directoryPattern.matchEntire(parts[8]) ?: return@runCatching null
            PhotoAlbum(url.removeSuffix("/video.mp4"), match.groupValues[1].toInt())
        }.getOrNull()
    }
}
