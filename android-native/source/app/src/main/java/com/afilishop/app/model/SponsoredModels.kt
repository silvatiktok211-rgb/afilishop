package com.afilishop.app.model

import kotlinx.serialization.Serializable

@Serializable
data class SponsoredPlan(
    val id: String,
    val code: String,
    val name: String,
    val durationMinutes: Int,
    val priceBrl: Double,
    val googlePlaySku: String,
    val badge: String? = null,
    val isActive: Boolean = true,
    val sortOrder: Int = 0,
)

@Serializable
data class SponsoredSettings(
    val maxActive: Int = 5,
    val rotationSeconds: Int = 8,
)

@Serializable
data class SponsoredProduct(
    val id: String,
    val source: String,
    val title: String,
    val price: Double? = null,
    val imageUrl: String? = null,
    val affiliateUrl: String? = null,
    val originalAffiliateUrl: String? = null,
    val discountPercentage: Double? = null,
    val sellerName: String? = null,
    val sellerAvatarUrl: String? = null,
)

@Serializable
data class SponsoredCampaign(
    val id: String,
    val advertiserId: String,
    val productSource: String,
    val productId: String,
    val planCode: String,
    val planName: String,
    val durationMinutes: Int,
    val amountBrl: Double,
    val status: String,
    val scheduledAt: String,
    val startsAt: String? = null,
    val endsAt: String? = null,
    val paymentStatus: String = "pending",
    val paymentProvider: String? = null,
    val paymentReference: String? = null,
    val impressions: Long = 0,
    val clicks: Long = 0,
    val createdAt: String? = null,
    val updatedAt: String? = null,
    val product: SponsoredProduct? = null,
)

@Serializable
data class SponsoredAvailability(
    val available: Boolean = true,
    val nextAvailableAt: String? = null,
)

@Serializable
data class SponsoredResponse(
    val ok: Boolean = false,
    val error: String? = null,
    val message: String? = null,
    val plans: List<SponsoredPlan> = emptyList(),
    val settings: SponsoredSettings = SponsoredSettings(),
    val campaigns: List<SponsoredCampaign> = emptyList(),
    val products: List<SponsoredProduct> = emptyList(),
    val availability: SponsoredAvailability? = null,
    val checkoutCampaign: SponsoredCampaign? = null,
    val paymentRequired: Boolean = false,
    val paymentProvider: String? = null,
    val paymentProductId: String? = null,
)

@Serializable
data class SponsoredRequest(
    val action: String,
    val productSource: String? = null,
    val productId: String? = null,
    val planCode: String? = null,
    val scheduledAt: String? = null,
    val idempotencyKey: String? = null,
    val campaignId: String? = null,
    val purchaseToken: String? = null,
    val purchaseProductId: String? = null,
    val eventType: String? = null,
    val sessionKey: String? = null,
    val adminAction: String? = null,
    val status: String? = null,
    val maxActive: Int? = null,
    val rotationSeconds: Int? = null,
    val priceBrl: Double? = null,
    val durationMinutes: Int? = null,
    val extendMinutes: Int? = null,
    val reason: String? = null,
)
