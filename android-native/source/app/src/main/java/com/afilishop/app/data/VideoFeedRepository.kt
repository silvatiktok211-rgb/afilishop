package com.afilishop.app.data

import android.content.Context
import com.afilishop.app.BuildConfig
import com.afilishop.app.data.cache.PublicContentCache
import com.afilishop.app.model.Product
import com.afilishop.app.model.Profile
import com.afilishop.app.model.SocialVideo
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

class VideoFeedRepository(context: Context) {
    private val publicContentCache = PublicContentCache(context.applicationContext)
    private val supabaseUrl = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val anonKey = BuildConfig.SUPABASE_ANON_KEY
    private val promotionRepository = VideoPromotionRepository(context.applicationContext)
    private val configured = supabaseUrl.isNotBlank() && anonKey.isNotBlank()

    private val client = HttpClient(OkHttp) {
        engine {
            config {
                dns(AfiliShopDns)
            }
        }
        install(HttpTimeout) {
            requestTimeoutMillis = 15_000
            connectTimeoutMillis = 10_000
            socketTimeoutMillis = 15_000
        }
        install(ContentNegotiation) {
            json(
                Json {
                    ignoreUnknownKeys = true
                    isLenient = true
                    explicitNulls = false
                },
            )
        }
        expectSuccess = false
    }

    suspend fun loadVideoById(videoId: String, creatorUserId: String? = null): SocialVideo? =
        if (videoId.isBlank()) null else loadVideos(1, creatorUserId, videoId).firstOrNull()

    suspend fun loadVideos(
        limit: Int = 40,
        creatorUserId: String? = null,
        videoId: String? = null,
        forceRefresh: Boolean = false,
    ): List<SocialVideo> {
        val isGeneralFeed = creatorUserId.isNullOrBlank() && videoId.isNullOrBlank()

        val source = if (isGeneralFeed) {
            if (configured) {
                publicContentCache.videos(
                    forceRefresh = forceRefresh,
                    fallback = emptyList(),
                ) {
                    fetchVideos(limit = limit)
                }.value
            } else {
                emptyList()
            }
        } else if (configured) {
            fetchVideos(
                limit = limit,
                creatorUserId = creatorUserId,
                videoId = videoId,
            )
        } else {
            emptyList()
        }

        return blendPromotedVideos(attachCachedProducts(source), limit)
    }

    private suspend fun fetchVideos(
        limit: Int,
        creatorUserId: String? = null,
        videoId: String? = null,
    ): List<SocialVideo> = runCatching {
        suspend fun request(select: String): List<SocialVideo>? {
            val response = client.get("$supabaseUrl/rest/v1/social_videos") {
                header("apikey", anonKey)
                bearerAuth(anonKey)
                url.parameters.append("select", select)
                url.parameters.append("is_active", "eq.true")
                videoId?.let { url.parameters.append("id", "eq.$it") }
                creatorUserId?.takeIf { it.isNotBlank() }?.let {
                    url.parameters.append("user_id", "eq.$it")
                }
                url.parameters.append("order", "created_at.desc")
                url.parameters.append("limit", limit.coerceIn(1, 100).toString())
            }
            if (response.status.value !in 200..299) return null
            return response.body<List<SocialVideo>>()
        }

        // Tenta primeiro o schema completo atual. Se o banco reativado ainda
        // estiver sem alguma migration recente (ex.: shares_count/saves_count),
        // repete com o conjunto de colunas que existe desde a criação do feed.
        // Assim uma coluna opcional ausente não transforma todos os vídeos em
        // uma lista vazia.
        val videos = request(
            "id,video_url,thumbnail_url,description,category_id,is_active,is_featured,product_id,product_external_url,product_title,product_price,product_image,shares_count,views_count,user_id,likes_count,comments_count,saves_count,created_at",
        ) ?: request(
            "id,video_url,thumbnail_url,description,is_active,is_featured,product_id,product_external_url,product_title,product_price,product_image,views_count,user_id,likes_count,comments_count,created_at",
        ).orEmpty()

        attachProducts(attachProfiles(videos))
    }.getOrElse { emptyList() }

