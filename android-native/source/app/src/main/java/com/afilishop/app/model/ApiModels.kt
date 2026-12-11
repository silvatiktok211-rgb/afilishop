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
    val brand: String? = null,
    @SerialName("commission_rate") val commissionRate: Double? = null,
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
    val icon: String? = null,
)

@Serializable
data class Banner(
    val id: String,
    @SerialName("media_url") val mediaUrl: String? = null,
    val title: String? = null,
    val subtitle: String? = null,
    @SerialName("link_url") val linkUrl: String? = null,
    val type: String? = null,
) {
    fun isVideo(): Boolean {
        val mediaType = type.orEmpty().trim().lowercase(java.util.Locale.ROOT)
        val path = mediaUrl.orEmpty().substringBefore('?').substringBefore('#')
            .lowercase(java.util.Locale.ROOT)
        return mediaType == "video" || mediaType.startsWith("video/") ||
            listOf(".mp4", ".webm", ".m3u8").any(path::endsWith)
    }

    fun resolvedMediaUrl(siteBaseUrl: String): String? = resolveBannerUrl(mediaUrl, siteBaseUrl)
    fun resolvedLinkUrl(siteBaseUrl: String): String? = resolveBannerUrl(linkUrl, siteBaseUrl)
}

private fun resolveBannerUrl(value: String?, siteBaseUrl: String): String? = runCatching {
    val reference = value?.trim()?.takeIf(String::isNotEmpty) ?: return null
    val uri = java.net.URI(siteBaseUrl.trimEnd('/') + "/").resolve(reference)
    uri.takeIf { it.scheme?.lowercase(java.util.Locale.ROOT) in setOf("https", "http") && !it.host.isNullOrBlank() }?.toString()
}.getOrNull()

/** Only banners from the live bootstrap may replace the persisted Home banners. */
@Serializable
data class HomeBannerBootstrap(
    val banners: List<Banner>? = null,
    val warnings: List<String> = emptyList(),
) {
    fun requireBanners(): List<Banner> {
        check(warnings.none { it == "banners" || it == "bootstrap" }) {
            "O site não conseguiu atualizar os banners."
        }
        // An explicit empty list means that the administrator removed/disabled all banners.
        // A missing field or a warning is a failed refresh, never an instruction to clear them.
        return checkNotNull(banners) { "A resposta do site não contém a lista de banners." }
    }
}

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
    @SerialName("following_count") val followingCount: Int? = 0,
    @SerialName("cover_url") val coverUrl: String? = null,
    @SerialName("cover_audio_enabled") val coverAudioEnabled: Boolean = false,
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
    @SerialName("thumbnail_url") val thumbnailUrl: String? = null,
    @SerialName("cover_url") val coverUrl: String? = null,
    @SerialName("description") val caption: String? = null,
    @SerialName("category_id") val categoryId: String? = null,
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("is_featured") val isFeatured: Boolean = false,
    @SerialName("product_id") val productId: String? = null,
    @SerialName("product_external_url") val productExternalUrl: String? = null,
    @SerialName("product_title") val productTitle: String? = null,
    @SerialName("product_price") val productPrice: Double? = null,
    @SerialName("product_image") val productImage: String? = null,
    @SerialName("sound_id") val soundId: String? = null,
    @SerialName("sound_title") val soundTitle: String? = null,
    @SerialName("sound_owner_name") val soundOwnerName: String? = null,
    @SerialName("sound_uses_count") val soundUsesCount: Int? = 0,
    @SerialName("sound_source_video_url") val soundSourceVideoUrl: String? = null,
    @SerialName("views_count") val viewsCount: Long = 0,
    @SerialName("shares_count") val sharesCount: Int = 0,
    @SerialName("likes_count") val likesCount: Int? = 0,
    @SerialName("comments_count") val commentsCount: Int? = 0,
    @SerialName("saves_count") val savesCount: Int? = 0,
    @SerialName("is_liked") val isLiked: Boolean? = false,
    @SerialName("is_saved") val isSaved: Boolean? = false,
    @SerialName("comments_enabled") val commentsEnabled: Boolean? = true,
    @SerialName("created_at") val createdAt: String? = null,
    val profile: Profile? = null,
    val product: Product? = null,
    @Transient val sound: VideoSound? = null,
    @Transient val promotionCampaignId: String? = null,
    @Transient val promotionObjective: String? = null,
    // Optional thematic metadata; never use it as a safety verdict.
    @SerialName("ai_topics") val aiTopics: List<String> = emptyList(),
    // Viewer-scoped, short-lived organic ranking hints; never persist in public cache.
    @Transient val viralScore: Double = 0.0,
    @Transient val viralStage: Int = 0,
    @Transient val viralUntilMs: Long = 0L,
    // Current server advisory snapshot; null means not verified, not "safe".
    @Transient val viewerWarningCodes: Set<String>? = null,
)

