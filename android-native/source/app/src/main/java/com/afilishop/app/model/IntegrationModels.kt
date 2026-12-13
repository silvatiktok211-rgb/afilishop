package com.afilishop.app.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class NotificationItem(
    val id: String,
    @SerialName("user_id") val userId: String? = null,
    val title: String,
    val body: String? = null,
    val type: String = "admin",
    val link: String? = null,
    @SerialName("product_id") val productId: String? = null,
    @SerialName("read_at") val readAt: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("is_system_protected") val isSystemProtected: Boolean = false,
    @SerialName("actor_id") val actorId: String? = null,
    val count: Int? = 1,
) {
    val isRead: Boolean get() = !readAt.isNullOrBlank()
    val isBroadcast: Boolean get() = userId.isNullOrBlank()
}

@Serializable
data class NotificationPreferences(
    @SerialName("allow_promo") val allowPromo: Boolean? = true,
    @SerialName("allow_price_alerts") val allowPriceAlerts: Boolean? = true,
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
    @SerialName("ended_at") val endedAt: String? = null,
    val channel: String? = null,
    @SerialName("cover_url") val coverUrl: String? = null,
    @SerialName("viewers_count") val viewerCount: Int? = 0,
    @SerialName("peak_viewers") val peakViewers: Int? = 0,
    @SerialName("total_likes") val totalLikes: Long = 0,
    val host: Profile? = null
)

@Serializable
data class LiveGift(
    val id: String,
    val name: String,
    val emoji: String? = null,
    @SerialName("image_url") val imageUrl: String? = null,
    @SerialName("video_url") val videoUrl: String? = null,
    @SerialName("cost_points") val costPoints: Int = 0,
    @SerialName("is_active") val isActive: Boolean = true,
    val benefits: List<String> = emptyList(),
)

@Serializable
data class UserSubscription(
    val tier: Int? = 0,
    val status: String? = null,
    @SerialName("plan_id") val planId: String? = null,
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
    val platform: String = "android",
    @SerialName("user_agent") val userAgent: String = "AfiliShop Android",
    @SerialName("updated_at") val updatedAt: String? = null,
)

@Serializable
data class ChatMessageInsert(
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("sender_id") val senderId: String,
    val content: String
)

@Serializable
data class NotificationReadUpdate(@SerialName("read_at") val readAt: String)

@Serializable
data class NotificationUserState(
    @SerialName("notification_id") val notificationId: String,
    @SerialName("read_at") val readAt: String? = null,
    @SerialName("dismissed_at") val dismissedAt: String? = null,
)

@Serializable
data class NotificationUserStatePayload(
    @SerialName("notification_id") val notificationId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("read_at") val readAt: String? = null,
    @SerialName("dismissed_at") val dismissedAt: String? = null,
)

