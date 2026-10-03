package com.afilishop.app.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SocialLikeState(
    val id: String,
    val liked: Boolean = false,
    @SerialName("likes_count") val likesCount: Int = 0,
)

@Serializable
data class SocialUser(
    val id: String,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val bio: String? = null,
    @SerialName("verification_type") val verificationType: String? = null,
    val following: Boolean = false,
    val mutual: Boolean = false,
)

@Serializable
data class AdminHistoryEntry(
    val id: String,
    val kind: String,
    val detail: String,
    @SerialName("created_at") val createdAt: String? = null,
)
