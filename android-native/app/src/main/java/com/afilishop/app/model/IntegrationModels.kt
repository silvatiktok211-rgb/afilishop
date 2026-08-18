package com.afilishop.app.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class NotificationItem(
    val id: String,
    val title: String,
    val body: String? = null,
    val type: String? = null,
    val link: String? = null,
    @SerialName("is_read") val isRead: Boolean = false,
    @SerialName("created_at") val createdAt: String? = null
)

@Serializable
data class NotificationPreferences(
    @SerialName("push_enabled") val pushEnabled: Boolean = true,
    @SerialName("email_enabled") val emailEnabled: Boolean = true
)

@Serializable
data class Conversation(
    val id: String,
    @SerialName("user_a") val userA: String? = null,
    @SerialName("user_b") val userB: String? = null,
    val status: String? = null,
    @SerialName("last_message_preview") val lastMessagePreview: String? = null,
    @SerialName("last_message_at") val lastMessageAt: String? = null,
    @SerialName("unread_count") val unreadCount: Int? = 0,
    val otherProfile: Profile? = null
)

@Serializable
data class ChatMessage(
    val id: String,
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("sender_id") val senderId: String,
    val content: String? = null,
    @SerialName("media_url") val mediaUrl: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("is_flagged") val isFlagged: Boolean = false
)

@Serializable
data class LiveRoom(
    val id: String,
    val title: String? = null,
    @SerialName("host_id") val hostId: String? = null,
    @SerialName("is_live") val isLive: Boolean = false,
    @SerialName("started_at") val startedAt: String? = null,
    @SerialName("viewer_count") val viewerCount: Int? = 0,
    val host: Profile? = null
)

@Serializable
data class LiveGift(
    val id: String,
    val name: String,
    val emoji: String? = null,
    @SerialName("image_url") val imageUrl: String? = null,
    @SerialName("cost_points") val costPoints: Int = 0,
    @SerialName("is_active") val isActive: Boolean = true
)

@Serializable
data class UserSubscription(
    val tier: Int? = 0,
    val status: String? = null,
    @SerialName("expires_at") val expiresAt: String? = null,
    @SerialName("slots_total") val slotsTotal: Int? = 0,
    @SerialName("slots_used") val slotsUsed: Int? = 0
)

@Serializable
data class PublishVideoRequest(
    @SerialName("video_url") val videoUrl: String,
    val caption: String? = null,
    @SerialName("is_published") val isPublished: Boolean = true
)

@Serializable
data class PushTokenPayload(
    @SerialName("user_id") val userId: String,
    val token: String,
    val platform: String = "android"
)

@Serializable
data class ChatMessageInsert(
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("sender_id") val senderId: String,
    val content: String
)

@Serializable
data class NotificationReadUpdate(@SerialName("is_read") val isRead: Boolean = true)

@Serializable
data class NotificationPreferencesPayload(
    @SerialName("user_id") val userId: String,
    @SerialName("push_enabled") val pushEnabled: Boolean,
    @SerialName("email_enabled") val emailEnabled: Boolean
)

@Serializable
data class PlayBillingActivationRequest(
    val sku: String,
    val purchaseToken: String
)

@Serializable
data class UserRole(
    @SerialName("user_id") val userId: String,
    val role: String
)