    private suspend fun blendPromotedVideos(
        organic: List<SocialVideo>,
        requestedLimit: Int,
    ): List<SocialVideo> {
        val reply = runCatching { promotionRepository.feed() }
            .getOrElse { com.afilishop.app.model.PromotionFeedReply() }

        if (!reply.ok || reply.items.isEmpty()) return organic

        val existing = organic.associateBy { it.id }
        val sponsored = reply.items
            .take(4)
            .mapNotNull { item ->
                val base = existing[item.videoId]
                    ?: runCatching { fetchVideos(1, videoId = item.videoId).firstOrNull() }.getOrNull()
                base?.copy(
                    isFeatured = true,
                    promotionCampaignId = item.campaignId,
                    promotionObjective = item.objective,
                )
            }
            .distinctBy { it.id }

        if (sponsored.isEmpty()) return organic

        val sponsoredIds = sponsored.mapTo(mutableSetOf()) { it.id }
        val normal = organic.filterNot { it.id in sponsoredIds }
        val result = mutableListOf<SocialVideo>()
        var sponsoredIndex = 0

        normal.forEachIndexed { index, video ->
            result += video
            val shouldInsert = index == 1 || ((index + 1) > 2 && (index + 1) % 6 == 0)
            if (shouldInsert && sponsoredIndex < sponsored.size) {
                result += sponsored[sponsoredIndex++]
            }
        }
        while (sponsoredIndex < sponsored.size && result.size < requestedLimit) {
            result += sponsored[sponsoredIndex++]
        }
        return result.take(requestedLimit.coerceIn(1, 100))
    }

    private suspend fun attachCachedProducts(videos: List<SocialVideo>): List<SocialVideo> {
        if (videos.isEmpty()) return videos
        val cachedProducts = publicContentCache.readProducts()
        if (!cachedProducts.hasStoredValue || cachedProducts.value.isEmpty()) return videos
        val byId = cachedProducts.value.associateBy(Product::id)
        return videos.map { video ->
            if (video.product != null) video
            else video.copy(product = video.productId?.let(byId::get))
        }
    }

    private suspend fun attachProfiles(videos: List<SocialVideo>): List<SocialVideo> {
        val ids = videos.mapNotNull { it.userId }.distinct()
        if (ids.isEmpty()) return videos

        val profiles = runCatching {
            val response = client.get("$supabaseUrl/rest/v1/profiles_public") {
                header("apikey", anonKey)
                bearerAuth(anonKey)
                url.parameters.append(
                    "select",
                    "id,display_name,avatar_url,bio,verification_type,is_admin,followers_count,following_count",
                )
                url.parameters.append("id", "in.(${ids.joinToString(",")})")
            }
            if (response.status.value !in 200..299) emptyList() else response.body<List<Profile>>()
        }.getOrElse { emptyList() }

        if (profiles.isEmpty()) return videos
        val byId = profiles.associateBy { it.id }
        return videos.map { video ->
            video.copy(profile = video.userId?.let(byId::get))
        }
    }

    private suspend fun attachProducts(videos: List<SocialVideo>): List<SocialVideo> {
        val ids = videos.mapNotNull { it.productId }.distinct()
        if (ids.isEmpty()) return videos

        val products = runCatching {
            val response = client.get("$supabaseUrl/rest/v1/products") {
                header("apikey", anonKey)
                bearerAuth(anonKey)
                url.parameters.append(
                    "select",
                    "id,title,price,currency,image_url,old_price,discount_percentage,affiliate_url,original_affiliate_url",
                )
                url.parameters.append("id", "in.(${ids.joinToString(",")})")
            }
            if (response.status.value !in 200..299) emptyList() else response.body<List<Product>>()
        }.getOrElse { emptyList() }

        if (products.isEmpty()) return videos
        val byId = products.associateBy(Product::id)
        return videos.map { video -> video.copy(product = video.productId?.let(byId::get)) }
    }

    fun close() {
        promotionRepository.close()
        client.close()
    }
}
