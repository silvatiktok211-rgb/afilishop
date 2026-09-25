package com.afilishop.app.model

import kotlinx.serialization.Serializable

@Serializable
data class PromotionFeedItem(
    @kotlinx.serialization.SerialName("campaign_id") val campaignId: String,
    @kotlinx.serialization.SerialName("video_id") val videoId: String,
    val objective: String,
    @kotlinx.serialization.SerialName("ends_at") val endsAt: String,
)

@Serializable
data class PromotionFeedReply(
    val ok: Boolean = false,
    val items: List<PromotionFeedItem> = emptyList(),
)

@Serializable
data class PromotionCampaign(
    val campaignId: String,
    val videoId: String,
    val objective: String,
    val durationDays: Int,
    val costPoints: Int,
    val status: String,
    val startsAt: String,
    val endsAt: String,
    val impressions: Long = 0,
    val qualifiedViews: Long = 0,
    val profileVisits: Long = 0,
    val productClicks: Long = 0,
    val createdAt: String? = null,
)

@Serializable
data class PromotionOwnerReply(
    val ok: Boolean = false,
    val pointsBalance: Int = 0,
    val firstBoostOfferAvailable: Boolean = false,
    val campaigns: List<PromotionCampaign> = emptyList(),
    val retryable: Boolean = true,
    val message: String? = null,
    val backendReady: Boolean = true,
)

@Serializable
data class PromotionCreateResult(
    val campaignId: String,
    val videoId: String,
    val objective: String,
    val durationDays: Int,
    val costPoints: Int,
    val status: String,
    val startsAt: String,
    val endsAt: String,
    val pointsBalance: Int,
    val replayed: Boolean = false,
)

@Serializable
data class PromotionCreateReply(
    val ok: Boolean = false,
    val campaign: PromotionCreateResult? = null,
    val retryable: Boolean = true,
    val message: String? = null,
)

@Serializable
data class PromotionRewardReply(
    val ok: Boolean = false,
    val credited: Boolean = false,
    val delta: Int = 0,
    val pointsBalance: Int = 0,
    val dailyRemaining: Int = 0,
)

@Serializable
data class PromotionEventReply(
    val ok: Boolean = false,
    val counted: Boolean = false,
)

@Serializable
data class PromotionRequest(
    val action: String,
    val requestId: String? = null,
    val videoId: String? = null,
    val objective: String? = null,
    val durationDays: Int? = null,
    val costPoints: Int? = null,
    val campaignId: String? = null,
    val viewerKey: String? = null,
    val event: String? = null,
)
