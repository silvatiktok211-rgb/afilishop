package com.afilishop.app.model

import java.net.URI
import java.util.UUID

/** Versioned storage bundle: JPEG pages plus an MP4 fallback for older clients. */
data class PhotoAlbum private constructor(val directoryUrl: String, val count: Int) {
    val publicationId: String get() = directoryUrl.substringAfterLast('/').removePrefix("photos-v1-$count-")
    val imageUrls: List<String> get() = (1..count).map { "$directoryUrl/$it.jpg" }
    val storageDirectory: String get() = URI(directoryUrl).let { uri ->
        val assetPath = if (uri.rawQuery?.startsWith("key=videos/") == true &&
            uri.rawPath == "/functions/v1/r2-video") uri.rawQuery.removePrefix("key=videos/")
            else uri.rawPath.trim('/')
        assetPath.split('/').takeLast(3).joinToString("/")
    }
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
            if (uri.scheme != "https" || uri.host.isNullOrBlank() ||
                uri.rawFragment != null || uri.rawUserInfo != null) return@runCatching null
            // Existing R2 gateway uses a query-key URL, not a CDN path:
            // /functions/v1/r2-video?key=videos/<owner>/posts/<album>/video.mp4.
            // Keep legacy Lovable Storage and direct CDN URLs compatible.
            val parts = if (uri.rawQuery != null) {
                if (uri.rawPath != "/functions/v1/r2-video" ||
                    !uri.rawQuery.startsWith("key=videos/") || "&" in uri.rawQuery ||
                    "%" in uri.rawQuery) return@runCatching null
                ("/" + uri.rawQuery.removePrefix("key=videos/")).split('/')
            } else uri.rawPath.split('/')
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
