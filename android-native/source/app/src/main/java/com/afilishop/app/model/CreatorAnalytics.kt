package com.afilishop.app.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class CreatorVideoQualityAnalytics(
    @SerialName("video_id") val videoId: String,
    val sessions: Long = 0,
    @SerialName("watch_time_ms") val watchTimeMs: Long = 0,
    @SerialName("average_watch_time_ms") val averageWatchTimeMs: Double = 0.0,
    @SerialName("average_completion_rate") val averageCompletionRate: Double = 0.0,
    val completions: Long = 0,
    @SerialName("replay_sessions") val replaySessions: Long = 0,
    @SerialName("replay_count") val replayCount: Long = 0,
    @SerialName("quick_skips") val quickSkips: Long = 0,
)


@Serializable
data class CreatorBusinessAnalytics(
    @SerialName("product_views") val productViews: Long = 0,
    @SerialName("product_clicks") val productClicks: Long = 0,
    @SerialName("product_ctr_pct") val productCtrPct: Double = 0.0,
    @SerialName("video_views") val videoViews: Long = 0,
    @SerialName("lifetime_video_views") val lifetimeVideoViews: Long = 0,
    @SerialName("lifetime_video_likes") val lifetimeVideoLikes: Long = 0,
    @SerialName("product_count") val productCount: Long = 0,
    @SerialName("video_count") val videoCount: Long = 0,
    @SerialName("top_products") val topProducts: List<CreatorTopProductAnalytics> = emptyList(),
    @SerialName("generated_at") val generatedAt: String? = null,
)

@Serializable
data class CreatorTopProductAnalytics(
    val id: String,
    val title: String,
    @SerialName("image_url") val imageUrl: String? = null,
    val views: Long = 0,
    val clicks: Long = 0,
    @SerialName("ctr_pct") val ctrPct: Double = 0.0,
)


@Serializable
data class CreatorAudienceAnalytics(
    @SerialName("profile_visits") val profileVisits: Long = 0,
    @SerialName("unique_profile_visitors") val uniqueProfileVisitors: Long = 0,
    @SerialName("followers_gained") val followersGained: Long = 0,
)
