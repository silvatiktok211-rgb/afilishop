package com.afilishop.app.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

@Serializable
data class Product(
    val id: String,
    val title: String,
    val price: Double? = null,
    val currency: String? = "BRL",
    @SerialName("image_url") val imageUrl: String? = null,
    val images: List<String> = emptyList(),
    @SerialName("old_price") val oldPrice: Double? = null,
    @SerialName("discount_percentage") val discountPercentage: Double? = null,
    @SerialName("free_shipping") val freeShipping: Boolean = false,
    @SerialName("affiliate_url") val affiliateUrl: String? = null,
    @SerialName("original_affiliate_url") val originalAffiliateUrl: String? = null,
    val description: String? = null,
    @SerialName("category_id") val categoryId: String? = null,
    @SerialName("user_id") val userId: String? = null,
    @SerialName("priority_tier") val priorityTier: Int? = 0,
    @SerialName("created_at") val createdAt: String? = null,
    @Transient val sellerProfile: Profile? = null,
)

@Serializable
data class Category(
    val id: String,
    val name: String,
    val slug: String? = null,
    val icon: String? = null
)

@Serializable
data class Banner(
    val id: String,
    @SerialName("media_url") val mediaUrl: String? = null,
    val title: String? = null,
    val subtitle: String? = null,
    @SerialName("link_url") val linkUrl: String? = null,
    val type: String? = null
)

@Serializable
data class Profile(
    val id: String,
    val username: String? = null,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val bio: String? = null,
    @SerialName("verification_type") val verificationType: String? = null,
    @SerialName("is_admin") val isAdmin: Boolean = false,
    @SerialName("followers_count") val followersCount: Int? = 0,
    @SerialName("following_count") val followingCount: Int? = 0
) {
    val isVerified: Boolean
        get() = verificationType?.lowercase() in setOf("verified", "partner", "vip")
}

@Serializable
data class VideoSound(
    val id: String,
    @SerialName("owner_user_id") val ownerUserId: String? = null,
    @SerialName("owner_name_snapshot") val ownerName: String = "Criador AfiliShop",
    @SerialName("owner_avatar_snapshot") val ownerAvatarUrl: String? = null,
    @SerialName("source_video_id") val sourceVideoId: String? = null,
    @SerialName("source_video_url") val sourceVideoUrl: String,
    val title: String,
    @SerialName("uses_count") val usesCount: Int = 0,
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class SocialVideo(
    val id: String,
    @SerialName("user_id") val userId: String? = null,
    @SerialName("video_url") val videoUrl: String,
    @SerialName("cover_url") val coverUrl: String? = null,
    val caption: String? = null,
    @SerialName("product_id") val productId: String? = null,
    @SerialName("sound_id") val soundId: String? = null,
    @SerialName("sound_title") val soundTitle: String? = null,
    @SerialName("sound_owner_name") val soundOwnerName: String? = null,
    @SerialName("sound_uses_count") val soundUsesCount: Int? = 0,
    @SerialName("sound_source_video_url") val soundSourceVideoUrl: String? = null,
    @SerialName("views_count") val viewsCount: Int = 0,
    @SerialName("shares_count") val sharesCount: Int = 0,
    @SerialName("likes_count") val likesCount: Int? = 0,
    @SerialName("comments_count") val commentsCount: Int? = 0,
    @SerialName("saves_count") val savesCount: Int? = 0,
    @SerialName("is_liked") val isLiked: Boolean? = false,
    @SerialName("is_saved") val isSaved: Boolean? = false,
    @SerialName("comments_enabled") val commentsEnabled: Boolean? = true,
    @SerialName("created_at") val createdAt: String? = null,
    @Transient val profile: Profile? = null,
    @Transient val product: Product? = null,
)

@Serializable
data class VideoComment(
    val id: String,
    @SerialName("video_id") val videoId: String,
    @SerialName("user_id") val userId: String,
    val content: String,
    @SerialName("created_at") val createdAt: String? = null,
    @Transient val profile: Profile? = null,
)

@Serializable
data class PointsBalance(
    val balance: Int = 0,
)

@Serializable
data class Subscription(
    val id: String? = null,
    val status: String? = null,
    @SerialName("slots_total") val slotsTotal: Int = 0,
    @SerialName("slots_used") val slotsUsed: Int = 0,
    @SerialName("current_period_end") val currentPeriodEnd: String? = null,
)
