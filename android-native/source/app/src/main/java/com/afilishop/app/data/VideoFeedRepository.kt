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
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

enum class VideoSearchFailureKind { SESSION, SERVER, INVALID_QUERY }
class VideoSearchFailure(val kind: VideoSearchFailureKind) : IllegalStateException(kind.name)

@Serializable
data class VideoTopicCreator(
    val id: String,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val videoCount: Int = 0,
)

@Serializable
data class VideoTopicSearchResult(
    val videos: List<SocialVideo> = emptyList(),
    val creators: List<VideoTopicCreator> = emptyList(),
    val semantic: Boolean = false,
)

class VideoFeedRepository(context: Context) {
    private val appContext = context.applicationContext
    private val publicContentCache = PublicContentCache(appContext)
    private val supabaseUrl = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val anonKey = BuildConfig.SUPABASE_ANON_KEY
    private val promotionRepository = VideoPromotionRepository(appContext)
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

    /** Search is authenticated and uses the same Lovable ranking as the web feed. */
    suspend fun searchVideoTopics(query: String): VideoTopicSearchResult {
        val normalized = query.trim().take(120)
        require(normalized.length >= 2) { "Digite pelo menos duas letras." }
        val token = SessionStore(appContext).read()?.accessToken
            ?: throw VideoSearchFailure(VideoSearchFailureKind.SESSION)
        val response = client.post("${BuildConfig.API_BASE_URL.trimEnd('/')}/api/mobile/video-search") {
            bearerAuth(token)
            contentType(ContentType.Application.Json)
            setBody(buildJsonObject { put("query", normalized) })
        }
        when (response.status.value) {
            401, 403 -> throw VideoSearchFailure(VideoSearchFailureKind.SESSION)
            400, 422 -> throw VideoSearchFailure(VideoSearchFailureKind.INVALID_QUERY)
            in 200..299 -> Unit
            else -> throw VideoSearchFailure(VideoSearchFailureKind.SERVER)
        }
        val result = response.body<VideoTopicSearchResult>()
        return result.copy(videos = attachCachedProducts(attachRemoteRelations(result.videos.distinctBy { it.id })))
    }

    suspend fun loadVideoById(videoId: String, creatorUserId: String? = null): SocialVideo? =
        if (videoId.isBlank()) null else loadVideos(1, creatorUserId, videoId).firstOrNull()

    /** Resolve shared publications with the recipient's session and RLS. */
    suspend fun loadSharedVideoById(videoId: String): SocialVideo? {
        require(configured)
        val session = SessionStore(appContext).read()
            ?: throw VideoSearchFailure(VideoSearchFailureKind.SESSION)
        val token = session.accessToken.takeIf { it.isNotBlank() }
            ?: throw VideoSearchFailure(VideoSearchFailureKind.SESSION)
        suspend fun request(select: String): List<SocialVideo>? {
            val response = client.get("$supabaseUrl/rest/v1/social_videos") {
                header("apikey", anonKey)
                bearerAuth(token)
                url.parameters.append("select", select)
                url.parameters.append("id", "eq.$videoId")
                url.parameters.append("is_active", "eq.true")
                url.parameters.append("moderation_disabled", "eq.false")
                url.parameters.append("limit", "1")
            }
            if (response.status.value == 400 && select == FULL_VIDEO_SELECT) return null
            check(response.status.value in 200..299) { "Não foi possível carregar a publicação." }
            return response.body<List<SocialVideo>>()
        }
        val rows = request(FULL_VIDEO_SELECT) ?: requireNotNull(request(LEGACY_VIDEO_SELECT))
        val result = attachProfiles(rows).firstOrNull { it.id == videoId && it.isActive }
        check(SessionStore(appContext).read()?.user?.id == session.user?.id)
        return result
    }