@Serializable
data class NotificationPreferencesPayload(
    @SerialName("user_id") val userId: String,
    @SerialName("allow_promo") val allowPromo: Boolean,
    @SerialName("allow_price_alerts") val allowPriceAlerts: Boolean,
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

@Serializable
data class RefreshTokenRequest(@SerialName("refresh_token") val refreshToken: String)

@Serializable
data class AuthUserUpdateRequest(
    val data: Map<String, String> = emptyMap(),
    val password: String? = null
)

@Serializable
data class ProfileUpdatePayload(
    @SerialName("display_name") val displayName: String? = null,
    val bio: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val phone: String? = null,
    @SerialName("welcome_type") val welcomeType: String? = null,
    @SerialName("welcome_video_url") val welcomeVideoUrl: String? = null,
)

@Serializable
data class FavoriteRow(@SerialName("product_id") val productId: String)

@Serializable
data class PointBalance(
    val balance: Int = 0,
    @SerialName("updated_at") val updatedAt: String? = null
)

@Serializable
data class PointTransaction(
    val id: String,
    val delta: Int,
    val reason: String,
    @SerialName("ref_id") val refId: String? = null,
    @SerialName("created_at") val createdAt: String? = null
)

@Serializable
data class Store(
    val id: String,
    val name: String,
    val slug: String,
    val description: String? = null,
    @SerialName("logo_url") val logoUrl: String? = null,
    @SerialName("banner_url") val bannerUrl: String? = null,
    @SerialName("owner_id") val ownerId: String? = null,
    @SerialName("is_verified") val isVerified: Boolean = false,
    @SerialName("rating_avg") val ratingAvg: Double = 0.0,
    @SerialName("rating_count") val ratingCount: Int = 0
)

@Serializable
data class ProductOffer(
    val id: String,
    val store: String? = null,
    val url: String,
    val price: Double? = null,
    val currency: String? = "BRL"
)

@Serializable
data class PricePoint(val price: Double, @SerialName("recorded_at") val recordedAt: String? = null)

@Serializable
data class ProductComment(
    val id: String,
    @SerialName("product_id") val productId: String,
    @SerialName("user_id") val userId: String,
    val content: String,
    @SerialName("parent_id") val parentId: String? = null,
    @SerialName("likes_count") val likesCount: Int = 0,
    @SerialName("is_promoted") val isPromoted: Boolean = false,
    @SerialName("created_at") val createdAt: String? = null,
    val profile: Profile? = null
)

@Serializable
data class VideoComment(
    val id: String,
    @SerialName("video_id") val videoId: String,
    @SerialName("user_id") val userId: String,
    val content: String,
    @SerialName("likes_count") val likesCount: Int = 0,
    @SerialName("edited_at") val editedAt: String? = null,
    val liked: Boolean = false,
    @SerialName("parent_id") val parentId: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    val profile: Profile? = null,
    val disliked: Boolean = false,
    val pinned: Boolean = false,
    @SerialName("creator_hearted") val creatorHearted: Boolean = false,
    val extrasAvailable: Boolean = false,
)

@Serializable
data class VideoCommentExtras(
    val id: String,
    val disliked: Boolean = false,
    val pinned: Boolean = false,
    @SerialName("creator_hearted") val creatorHearted: Boolean = false,
)

@Serializable
data class VideoCommentVote(
    val id: String,
    val liked: Boolean,
    val disliked: Boolean,
    @SerialName("likes_count") val likesCount: Int,
)

@Serializable
data class RankingEntry(
    @SerialName("user_id") val userId: String,
    val points: Int = 0,
    val rank: Int = 0,
    val profile: Profile? = null
)

@Serializable
data class SubscriptionPlan(
    val id: String,
    val code: String,
    val name: String,
    @SerialName("price_brl") val priceBrl: Double = 0.0,
    val slots: Int = 0,
    val tier: Int = 0,
    @SerialName("duration_days") val durationDays: Int? = null,
    @SerialName("is_active") val isActive: Boolean = true,
    val benefits: List<String> = emptyList(),
)

@Serializable
data class PlanFeature(
    val key: String,
    val name: String,
    @SerialName("min_tier") val minTier: Int = 0,
    @SerialName("limit_value") val limitValue: Int? = null,
    @SerialName("limit_period") val limitPeriod: String? = null,
    @SerialName("sort_order") val sortOrder: Int = 0,
    @SerialName("is_active") val isActive: Boolean = true,
)

@Serializable
data class FavoriteTogglePayload(
    @SerialName("user_id") val userId: String,
    @SerialName("product_id") val productId: String
)

@Serializable
data class ProductCommentInsert(
    @SerialName("product_id") val productId: String,
    @SerialName("user_id") val userId: String,
    val content: String,
    @SerialName("parent_id") val parentId: String? = null
)

@Serializable
data class VideoCommentInsert(
    @SerialName("video_id") val videoId: String,
    @SerialName("user_id") val userId: String,
    val content: String,
    @SerialName("parent_id") val parentId: String? = null
)

@Serializable
data class SocialVideoInsert(
    @SerialName("user_id") val userId: String,
    @SerialName("video_url") val videoUrl: String,
    val description: String? = null,
    @SerialName("category_id") val categoryId: String? = null,
    @SerialName("made_for_kids") val madeForKids: Boolean? = null,
    @SerialName("product_id") val productId: String? = null,
    @SerialName("product_external_url") val productExternalUrl: String? = null,
    @SerialName("product_title") val productTitle: String? = null,
    @SerialName("product_price") val productPrice: Double? = null,
    @SerialName("product_image") val productImage: String? = null,
    @SerialName("thumbnail_url") val thumbnailUrl: String? = null,
    @SerialName("is_active") val isActive: Boolean = true
)

@Serializable
data class VideoLikeRow(@SerialName("video_id") val videoId: String)

@Serializable
data class VideoCountsRow(
    val id: String,
    @SerialName("likes_count") val likesCount: Int? = 0,
    @SerialName("comments_count") val commentsCount: Int? = 0,
    @SerialName("saves_count") val savesCount: Int? = 0,
    @SerialName("shares_count") val sharesCount: Int? = 0,
    @SerialName("views_count") val viewsCount: Long? = 0,
)

@Serializable
data class LiveActionResponse(
    val ok: Boolean = false,
    val error: String? = null,
    val live: LiveRoom? = null,
    @SerialName("appId") val appId: String? = null,
    val token: String? = null,
    val uid: Int? = null,
    val channel: String? = null,
    val sendId: String? = null,
    val replayed: Boolean = false,
)

@Serializable
data class LiveActionRequest(
    val action: String,
    @SerialName("liveId") val liveId: String? = null,
    val title: String? = null,
    val coverUrl: String? = null,
    @SerialName("giftId") val giftId: String? = null,
    val quantity: Int? = null
)

@Serializable
data class AdminStats(
    val products: Int = 0,
    val videos: Int = 0,
    val users: Int = 0,
    val unreadNotifications: Int = 0,
    val activeLives: Int = 0
)

@Serializable
data class AdminUser(
    val id: String,
    @SerialName("is_banned") val isBanned: Boolean = false,
    @SerialName("posting_paused") val postingPaused: Boolean = false,
    val status: String? = null,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("created_at") val createdAt: String? = null
)

@Serializable
data class AdminBanner(
    val id: String,
    val type: String = "image",
    val title: String? = null,
    val subtitle: String? = null,
    @SerialName("media_url") val mediaUrl: String? = null,
    @SerialName("link_url") val linkUrl: String? = null,
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("sort_order") val sortOrder: Int = 0
)

@Serializable
data class AdminMonetizationSetting(
    val key: String,
    val label: String,
    val description: String? = null,
    val value: Double = 0.0,
    val valueType: String = "currency",
)

@Serializable
data class CommercialAccountDocument(
    val id: String,
    @SerialName("user_id") val userId: String,
    val kind: String,
    @SerialName("storage_path") val storagePath: String,
    @SerialName("file_name") val fileName: String,
    @SerialName("content_type") val contentType: String,
    @SerialName("size_bytes") val sizeBytes: Long = 0L,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
)

@Serializable
data class CommercialAccountApplication(
    @SerialName("user_id") val userId: String,
    @SerialName("account_type") val accountType: String = "Empresa / Loja",
    @SerialName("company_name") val companyName: String,
    val cnpj: String? = null,
    val website: String? = null,
    val segment: String? = null,
    val status: String = "pending",
    @SerialName("billing_status") val billingStatus: String = "inactive",
    @SerialName("billing_expires_at") val billingExpiresAt: String? = null,
    @SerialName("billing_provider") val billingProvider: String? = null,
    @SerialName("review_note") val reviewNote: String? = null,
    @SerialName("approved_at") val approvedAt: String? = null,
    @SerialName("approved_by") val approvedBy: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
)

@Serializable
data class AdminResponse(
    val ok: Boolean = false,
    val error: String? = null,
    val stats: AdminStats? = null,
    val users: List<AdminUser> = emptyList(),
    val banners: List<AdminBanner> = emptyList(),
    val plans: List<SubscriptionPlan> = emptyList(),
    val monetization: List<AdminMonetizationSetting> = emptyList(),
    val commercialAccounts: List<CommercialAccountApplication> = emptyList(),
    val commercialDocuments: List<CommercialAccountDocument> = emptyList(),
    val moderationVideos: List<SocialVideo> = emptyList(),
)

@Serializable
data class AdminActionRequest(
    val action: String,
    val id: String? = null,
    val userId: String? = null,
    val role: String? = null,
    val type: String? = null,
    val title: String? = null,
    val subtitle: String? = null,
    val mediaUrl: String? = null,
    val linkUrl: String? = null,
    val isActive: Boolean? = null,
    val sortOrder: Int? = null,
    val priceBrl: Double? = null,
    val slots: Int? = null,
    val durationDays: Int? = null,
    val key: String? = null,
    val numericValue: Double? = null,
    val reviewNote: String? = null,
)

@Serializable
data class FollowRow(
    @SerialName("follower_id") val followerId: String,
    @SerialName("following_id") val followingId: String
)

@Serializable
data class FollowPayload(
    @SerialName("follower_id") val followerId: String,
    @SerialName("following_id") val followingId: String
)
