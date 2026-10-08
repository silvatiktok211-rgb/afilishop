package com.afilishop.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import com.afilishop.app.model.PhotoAlbum

@Serializable
data class MediaUploadDraft(
    val id: String,
    val directory: String,
    @SerialName("photo_count") val photoCount: Int,
    @SerialName("video_url") val videoUrl: String,
    @SerialName("thumbnail_url") val thumbnailUrl: String? = null,
) {
    val paths: List<String> get() = (1..photoCount).map { "$directory/$it.jpg" } + "$directory/video.mp4"
}

@Serializable
data class MediaPublicationReceipt(val id: String, val status: String, val reason: String = "queued") {
    val message: String get() = when (status) {
        "approved" -> "Publicação criada."
        "rejected" -> "Esta mídia foi bloqueada por conteúdo impróprio. Ela não foi publicada."
        else -> if (reason == "quota_exhausted")
            "A análise está sem cota no momento. Sua publicação continua pendente e será tentada novamente."
        else "Sua publicação está em análise. Ela ficará disponível após a aprovação."
    }
}

internal fun missingMediaRollout(error: BackendFailure, previouslyEnabled: Boolean): Boolean =
    !previouslyEnabled && error.status == 404 && error.code == "PGRST202"

internal fun usesSupabaseVideoPath(path: String): Boolean =
    PhotoAlbum.fromVideoUrl("https://storage.example/storage/v1/object/public/videos/$path") != null ||
        Regex("[0-9a-f-]{36}/posts/media-v1-[0-9a-f-]{36}/video\\.mp4").matches(path)