@Serializable
data class AuthSession(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String? = null,
    @SerialName("expires_in") val expiresIn: Long? = null,
    val user: AuthUser? = null,
)

@Serializable
data class AuthUser(
    val id: String,
    val email: String? = null,
)

@Serializable
data class SignInRequest(
    val email: String,
    val password: String,
)

@Serializable
data class SignUpRequest(
    val email: String,
    val password: String,
    val data: Map<String, String> = emptyMap(),
)

@Serializable
data class HomePayload(
    val products: List<Product> = emptyList(),
    val categories: List<Category> = emptyList(),
    val banners: List<Banner> = emptyList(),
    val premiumProducts: List<Product> = emptyList(),
    val presentation: SitePresentation = SitePresentation(),
)

/** Conteúdo visual publicado no painel do site e consumido pelo app nativo. */
@Serializable
data class SitePresentation(
    val brandName: String = "AfiliShop",
    val logoUrl: String? = null,
    val appIconUrl: String? = null,
    val loginBackgroundUrl: String? = null,
    val loginTitle: String? = null,
    val loginSubtitle: String? = null,
    val whatsappEnabled: Boolean = false,
    val whatsappNumber: String? = null,
    val whatsappMessage: String = "Olá! Vim pelo aplicativo AfiliShop.",
    val systemAlertEnabled: Boolean = false,
    val systemAlertTitle: String? = null,
    val systemAlertMessage: String? = null,
    val welcomeTitle: String? = null,
    val welcomeSubtitle: String? = null,
    val premiumExtraSlotPriceBrl: Double = 4.90,
    val vipExtraSearchPriceBrl: Double = 3.00,
    val commercialMonthlyPriceBrl: Double = 19.90,
    val commercialBaseSlots: Int = 3,
    val commercialExtraSlotPriceBrl: Double = 4.90,
    val commercialQualifiedViewPriceBrl: Double = 0.02,
    val commercialMinCampaignBudgetBrl: Double = 10.00,
)

data class ProductBoost(
    val productId: String,
    val weight: Int = 0,
)

/** Linha da vitrine Premium (`ml_products`) convertida para o modelo comum da loja. */
@Serializable
data class PremiumProductRow(
    val id: String,
    @SerialName("ml_item_id") val mlItemId: String? = null,
    @SerialName("affiliate_link") val affiliateLink: String? = null,
    @SerialName("original_affiliate_url") val originalAffiliateUrl: String? = null,
    val title: String,
    @SerialName("current_price") val currentPrice: Double? = null,
    @SerialName("original_price") val originalPrice: Double? = null,
    @SerialName("discount_percentage") val discountPercentage: Double? = null,
    val thumbnail: String? = null,
    val images: List<String> = emptyList(),
    @SerialName("user_id") val userId: String? = null,
    val availability: Boolean = true,
) {
    fun toProduct(): Product = Product(
        id = id,
        title = title,
        price = currentPrice,
        currency = "BRL",
        imageUrl = thumbnail ?: images.firstOrNull(),
        images = images,
        oldPrice = originalPrice,
        discountPercentage = discountPercentage,
        affiliateUrl = affiliateLink,
        originalAffiliateUrl = originalAffiliateUrl,
        userId = userId,
        priorityTier = 3,
    )
}