    suspend fun loadVideos(
        limit: Int = 40,
        creatorUserId: String? = null,
        videoId: String? = null,
        forceRefresh: Boolean = false,
        offset: Int = 0,
    ): List<SocialVideo> {
        val isGeneralFeed = creatorUserId.isNullOrBlank() && videoId.isNullOrBlank()

        val safeOffset = offset.coerceAtLeast(0)
        val source = if (isGeneralFeed) {
            if (configured) {
                if (safeOffset == 0) {
                    val result = publicContentCache.videos(
                        forceRefresh = forceRefresh,
                        fallback = emptyList(),
                    ) {
                        fetchVideos(limit = limit)
                    }
                    // Cache is a safe fallback when available. Otherwise report
                    // the failure to the screen instead of claiming no posts exist.
                    if (result.value.isEmpty()) result.failure?.let { throw it }
                    result.value
                } else {
                    // Later pages should never return the cached first page again.
                    fetchVideos(limit = limit, offset = safeOffset)
                }
            } else {
                emptyList()
            }
        } else if (configured) {
            fetchVideos(
                limit = limit,
                creatorUserId = creatorUserId,
                videoId = videoId,
                offset = safeOffset,
            )
        } else {
            emptyList()
        }

        val hydrated = attachCachedProducts(source)
        return if (isGeneralFeed && safeOffset == 0) {
            blendPromotedVideos(hydrated, limit)
        } else {
            hydrated.take(limit.coerceIn(1, 100))
        }
    }

    private suspend fun fetchVideosByIds(ids: List<String>): List<SocialVideo> = runCatching {
        if (ids.isEmpty()) return@runCatching emptyList()
        suspend fun request(select: String): List<SocialVideo>? {
            val response = client.get("$supabaseUrl/rest/v1/social_videos") {
                header("apikey", anonKey)
                // Publishable sb_publishable_* keys are API keys, never bearer JWTs.
                // Match AfiliShopRepository.getPublicTable so feed and profile agree.
                if (anonKey.startsWith("eyJ")) bearerAuth(anonKey)
                url.parameters.append("select", select)
                url.parameters.append("is_active", "eq.true")
                url.parameters.append("id", "in.(${ids.joinToString(",")})")
                url.parameters.append("limit", ids.size.coerceIn(1,100).toString())
            }
            if (response.status.value !in 200..299) return null
            return response.body()
        }
        val videos = request(FULL_VIDEO_SELECT) ?: request(LEGACY_VIDEO_SELECT).orEmpty()
        attachRemoteRelations(videos)
    }.getOrElse { emptyList() }

    private suspend fun fetchVideos(
        limit: Int,
        creatorUserId: String? = null,
        videoId: String? = null,
        offset: Int = 0,
    ): List<SocialVideo> {
        suspend fun request(select: String): List<SocialVideo>? {
            val response = client.get("$supabaseUrl/rest/v1/social_videos") {
                header("apikey", anonKey)
                // Publishable sb_publishable_* keys are API keys, never bearer JWTs.
                // Match AfiliShopRepository.getPublicTable so feed and profile agree.
                if (anonKey.startsWith("eyJ")) bearerAuth(anonKey)
                url.parameters.append("select", select)
                url.parameters.append("is_active", "eq.true")
                videoId?.let { url.parameters.append("id", "eq.$it") }
                creatorUserId?.takeIf { it.isNotBlank() }?.let {
                    url.parameters.append("user_id", "eq.$it")
                }
                url.parameters.append("order", "created_at.desc")
                url.parameters.append("limit", limit.coerceIn(1, 100).toString())
                if (offset > 0) url.parameters.append("offset", offset.coerceAtLeast(0).toString())
            }
            if (response.status.value !in 200..299) {
                // Only a missing optional column should fall back to the
                // legacy select. 401/403/5xx must not appear as an empty feed.
                if (select == FULL_VIDEO_SELECT && response.status.value == 400) return null
                throw IllegalStateException("Não foi possível carregar vídeos (HTTP ${response.status.value}).")
            }
            return response.body<List<SocialVideo>>()
        }

        // Tenta primeiro o schema completo atual. Se o banco reativado ainda
        // estiver sem alguma migration recente (ex.: shares_count/saves_count),
        // repete com o conjunto de colunas que existe desde a criação do feed.
        // Assim uma coluna opcional ausente não transforma todos os vídeos em
        // uma lista vazia.
        val videos = request(FULL_VIDEO_SELECT) ?: requireNotNull(request(LEGACY_VIDEO_SELECT)) {
            "O banco não respondeu à consulta de vídeos."
        }

        return attachRemoteRelations(videos)
    }

