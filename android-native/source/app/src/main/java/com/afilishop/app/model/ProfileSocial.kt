package com.afilishop.app.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ProfileSocialState(
    @SerialName("likes_count") val likesCount: Long = 0,
    @SerialName("liked_by_me") val likedByMe: Boolean = false,
    @SerialName("history_enabled") val historyEnabled: Boolean = false,
    @SerialName("can_like") val canLike: Boolean = false,
)

@Serializable
data class ProfileVisitor(
    @SerialName("user_id") val userId: String,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("last_visited_at") val lastVisitedAt: String,
)
