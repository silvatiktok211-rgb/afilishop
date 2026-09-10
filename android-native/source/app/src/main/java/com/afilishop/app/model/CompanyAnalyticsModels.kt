package com.afilishop.app.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class CompanyTopProduct(
    val id: String,
    val title: String,
    @SerialName("image_url") val imageUrl: String? = null,
    val views: Long,
    val clicks: Long,
    @SerialName("ctr_pct") val ctrPercent: Double,
)

@Serializable
data class CompanyAnalytics(
    @SerialName("product_views") val productViews: Long,
    @SerialName("product_clicks") val productClicks: Long,
    @SerialName("product_ctr_pct") val productCtrPercent: Double,
    @SerialName("video_views") val videoViews: Long,
    @SerialName("lifetime_video_views") val lifetimeVideoViews: Long,
    @SerialName("lifetime_video_likes") val lifetimeVideoLikes: Long,
    @SerialName("product_count") val productCount: Long,
    @SerialName("video_count") val videoCount: Long,
    @SerialName("top_products") val topProducts: List<CompanyTopProduct>,
    @SerialName("generated_at") val generatedAt: String? = null,
)


data class ProfessionalOverview(
    val ownerId: String,
    val videos: List<SocialVideo>,
    val products: List<Product>,
    val profile: Profile?,
    val store: Store?,
)
