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
    private val siteBaseUrl = BuildConfig.API_BASE_URL.trimEnd('/')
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

        if (isGeneralFeed) {
            val cached = if (configured) {
                publicContentCache.videos(
                    forceRefresh = forceRefresh,
                    fallback = emptyList(),
                ) {
                    fetchVideos(limit = limit)
                }.value
            } else {
                emptyList()
            }

            val source = cached.ifEmpty {
                loadSiteBootstrapVideos(
                    limit = limit,
                    creatorUserId = null,
                    videoId = null,
                )
            }
            return blendPromotedVideos(attachCachedProducts(source), limit)
        }

        val direct = if (configured) {
            fetchVideos(
                limit = limit,
                creatorUserId = creatorUserId,
                videoId = videoId,
            )
        } else {
            emptyList()
        }

        return direct.ifEmpty {
            loadSiteBootstrapVideos(
                limit = limit,
                creatorUserId = creatorUserId,
                videoId = videoId,
            )
        }
    }

    private suspend fun loadSiteBootstrapVideos(
        limit: Int,
        creatorUserId: String?,
        videoId: String?,
    ): List<SocialVideo> {
        if (siteBaseUrl.isBlank()) return emptyList()

        return runCatching {
            val response = client.get("$siteBaseUrl/api/mobile/bootstrap") {
                header("Accept", "application/json")
            }
            if (response.status.value !in 200..299) return@runCatching emptyList()

            val snapshot = response.body<BundledContentSnapshot>()
            publicContentCache.seedRemoteContent(
                products = snapshot.products,
                categories = snapshot.categories,
                banners = snapshot.banners,
                videos = snapshot.videos,
            )

            val profilesById = snapshot.profiles.associateBy(Profile::id)
            val productsById = snapshot.products.associateBy(Product::id)

            snapshot.videos
                .asSequence()
                .filter { videoId.isNullOrBlank() || it.id == videoId }
                .filter { creatorUserId.isNullOrBlank() || it.userId == creatorUserId }
                .map { video ->
                    video.copy(
                        profile = video.profile ?: video.userId?.let(profilesById::get),
                        product = video.product ?: video.productId?.let(productsById::get),
                    )
                }
                .take(limit.coerceIn(1, 100))
                .toList()
        }.getOrElse { emptyList() }
    }

    private suspend fun fetchVideos(
        limit: Int,
        creatorUserId: String? = null,
        videoId: String? = null,
    ): List<SocialVideo> = runCatching {
        val response = client.get("$supabaseUrl/rest/v1/social_videos") {
            header("apikey", anonKey)
            bearerAuth(anonKey)
            // Os campos de som reutilizável só podem entrar aqui depois que
            // video_sounds.sql estiver implantado no Supabase ativo. Pedir
            // colunas inexistentes faz o PostgREST rejeitar todo o feed.
            url.parameters.append(
                "select",
                "id,video_url,thumbnail_url,description,is_active,is_featured,product_id,product_external_url,product_title,product_price,product_image,shares_count,views_count,user_id,likes_count,comments_count,saves_count,created_at",
            )
            url.parameters.append("is_active", "eq.true")
            videoId?.let { url.parameters.append("id", "eq.$it") }
            creatorUserId?.takeIf { it.isNotBlank() }?.let {
                url.parameters.append("user_id", "eq.$it")
            }
            url.parameters.append("order", "created_at.desc")
            url.parameters.append("limit", limit.coerceIn(1, 100).toString())
        }

        if (response.status.value !in 200..299) return@runCatching emptyList()
        val videos = response.body<List<SocialVideo>>()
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