    private suspend fun blendPromotedVideos(
        organic: List<SocialVideo>,
        requestedLimit: Int,
    ): List<SocialVideo> {
        val reply = runCatching { promotionRepository.feed() }
            .getOrElse { com.afilishop.app.model.PromotionFeedReply() }

        if (!reply.ok || reply.items.isEmpty()) return organic

        val existing = organic.associateBy { it.id }
        val sponsoredItems = reply.items.take(4)
        val missingIds = sponsoredItems
            .map { it.videoId }
            .filterNot(existing::containsKey)
            .distinct()
        val missingById = if (missingIds.isEmpty()) {
            emptyMap()
        } else {
            fetchVideosByIds(missingIds).associateBy(SocialVideo::id)
        }
        val sponsored = sponsoredItems
            .mapNotNull { item ->
                (existing[item.videoId] ?: missingById[item.videoId])?.copy(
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

    private suspend fun attachRemoteRelations(videos: List<SocialVideo>): List<SocialVideo> = coroutineScope {
        if (videos.isEmpty()) return@coroutineScope videos
        val profiles = async { attachProfiles(videos) }
        val products = async { attachProducts(videos) }
        val profileRows = profiles.await().associateBy(SocialVideo::id)
        val productRows = products.await().associateBy(SocialVideo::id)
        videos.map { base ->
            val profiled = profileRows[base.id]
            val producted = productRows[base.id]
            base.copy(
                profile = profiled?.profile ?: base.profile,
                product = producted?.product ?: base.product,
            )
        }
    }

    private suspend fun attachProfiles(videos: List<SocialVideo>): List<SocialVideo> {
        val ids = videos.mapNotNull { it.userId }.distinct()
        if (ids.isEmpty()) return videos

        val profiles = runCatching {
            val response = client.get("$supabaseUrl/rest/v1/profiles_public") {
                header("apikey", anonKey)
                // Publishable sb_publishable_* keys are API keys, never bearer JWTs.
                // Match AfiliShopRepository.getPublicTable so feed and profile agree.
                if (anonKey.startsWith("eyJ")) bearerAuth(anonKey)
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
                // Publishable sb_publishable_* keys are API keys, never bearer JWTs.
                // Match AfiliShopRepository.getPublicTable so feed and profile agree.
                if (anonKey.startsWith("eyJ")) bearerAuth(anonKey)
                url.parameters.append(
                    "select",
                    "*",
                )
                url.parameters.append("id", "in.(${ids.joinToString(",")})")
            }
            if (response.status.value !in 200..299) emptyList() else response.body<List<Product>>()
        }.getOrElse { emptyList() }

        if (products.isEmpty()) return videos
        val byId = products.associateBy(Product::id)
        return videos.map { video -> video.copy(product = video.productId?.let(byId::get)) }
    }

    private companion object {
        const val FULL_VIDEO_SELECT =
            "id,video_url,thumbnail_url,cover_url,description,category_id,is_active,is_featured,product_id,product_external_url,product_title,product_price,product_image,sound_id,sound_title,sound_owner_name,sound_uses_count,sound_source_video_url,shares_count,views_count,user_id,likes_count,comments_count,saves_count,created_at"
        const val LEGACY_VIDEO_SELECT =
            "id,video_url,thumbnail_url,description,is_active,is_featured,product_id,product_external_url,product_title,product_price,product_image,views_count,user_id,likes_count,comments_count,created_at"
    }

    fun close() {
        promotionRepository.close()
        client.close()
    }
}
