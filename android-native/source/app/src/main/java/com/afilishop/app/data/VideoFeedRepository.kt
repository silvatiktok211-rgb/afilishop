package com.afilishop.app.data

import android.content.Context
import com.afilishop.app.BuildConfig
import com.afilishop.app.data.cache.PublicContentCache
import com.afilishop.app.model.Product
import com.afilishop.app.model.Profile
import com.afilishop.app.model.SocialVideo
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement

class VideoFeedRepository(context: Context) {
    private val publicContentCache = PublicContentCache(context.applicationContext)
    private val supabaseUrl = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val anonKey = BuildConfig.SUPABASE_ANON_KEY
    private val promotionRepository = VideoPromotionRepository(context.applicationContext)
    private val configured = supabaseUrl.isNotBlank() && anonKey.isNotBlank()

    private val wireJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
        coerceInputValues = true
    }

    private val client = HttpClient(Android) {
        install(HttpTimeout) {
            requestTimeoutMillis = 15_000
            connectTimeoutMillis = 10_000
            socketTimeoutMillis = 15_000
        }
        install(ContentNegotiation) {
            json(wireJson)
        }
        expectSuccess = false
    }

    private inline fun <reified T> decodeElements(
        element: JsonElement?,
        source: String,
    ): List<T> {
        val rows = element as? JsonArray ?: return emptyList()
        val decoded = rows.mapNotNull { row ->
            runCatching { wireJson.decodeFromJsonElement<T>(row) }.getOrNull()
        }
        if (rows.isNotEmpty() && decoded.isEmpty()) {
            error("$source retornou dados incompatíveis com o aplicativo.")
        }
        return decoded
    }

    private inline fun <reified T> decodeRows(raw: String, source: String): List<T> {
        val rows = runCatching { wireJson.parseToJsonElement(raw) as? JsonArray }
            .getOrNull() ?: error("$source retornou JSON inválido.")
        return decodeElements(rows, source)
    }

    private suspend fun fetchSiteVideos(
        limit: Int,
        creatorUserId: String? = null,
        videoId: String? = null,
    ): List<SocialVideo> {
        val baseUrl = BuildConfig.API_BASE_URL.trimEnd('/')
        if (baseUrl.isBlank()) return emptyList()

        val response = client.get("$baseUrl/api/mobile/bootstrap")
        if (response.status.value !in 200..299) {
            error("Site bootstrap ${response.status.value}")
        }
        val root = wireJson.parseToJsonElement(response.bodyAsText()) as? JsonObject
            ?: error("Site bootstrap inválido.")

        val profiles = decodeElements<Profile>(root["profiles"], "site profiles")
            .associateBy(Profile::id)
        val products = decodeElements<Product>(root["products"], "site products")
            .associateBy(Product::id)

        return decodeElements<SocialVideo>(root["videos"], "site videos")
            .asSequence()
            .filter { videoId.isNullOrBlank() || it.id == videoId }
            .filter { creatorUserId.isNullOrBlank() || it.userId == creatorUserId }
            .map { video ->
                video.copy(
                    profile = video.profile ?: video.userId?.let(profiles::get),
                    product = video.product ?: video.productId?.let(products::get),
                )
            }
            .take(limit.coerceIn(1, 100))
            .toList()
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
            val cached = publicContentCache.videos(
                forceRefresh = forceRefresh,
                fallback = emptyList(),
            ) {
                try {
                    if (!configured) error("Supabase não configurado.")
                    fetchVideos(limit = limit)
                } catch (directError: Exception) {
                    val siteVideos = fetchSiteVideos(limit = limit)
                    if (siteVideos.isEmpty()) throw directError
                    siteVideos
                }
            }.value
            return blendPromotedVideos(attachCachedProducts(cached), limit)
        }

        return runCatching {
            if (!configured) error("Supabase não configurado.")
            fetchVideos(
                limit = limit,
                creatorUserId = creatorUserId,
                videoId = videoId,
            )
        }.recoverCatching {
            fetchSiteVideos(
                limit = limit,
                creatorUserId = creatorUserId,
                videoId = videoId,
            )
        }.getOrElse { emptyList() }
    }

    private suspend fun fetchVideos(
        limit: Int,
        creatorUserId: String? = null,
        videoId: String? = null,
    ): List<SocialVideo> {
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

        if (response.status.value !in 200..299) {
            error("Supabase social_videos ${response.status.value}")
        }
        val videos = decodeRows<SocialVideo>(response.bodyAsText(), "social_videos")
        val strictEnrichment = creatorUserId.isNullOrBlank() && videoId.isNullOrBlank()
        if (strictEnrichment && videos.isEmpty()) {
            error("Feed público vazio inesperadamente.")
        }
        return attachProducts(
            attachProfiles(videos, requireResolved = strictEnrichment),
            requireResolved = strictEnrichment,
        )
    }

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

    private suspend fun attachProfiles(
        videos: List<SocialVideo>,
        requireResolved: Boolean = false,
    ): List<SocialVideo> {
        val ids = videos.mapNotNull { it.userId }.distinct()
        if (ids.isEmpty()) return videos

        val response = client.get("$supabaseUrl/rest/v1/profiles_public") {
            header("apikey", anonKey)
            bearerAuth(anonKey)
            url.parameters.append(
                "select",
                "id,display_name,avatar_url,bio,verification_type,is_admin,followers_count,following_count",
            )
            url.parameters.append("id", "in.(${ids.joinToString(",")})")
        }
        if (response.status.value !in 200..299) {
            error("Supabase profiles_public ${response.status.value}")
        }
        val profiles = decodeRows<Profile>(response.bodyAsText(), "profiles_public")

        if (profiles.isEmpty()) {
            if (requireResolved) error("Perfis públicos indisponíveis para o feed.")
            return videos
        }
        val byId = profiles.associateBy { it.id }
        return videos.map { video ->
            video.copy(profile = video.userId?.let(byId::get))
        }
    }

    private suspend fun attachProducts(
        videos: List<SocialVideo>,
        requireResolved: Boolean = false,
    ): List<SocialVideo> {
        val ids = videos.mapNotNull { it.productId }.distinct()
        if (ids.isEmpty()) return videos

        val response = client.get("$supabaseUrl/rest/v1/products") {
            header("apikey", anonKey)
            bearerAuth(anonKey)
            url.parameters.append(
                "select",
                "id,title,price,currency,image_url,old_price,discount_percentage,affiliate_url,original_affiliate_url",
            )
            url.parameters.append("id", "in.(${ids.joinToString(",")})")
        }
        if (response.status.value !in 200..299) {
            error("Supabase products ${response.status.value}")
        }
        val products = decodeRows<Product>(response.bodyAsText(), "products")

        if (products.isEmpty()) {
            if (requireResolved) error("Produtos vinculados indisponíveis para o feed.")
            return videos
        }
        val byId = products.associateBy(Product::id)
        return videos.map { video -> video.copy(product = video.productId?.let(byId::get)) }
    }

    fun close() {
        promotionRepository.close()
        client.close()
    }
}
