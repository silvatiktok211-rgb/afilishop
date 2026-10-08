package com.afilishop.app.model

import java.net.URI
import java.util.UUID

/** Versioned storage bundle: JPEG pages plus an MP4 fallback for older clients. */
data class PhotoAlbum private constructor(val directoryUrl: String, val count: Int) {
    val publicationId: String get() = directoryUrl.substringAfterLast('/').removePrefix("photos-v1-$count-")
    val imageUrls: List<String> get() = (1..count).map { "$directoryUrl/$it.jpg" }
    val storageDirectory: String get() = URI(directoryUrl).rawPath.trim('/').split('/').takeLast(3).joinToString("/")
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
            // Both the original Lovable Storage URL and the moderated R2
            // playback URL use <owner>/posts/<versioned-album>/video.mp4.
            val parts = uri.rawPath.split('/')
            if (parts.size < 5) return@runCatching null
            val suffix = parts.takeLast(4)
            if (suffix[1] != "posts" || suffix[3] != "video.mp4") return@runCatching null
            val prefix = parts.dropLast(4).joinToString("/")
            // Invalid Lovable Storage prefixes must never be interpreted as R2.
            if (prefix.startsWith("/storage/") &&
                prefix != "/storage/v1/object/public/videos") return@runCatching null
            if (UUID.fromString(suffix[0]).toString() != suffix[0]) return@runCatching null
            val match = directoryPattern.matchEntire(suffix[2]) ?: return@runCatching null
            PhotoAlbum(url.removeSuffix("/video.mp4"), match.groupValues[1].toInt())
        }.getOrNull()
    }
}
