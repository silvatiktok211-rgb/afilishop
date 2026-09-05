package com.afilishop.app.data

import android.content.Context
import android.net.Uri
import com.afilishop.app.auth.OAuthDeepLink
import android.util.Base64
import com.afilishop.app.BuildConfig
import com.afilishop.app.model.AuthSession
import com.afilishop.app.model.ChatMessage
import com.afilishop.app.model.ChatMessageInsert
import com.afilishop.app.model.Conversation
import com.afilishop.app.model.LiveActionRequest
import com.afilishop.app.model.LiveActionResponse
import com.afilishop.app.model.LiveGift
import com.afilishop.app.model.LiveRoom
import com.afilishop.app.model.NotificationItem
import com.afilishop.app.model.NotificationPreferences
import com.afilishop.app.model.NotificationPreferencesPayload
import com.afilishop.app.model.NotificationReadUpdate
import com.afilishop.app.model.NotificationUserState
import com.afilishop.app.model.NotificationUserStatePayload
import com.afilishop.app.model.PlanFeature
import com.afilishop.app.model.AdminActionRequest
import com.afilishop.app.model.AdminResponse
import com.afilishop.app.model.AuthUserUpdateRequest
import com.afilishop.app.model.FavoriteRow
import com.afilishop.app.model.FollowPayload
import com.afilishop.app.model.FollowRow
import com.afilishop.app.model.FavoriteTogglePayload
import com.afilishop.app.model.PointBalance
import com.afilishop.app.model.PointTransaction
import com.afilishop.app.model.PricePoint
import com.afilishop.app.model.ProductComment
import com.afilishop.app.model.ProductCommentInsert
import com.afilishop.app.model.ProductOffer
import com.afilishop.app.model.RankingEntry
import com.afilishop.app.model.SocialVideoInsert
import com.afilishop.app.model.Store
import com.afilishop.app.model.SubscriptionPlan
import com.afilishop.app.model.VideoComment
import com.afilishop.app.model.VideoCommentInsert
import com.afilishop.app.model.VideoLikeRow
import com.afilishop.app.model.PlayBillingActivationRequest
import com.afilishop.app.model.ProfileUpdatePayload
import com.afilishop.app.model.RefreshTokenRequest
import com.afilishop.app.model.PushTokenPayload
import com.afilishop.app.model.UserRole
import com.afilishop.app.model.UserSubscription
import com.afilishop.app.model.AuthUser
import com.afilishop.app.model.Banner
import com.afilishop.app.model.Category
import com.afilishop.app.model.HomePayload
import com.afilishop.app.model.Product
import com.afilishop.app.model.ProductBoost
import com.afilishop.app.model.PremiumProductRow
import com.afilishop.app.model.Profile
import com.afilishop.app.model.SitePresentation
import com.afilishop.app.model.SignInRequest
import com.afilishop.app.model.SignUpRequest
import com.afilishop.app.model.SocialVideo
import com.afilishop.app.model.SponsoredRequest
import com.afilishop.app.model.SponsoredPlan
import com.afilishop.app.model.SponsoredProduct
import com.afilishop.app.model.SponsoredResponse
import com.afilishop.app.model.SponsoredSettings
import com.afilishop.app.notifications.PushTokenStore
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.timeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.serialization.kotlinx.json.json
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.jvm.javaio.toByteReadChannel
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant

@Serializable
internal data class BundledContentSnapshot(
    val generatedAt: String? = null,
    val products: List<Product> = emptyList(),
    val categories: List<Category> = emptyList(),
    val banners: List<Banner> = emptyList(),
    val premiumProducts: List<PremiumProductRow> = emptyList(),
    val profiles: List<Profile> = emptyList(),
    val videos: List<SocialVideo> = emptyList(),
    val plans: List<SubscriptionPlan> = emptyList(),
    val planFeatures: List<PlanFeature> = emptyList(),
    val siteSettings: List<JsonObject> = emptyList(),
    val contentSettings: List<JsonObject> = emptyList(),
)

@Serializable
private data class AnonymousSignUpRequest(
    val data: Map<String, String> = mapOf("full_name" to "Visitante"),
)

@Serializable
private data class VideoViewEventInsert(
    @SerialName("video_id") val videoId: String,
    @SerialName("user_id") val userId: String? = null,
    @SerialName("progress_pct") val progressPercent: Int = 10,
    val completed: Boolean = false,
)

@Serializable
private data class VideoShareEventInsert(
    @SerialName("video_id") val videoId: String,
    @SerialName("user_id") val userId: String? = null,
    val channel: String = "android",
)

@Serializable
private data class VideoInteractionRow(
    @SerialName("video_id") val videoId: String,
)

@Serializable
private data class VideoShareCountRow(
    @SerialName("shares_count") val sharesCount: Int = 0,
)

@Serializable
data class VideoDraftSnapshot(
    val videoUrl: String,
    val videoPath: String? = null,
    val imageUrl: String? = null,
    val imagePath: String? = null,
    val description: String = "",
    val productId: String? = null,
    val savedAt: String,
)

class AfiliShopRepository(context: Context) {
    private val appContext = context.applicationContext
    private val supabaseUrl = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val anonKey = BuildConfig.SUPABASE_ANON_KEY
    private val configured = supabaseUrl.isNotBlank() && anonKey.isNotBlank()
    private val sessionStore = SessionStore(appContext)
    private val oauthPreferences = appContext.getSharedPreferences(
        "afilishop_oauth",
        Context.MODE_PRIVATE,
    )
    private val videoDraftPreferences = appContext.getSharedPreferences(
        "afilishop_video_drafts",
        Context.MODE_PRIVATE,
    )
    private val videoFeedPreferences = appContext.getSharedPreferences(
        "afilishop_video_feed",
        Context.MODE_PRIVATE,
    )
    private val sponsoredPreferences = appContext.getSharedPreferences(
        "afilishop_sponsored_metrics",
        Context.MODE_PRIVATE,
    )
    private val secureRandom = SecureRandom()
    private val guestSessionMutex = Mutex()
    private val wireJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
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
    private val bundledContent: BundledContentSnapshot by lazy {
        runCatching {
            appContext.assets.open(CONTENT_SNAPSHOT_ASSET).bufferedReader().use { reader ->
                wireJson.decodeFromString<BundledContentSnapshot>(reader.readText())
            }
        }.getOrDefault(BundledContentSnapshot())
    }

    var session: AuthSession? = null
        private set

    /** Conteúdo real do site empacotado no build para a primeira tela não esperar rede. */
    fun startupHome(): HomePayload = bundledHome()

    fun startupVideos(): List<SocialVideo> = bundledContent.videos

    fun googleOAuthUrl(): String? {
        val appUrl = BuildConfig.API_BASE_URL.trimEnd('/')
        if (appUrl.isBlank()) return null

        val randomBytes = ByteArray(32).also(secureRandom::nextBytes)
        val state = Base64.encodeToString(
            randomBytes,
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
        )
        if (!oauthPreferences.edit().putString(PENDING_GOOGLE_STATE, state).commit()) return null

        // Usa o mesmo Google OAuth gerenciado pela Lovable que o site. O broker
        // retorna à ponte HTTPS permitida; o Android Auth Tab captura o deep link
        // final deste pacote, sem carregar a Home ou o painel web.
        return OAuthDeepLink.managedGoogleUrl(
            appBaseUrl = appUrl,
            state = state,
            appPackage = BuildConfig.APPLICATION_ID,
        ) ?: run {
            oauthPreferences.edit().remove(PENDING_GOOGLE_STATE).commit()
            null
        }
    }

    suspend fun restoreGoogleSession(
        accessToken: String,
        refreshToken: String?,
        returnedState: String?,
    ): AuthSession? {
        if (!consumePendingGoogleState(returnedState)) return null
        return restoreExternalSession(accessToken, refreshToken)
    }

    fun rejectGoogleOAuthCallback(returnedState: String?): Boolean =
        consumePendingGoogleState(returnedState)

    private fun consumePendingGoogleState(returnedState: String?): Boolean {
        val expectedState = oauthPreferences.getString(PENDING_GOOGLE_STATE, null)
        val stateMatches = !expectedState.isNullOrBlank() &&
            !returnedState.isNullOrBlank() &&
            MessageDigest.isEqual(
                expectedState.toByteArray(Charsets.UTF_8),
                returnedState.toByteArray(Charsets.UTF_8),
            )
        if (!stateMatches) return false

        // commit() closes the replay window before any returned token is accepted.
        return oauthPreferences.edit().remove(PENDING_GOOGLE_STATE).commit()
    }

    suspend fun restoreExternalSession(accessToken: String, refreshToken: String? = null): AuthSession? {
        if (!configured || accessToken.isBlank()) return null
        return runCatching {
            val response = client.get("$supabaseUrl/auth/v1/user") {
                header("apikey", anonKey)
                bearerAuth(accessToken)
            }
            if (response.status.value !in 200..299) error("Link de recuperação expirado.")
            val user = response.body<AuthUser>()
            AuthSession(accessToken, refreshToken, user = user).also { session = it; sessionStore.write(it) }
        }.getOrNull()
    }

    suspend fun restoreSession(): AuthSession? {
        val stored = sessionStore.read() ?: return null
        session = stored
        return stored
    }

    suspend fun ensureEngagementUser(): Result<AuthUser> = runCatching {
        require(configured) { "O serviço de engajamento não está configurado." }
        guestSessionMutex.withLock {
            val existing = (session ?: restoreSession())?.user
            if (existing != null) return@withLock existing

            val response = client.post("$supabaseUrl/auth/v1/signup") {
                header("apikey", anonKey)
                header("Content-Type", "application/json")
                setBody(AnonymousSignUpRequest())
            }
            if (response.status.value !in 200..299) {
                runCatching { response.bodyAsText() }
                error(
                    if (response.status.value == 422) {
                        "O acesso de visitante precisa ser ativado no servidor."
                    } else {
                        "Não foi possível iniciar o acesso de visitante."
                    },
                )
            }

            val guestSession = response.body<AuthSession>()
            val guestUser = guestSession.user
                ?: error("O servidor não confirmou o acesso de visitante.")
            session = guestSession
            sessionStore.write(guestSession)
            guestUser
        }
    }

    /**
     * Valida a sessão nativa contra o mesmo Supabase usado pelo site.
     * Se o access token expirou, usa o refresh token antes de sincronizar dados.
     */
    suspend fun synchronizeSession(): AuthSession? {
        val current = session ?: restoreSession() ?: return null
        if (!configured) return current

        val verifiedUser = runCatching {
            val response = client.get("$supabaseUrl/auth/v1/user") {
                header("apikey", anonKey)
                bearerAuth(current.accessToken)
            }
            if (response.status.value !in 200..299) return@runCatching null
            response.body<AuthUser>()
        }.getOrNull()

        if (verifiedUser != null) {
            return current.copy(user = verifiedUser).also {
                session = it
                sessionStore.write(it)
            }
        }

        return refreshSession().getOrNull()
    }

    suspend fun refreshSession(): Result<AuthSession> = runCatching {
        val refreshToken = session?.refreshToken ?: error("Sessão expirada. Entre novamente.")
        val response = client.post("$supabaseUrl/auth/v1/token?grant_type=refresh_token") {
            header("apikey", anonKey)
            header("Content-Type", "application/json")
            setBody(RefreshTokenRequest(refreshToken))
        }
        if (response.status.value !in 200..299) error("Não foi possível renovar a sessão.")
        response.body<AuthSession>().also { session = it; sessionStore.write(it) }
    }

    suspend fun loadHome(): HomePayload {
        if (!configured) return bundledHome()
        return coroutineScope {
            val productsRequest = async {
                runCatching {
                    getAllTable<Product>("products", mapOf(
                        "select" to "id,title,price,currency,image_url,old_price,discount_percentage,free_shipping,affiliate_url,original_affiliate_url,priority_tier,category_id,created_at",
                        "order" to "priority_tier.desc,created_at.desc",
                    ), pageSize = 1_000)
                }.getOrElse { emptyList() }.ifEmpty { bundledContent.products }
            }
            val categoriesRequest = async {
                runCatching {
                    getAllTable<Category>("categories", mapOf(
                        "select" to "id,name,slug,icon",
                        "order" to "name.asc",
                    ), pageSize = 1_000)
                }.getOrElse { emptyList() }.ifEmpty { bundledContent.categories }
            }
            val bannersRequest = async {
                runCatching {
                    getAllTable<Banner>("banners", mapOf(
                        "select" to "id,type,media_url,title,subtitle,link_url",
                        "is_active" to "eq.true",
                        "order" to "sort_order.asc",
                    ), pageSize = 1_000)
                }.getOrElse { emptyList() }.ifEmpty { bundledContent.banners }
            }
            val premiumRequest = async {
                runCatching {
                    val rows = getAllTable<PremiumProductRow>("ml_products", mapOf(
                        "select" to "id,ml_item_id,affiliate_link,original_affiliate_url,title,current_price,original_price,discount_percentage,thumbnail,images,user_id,availability",
                        "availability" to "eq.true",
                        "order" to "last_updated.desc",
                    ), pageSize = 1_000).ifEmpty { bundledContent.premiumProducts }
                    val creatorIds = rows.mapNotNull { it.userId }.distinct()
                    val creators = if (creatorIds.isEmpty()) {
                        emptyMap()
                    } else {
                        runCatching {
                            getAllTable<Profile>("profiles_public", mapOf(
                                "select" to "id,display_name,avatar_url,bio,followers_count,following_count",
                                "id" to "in.(${creatorIds.joinToString(",")})",
                            ), pageSize = 1_000)
                        }.getOrElse { emptyList() }
                            .ifEmpty { bundledContent.profiles }
                            .associateBy { it.id }
                    }
                    rows.map { row ->
                        row.toProduct().copy(sellerProfile = row.userId?.let(creators::get))
                    }
                }.getOrElse { bundledPremiumProducts() }
            }
            val siteSettingsRequest = async {
                runCatching {
                    getAllTable<JsonObject>("site_settings", mapOf("select" to "key,value"), pageSize = 1_000)
                }.getOrElse { emptyList() }.ifEmpty { bundledContent.siteSettings }
            }
            val contentSettingsRequest = async {
                runCatching {
                    getAllTable<JsonObject>("content_settings", mapOf("select" to "key,value"), pageSize = 1_000)
                }.getOrElse { emptyList() }.ifEmpty { bundledContent.contentSettings }
            }
            val boostsRequest = async {
                runCatching {
                    getAllTable<JsonObject>("product_boosts", mapOf("select" to "*"), pageSize = 1_000)
                }.getOrElse { emptyList() }
            }

            val boosts = parseProductBoosts(boostsRequest.await()).associateBy(ProductBoost::productId)
            val products = productsRequest.await().sortedWith(
                compareByDescending<Product> { boosts[it.id]?.weight ?: 0 }
                    .thenByDescending { it.priorityTier ?: 0 }
                    .thenByDescending { it.createdAt.orEmpty() },
            )
            val premium = premiumRequest.await()

            HomePayload(
                products = products,
                categories = categoriesRequest.await(),
                banners = bannersRequest.await(),
                premiumProducts = premium.ifEmpty {
                    products.filter { (it.priorityTier ?: 0) > 0 }.take(16)
                },
                presentation = parsePresentation(
                    siteSettingsRequest.await(),
                    contentSettingsRequest.await(),
                ),
            )
        }
    }

    suspend fun loadProductsByCategory(categoryId: String): List<Product> {
        if (categoryId.isBlank()) return loadHome().products
        if (!configured) return bundledContent.products.filter { it.categoryId == categoryId }
        return runCatching {
            getAllTable<Product>("products", mapOf(
                "select" to "id,title,price,currency,image_url,old_price,discount_percentage,free_shipping,affiliate_url,original_affiliate_url,priority_tier,category_id",
                "category_id" to "eq.$categoryId",
                "order" to "priority_tier.desc,created_at.desc",
            ))
        }.getOrElse { emptyList() }
            .ifEmpty { bundledContent.products.filter { it.categoryId == categoryId } }
    }

    suspend fun searchProducts(query: String): List<Product> {
        if (query.isBlank()) return loadHome().products
        if (!configured) {
            return bundledContent.products.filter {
                it.title.contains(query.trim(), ignoreCase = true)
            }
        }
        return runCatching {
            getAllTable<Product>("products", mapOf(
                "select" to "id,title,price,currency,image_url,old_price,discount_percentage,free_shipping,affiliate_url,original_affiliate_url",
                "title" to "ilike.*${query.trim()}*",
                "order" to "created_at.desc",
            ), pageSize = 100)
        }.getOrElse { emptyList() }
            .ifEmpty {
                bundledContent.products.filter {
                    it.title.contains(query.trim(), ignoreCase = true)
                }
            }
    }

    suspend fun getProduct(id: String): Product? {
        if (!configured) return bundledProduct(id)
        return runCatching {
            val regular = getTable<Product>("products", mapOf(
                "select" to "id,title,description,price,currency,image_url,images,affiliate_url,original_affiliate_url,old_price,discount_percentage,free_shipping,category_id",
                "id" to "eq.$id",
                "limit" to "1"
            )).firstOrNull()
            regular ?: getTable<PremiumProductRow>("ml_products", mapOf(
                "select" to "id,ml_item_id,affiliate_link,original_affiliate_url,title,current_price,original_price,discount_percentage,thumbnail,images,user_id,availability",
                "id" to "eq.$id",
                "availability" to "eq.true",
                "limit" to "1",
            )).firstOrNull()?.toProduct()
        }.getOrNull() ?: bundledProduct(id)
    }

    suspend fun loadVideos(): List<SocialVideo> {
        if (!configured) return bundledContent.videos
        return runCatching {
            val videos = getTable<SocialVideo>("social_videos", mapOf(
                "select" to "id,video_url,thumbnail_url,description,is_active,is_featured,product_id,product_external_url,product_title,product_price,product_image,shares_count,views_count,user_id,likes_count,comments_count,created_at",
                "is_active" to "eq.true",
                "order" to "created_at.desc",
                "limit" to "40"
            ))
            attachVideoProfiles(attachVideoInteractionCounts(videos))
        }.getOrElse { emptyList() }.ifEmpty { bundledContent.videos }
    }

    /**
     * Perfil social não pode depender do recorte do feed geral. Esta consulta é
     * a mesma usada pelo site: todos os vídeos ativos do criador, em ordem de
     * publicação, com capa ou frame do próprio vídeo no cliente.
     */
    suspend fun loadProfileVideos(userId: String, limit: Int = 100): List<SocialVideo> {
        if (!configured || userId.isBlank()) return emptyList()
        return runCatching {
            val videos = getTable<SocialVideo>("social_videos", mapOf(
                "select" to "id,video_url,thumbnail_url,description,is_active,is_featured,product_id,product_external_url,product_title,product_price,product_image,shares_count,views_count,user_id,likes_count,comments_count,created_at",
                "user_id" to "eq.$userId",
                "is_active" to "eq.true",
                "order" to "created_at.desc",
                "limit" to limit.coerceIn(1, 200).toString(),
            ))
            attachVideoInteractionCounts(videos)
        }.getOrElse { emptyList() }
    }

    suspend fun loadProfileProducts(userId: String, limit: Int = 30): List<Product> {
        if (!configured || userId.isBlank()) return emptyList()
        return runCatching {
            getTable<Product>("products", mapOf(
                "select" to "id,title,price,currency,image_url,old_price,discount_percentage,free_shipping,affiliate_url,original_affiliate_url,priority_tier,category_id,created_at",
                "created_by" to "eq.$userId",
                "order" to "created_at.desc",
                "limit" to limit.coerceIn(1, 100).toString(),
            ))
        }.getOrElse { emptyList() }
    }

    suspend fun loadComposerProducts(userId: String, limit: Int = 100): List<Product> {
        if (!configured || userId.isBlank()) return emptyList()
        val safeLimit = limit.coerceIn(1, 100)
        return coroutineScope {
            val catalogRequest = async { loadProfileProducts(userId, safeLimit) }
            val vipRequest = async {
                runCatching {
                    getTable<PremiumProductRow>(
                        "ml_products",
                        mapOf(
                            "select" to "id,ml_item_id,affiliate_link,original_affiliate_url,title,current_price,original_price,discount_percentage,thumbnail,images,user_id,availability",
                            "user_id" to "eq.$userId",
                            "order" to "created_at.desc",
                            "limit" to safeLimit.toString(),
                        ),
                    ).map(PremiumProductRow::toProduct)
                }.getOrElse { emptyList() }
            }
            (vipRequest.await() + catalogRequest.await())
                .distinctBy { product -> "${product.source}:${product.id}" }
                .take(safeLimit)
        }
    }

    private suspend fun attachVideoProfiles(videos: List<SocialVideo>): List<SocialVideo> {
        val userIds = videos.mapNotNull { it.userId }.distinct()
        if (userIds.isEmpty()) return videos
        val profiles = runCatching {
            getTable<Profile>("profiles_public", mapOf(
                "select" to "id,display_name,avatar_url,bio,verification_type,is_admin,followers_count,following_count",
                "id" to "in.(${userIds.joinToString(",")})",
            ))
        }.getOrElse { emptyList() }
        val byId = profiles.associateBy { it.id }
        return videos.map { video -> video.copy(profile = video.userId?.let(byId::get)) }
    }

    private suspend fun attachVideoInteractionCounts(videos: List<SocialVideo>): List<SocialVideo> {
        val videoIds = videos.map(SocialVideo::id).distinct()
        if (videoIds.isEmpty()) return videos
        val filter = "in.(${videoIds.joinToString(",")})"
        val likes = runCatching {
            getAllTable<VideoInteractionRow>(
                "video_likes",
                mapOf("select" to "video_id", "video_id" to filter),
                pageSize = 1_000,
            )
        }.getOrNull()
        val comments = runCatching {
            getAllTable<VideoInteractionRow>(
                "video_comments",
                mapOf("select" to "video_id", "video_id" to filter),
                pageSize = 1_000,
            )
        }.getOrNull()
        val saves = runCatching {
            getAllTable<VideoInteractionRow>(
                "video_saves",
                mapOf("select" to "video_id", "video_id" to filter),
                pageSize = 1_000,
            )
        }.getOrNull()
        val likesByVideo = likes?.groupingBy(VideoInteractionRow::videoId)?.eachCount()
        val commentsByVideo = comments?.groupingBy(VideoInteractionRow::videoId)?.eachCount()
        val savesByVideo = saves?.groupingBy(VideoInteractionRow::videoId)?.eachCount()
        return videos.map { video ->
            video.copy(
                likesCount = likesByVideo?.get(video.id) ?: video.likesCount,
                commentsCount = commentsByVideo?.get(video.id) ?: video.commentsCount,
                savesCount = savesByVideo?.get(video.id) ?: video.savesCount,
            )
        }
    }

    suspend fun loadVideoInteractionCounts(videoId: String): Triple<Int, Int, Int>? {
        if (!configured || videoId.isBlank()) return null
        val likes = runCatching {
            getAllTable<VideoInteractionRow>(
                "video_likes",
                mapOf("select" to "video_id", "video_id" to "eq.$videoId"),
                pageSize = 1_000,
            ).size
        }.getOrNull() ?: return null
        val comments = runCatching {
            getAllTable<VideoInteractionRow>(
                "video_comments",
                mapOf("select" to "video_id", "video_id" to "eq.$videoId"),
                pageSize = 1_000,
            ).size
        }.getOrNull() ?: return null
        val saves = runCatching {
            getAllTable<VideoInteractionRow>(
                "video_saves",
                mapOf("select" to "video_id", "video_id" to "eq.$videoId"),
                pageSize = 1_000,
            ).size
        }.getOrNull() ?: return null
        return Triple(likes, comments, saves)
    }

    suspend fun loadVideoShareCount(videoId: String): Int? {
        if (!configured || videoId.isBlank()) return null
        return runCatching {
            getTable<VideoShareCountRow>(
                "social_videos",
                mapOf(
                    "select" to "shares_count",
                    "id" to "eq.$videoId",
                    "limit" to "1",
                ),
            ).firstOrNull()?.sharesCount
        }.getOrNull()
    }

    suspend fun signIn(email: String, password: String): Result<AuthSession> = runCatching {
        require(configured) { "Configure SUPABASE_URL e SUPABASE_ANON_KEY para autenticar." }
        val response = client.post("$supabaseUrl/auth/v1/token?grant_type=password") {
            header("apikey", anonKey)
            header("Content-Type", "application/json")
            setBody(SignInRequest(email, password))
        }
        if (response.status != HttpStatusCode.OK) error("Não foi possível entrar (${response.status.value}).")
        response.body<AuthSession>().also { session = it; sessionStore.write(it) }
    }

    suspend fun signUp(email: String, password: String, displayName: String): Result<AuthSession?> = runCatching {
        require(configured) { "Configure SUPABASE_URL e SUPABASE_ANON_KEY para cadastrar." }
        val response = client.post("$supabaseUrl/auth/v1/signup") {
            header("apikey", anonKey)
            header("Content-Type", "application/json")
            setBody(SignUpRequest(email, password, mapOf("display_name" to displayName)))
        }
        if (response.status.value !in 200..299) error("Não foi possível criar a conta (${response.status.value}).")
        if (response.bodyAsText().isBlank()) null else response.body<AuthSession>().also { session = it; sessionStore.write(it) }
    }

    suspend fun isFollowing(followerId: String, followingId: String): Boolean {
        if (!configured || followerId.isBlank() || followingId.isBlank() || followerId == followingId) return false
        return runCatching { getTable<FollowRow>("user_follows", mapOf("select" to "follower_id,following_id", "follower_id" to "eq.$followerId", "following_id" to "eq.$followingId", "limit" to "1")).isNotEmpty() }.getOrDefault(false)
    }

    suspend fun toggleFollow(followerId: String, followingId: String): Result<Boolean> = runCatching {
        require(followerId != followingId) { "Você não pode seguir a própria conta." }
        val exists = isFollowing(followerId, followingId)
        if (exists) {
            if (!deleteTable("user_follows", mapOf("follower_id" to "eq.$followerId", "following_id" to "eq.$followingId"))) error("Não foi possível deixar de seguir.")
        } else if (!postTable("user_follows", FollowPayload(followerId, followingId))) error("Não foi possível seguir o perfil.")
        !exists
    }

    suspend fun loadFavoriteIds(userId: String): Set<String> {
        if (!configured || userId.isBlank()) return emptySet()
        return runCatching { getTable<FavoriteRow>("favorites", mapOf("select" to "product_id", "user_id" to "eq.$userId", "limit" to "500")).map { it.productId }.toSet() }.getOrDefault(emptySet())
    }

    suspend fun toggleFavorite(userId: String, productId: String): Result<Boolean> = runCatching {
        val exists = getTable<FavoriteRow>("favorites", mapOf("select" to "product_id", "user_id" to "eq.$userId", "product_id" to "eq.$productId", "limit" to "1")).isNotEmpty()
        if (exists) {
            if (!deleteTable("favorites", mapOf("user_id" to "eq.$userId", "product_id" to "eq.$productId"))) error("Não foi possível remover o favorito.")
        } else if (!postTable("favorites", FavoriteTogglePayload(userId, productId))) error("Não foi possível salvar o favorito.")
        !exists
    }

    suspend fun loadPoints(userId: String): PointBalance? {
        if (!configured || userId.isBlank()) return null
        return runCatching { getTable<PointBalance>("user_points", mapOf("select" to "balance,updated_at", "user_id" to "eq.$userId", "limit" to "1")).firstOrNull() }.getOrNull()
    }

    suspend fun loadPointTransactions(userId: String): List<PointTransaction> {
        if (!configured || userId.isBlank()) return emptyList()
        return runCatching { getTable<PointTransaction>("point_transactions", mapOf("select" to "id,delta,reason,ref_id,created_at", "user_id" to "eq.$userId", "order" to "created_at.desc", "limit" to "100")) }.getOrElse { emptyList() }
    }

    suspend fun loadStore(slug: String): Store? {
        if (!configured || slug.isBlank()) return null
        return runCatching { getTable<Store>("stores", mapOf("select" to "id,name,slug,description,logo_url,banner_url,owner_id,is_verified,rating_avg,rating_count", "slug" to "eq.$slug", "is_active" to "eq.true", "limit" to "1")).firstOrNull() }.getOrNull()
    }

    suspend fun loadStoreProducts(storeId: String): List<Product> {
        if (!configured || storeId.isBlank()) return emptyList()
        return runCatching { getTable<Product>("products", mapOf("select" to "id,title,price,currency,image_url,old_price,discount_percentage,free_shipping,affiliate_url,original_affiliate_url,store_id", "store_id" to "eq.$storeId", "order" to "created_at.desc", "limit" to "100")) }.getOrElse { emptyList() }
    }

    suspend fun loadProductOffers(productId: String): List<ProductOffer> {
        if (!configured || productId.isBlank()) return emptyList()
        return runCatching { getTable<ProductOffer>("product_offers", mapOf("select" to "id,store,url,price,currency", "product_id" to "eq.$productId", "order" to "price.asc")) }.getOrElse { emptyList() }
    }

    suspend fun loadPriceHistory(productId: String): List<PricePoint> {
        if (!configured || productId.isBlank()) return emptyList()
        return runCatching { getTable<PricePoint>("price_history", mapOf("select" to "price,recorded_at", "product_id" to "eq.$productId", "order" to "recorded_at.desc", "limit" to "30")) }.getOrElse { emptyList() }
    }

    suspend fun loadPlans(): List<SubscriptionPlan> {
        if (!configured) return bundledContent.plans
        return runCatching { getTable<SubscriptionPlan>("subscription_plans", mapOf("select" to "id,code,name,price_brl,slots,tier,duration_days,is_active,benefits", "is_active" to "eq.true", "order" to "sort_order.asc")) }
            .getOrElse { emptyList() }
            .ifEmpty { bundledContent.plans }
    }

    suspend fun loadPlanFeatures(): List<PlanFeature> {
        if (!configured) return bundledContent.planFeatures
        return runCatching {
            getTable<PlanFeature>("plan_features", mapOf(
                "select" to "key,name,min_tier,limit_value,limit_period,sort_order,is_active",
                "is_active" to "eq.true",
                "order" to "sort_order.asc",
            ))
        }.getOrElse { emptyList() }.ifEmpty { bundledContent.planFeatures }
    }

    suspend fun listProductComments(productId: String): List<ProductComment> {
        if (!configured || productId.isBlank()) return emptyList()
        return runCatching {
            val comments = getTable<ProductComment>(
                "product_comments",
                mapOf(
                    "select" to "id,product_id,user_id,content,parent_id,likes_count,is_promoted,created_at",
                    "product_id" to "eq.$productId",
                    "order" to "created_at.desc",
                    "limit" to "100",
                ),
            )
            val userIds = comments.map(ProductComment::userId).distinct()
            if (userIds.isEmpty()) return@runCatching comments
            val profiles = getTable<Profile>(
                "profiles_public",
                mapOf(
                    "select" to "id,display_name,avatar_url,bio,followers_count,following_count",
                    "id" to "in.(${userIds.joinToString(",")})",
                ),
            ).associateBy(Profile::id)
            comments.map { it.copy(profile = profiles[it.userId]) }
        }.getOrElse { emptyList() }
    }

    suspend fun addProductComment(userId: String, productId: String, content: String, parentId: String? = null): Boolean {
        if (content.isBlank()) return false
        return postTable("product_comments", ProductCommentInsert(productId, userId, content, parentId))
    }

    suspend fun listVideoComments(videoId: String): List<VideoComment> {
        if (!configured || videoId.isBlank()) return emptyList()
        return runCatching {
            val comments = getTable<VideoComment>(
                "video_comments",
                mapOf(
                    "select" to "id,video_id,user_id,content,parent_id,created_at",
                    "video_id" to "eq.$videoId",
                    "order" to "created_at.asc",
                    "limit" to "200",
                ),
            )
            val userIds = comments.map(VideoComment::userId).distinct()
            if (userIds.isEmpty()) return@runCatching comments
            val profiles = runCatching {
                getTable<Profile>(
                    "profiles_public",
                    mapOf(
                        "select" to "id,display_name,avatar_url,bio,verification_type,is_admin,followers_count,following_count",
                        "id" to "in.(${userIds.joinToString(",")})",
                    ),
                ).associateBy(Profile::id)
            }.getOrElse { emptyMap() }
            comments.map { it.copy(profile = profiles[it.userId]) }
        }.getOrElse { emptyList() }
    }

    suspend fun addVideoComment(userId: String, videoId: String, content: String, parentId: String? = null): Boolean {
        if (content.isBlank()) return false
        return postTable("video_comments", VideoCommentInsert(videoId, userId, content, parentId))
    }

    suspend fun deleteOwnVideoComment(commentId: String): Boolean {
        val userId = session?.user?.id ?: return false
        if (commentId.isBlank()) return false
        return deleteTable(
            "video_comments",
            mapOf("id" to "eq.$commentId", "user_id" to "eq.$userId"),
        )
    }

    suspend fun toggleVideoLike(userId: String, videoId: String): Result<Boolean> = runCatching {
        val exists = getTable<VideoLikeRow>("video_likes", mapOf("select" to "video_id", "user_id" to "eq.$userId", "video_id" to "eq.$videoId", "limit" to "1")).isNotEmpty()
        val changed = if (exists) {
            deleteTable("video_likes", mapOf("user_id" to "eq.$userId", "video_id" to "eq.$videoId"))
        } else {
            postTable("video_likes", mapOf("user_id" to userId, "video_id" to videoId))
        }
        if (!changed) error("Não foi possível atualizar a curtida.")
        !exists
    }

    suspend fun loadLikedVideoIds(userId: String): Set<String> {
        if (!configured || userId.isBlank()) return emptySet()
        return runCatching {
            getAllTable<VideoLikeRow>(
                "video_likes",
                mapOf("select" to "video_id", "user_id" to "eq.$userId"),
                pageSize = 500,
            ).map(VideoLikeRow::videoId).toSet()
        }.getOrElse { emptySet() }
    }

    suspend fun loadSavedVideoIds(userId: String): Set<String> {
        if (!configured || userId.isBlank()) return emptySet()
        return runCatching {
            getAllTable<VideoLikeRow>(
                "video_saves",
                mapOf("select" to "video_id", "user_id" to "eq.$userId"),
                pageSize = 500,
            ).map(VideoLikeRow::videoId).toSet()
        }.getOrElse { emptySet() }
    }

    suspend fun toggleVideoSave(userId: String, videoId: String): Result<Boolean> = runCatching {
        val exists = getTable<VideoLikeRow>(
            "video_saves",
            mapOf(
                "select" to "video_id",
                "user_id" to "eq.$userId",
                "video_id" to "eq.$videoId",
                "limit" to "1",
            ),
        ).isNotEmpty()
        val changed = if (exists) {
            deleteTable("video_saves", mapOf("user_id" to "eq.$userId", "video_id" to "eq.$videoId"))
        } else {
            postTable("video_saves", mapOf("user_id" to userId, "video_id" to videoId))
        }
        if (!changed) error("Não foi possível atualizar os salvos.")
        !exists
    }

    suspend fun recordVideoView(videoId: String): Boolean {
        if (!configured || videoId.isBlank()) return false
        return postSocialEvent(
            "video_view_events",
            VideoViewEventInsert(videoId = videoId, userId = session?.user?.id),
        )
    }

    suspend fun recordVideoShare(videoId: String): Boolean {
        if (!configured || videoId.isBlank()) return false
        return postSocialEvent(
            "video_shares",
            VideoShareEventInsert(videoId = videoId, userId = session?.user?.id),
        )
    }

    fun loadVideoDraft(userId: String): VideoDraftSnapshot? {
        if (userId.isBlank()) return null
        val raw = videoDraftPreferences.getString("draft_$userId", null) ?: return null
        return runCatching { wireJson.decodeFromString<VideoDraftSnapshot>(raw) }.getOrNull()
    }

    fun saveVideoDraft(userId: String, draft: VideoDraftSnapshot): Boolean {
        if (userId.isBlank() || draft.videoUrl.isBlank()) return false
        return runCatching {
            videoDraftPreferences.edit()
                .putString("draft_$userId", wireJson.encodeToString(draft))
                .commit()
        }.getOrDefault(false)
    }

    fun clearVideoDraft(userId: String): Boolean {
        if (userId.isBlank()) return false
        return videoDraftPreferences.edit().remove("draft_$userId").commit()
    }

    @Synchronized
    fun nextVideoFeedVisitToken(): Long {
        val current = videoFeedPreferences.getLong("visit_token", 0L)
        val next = if (current == Long.MAX_VALUE) 1L else current + 1L
        videoFeedPreferences.edit().putLong("visit_token", next).apply()
        return next
    }

    suspend fun publishVideo(request: SocialVideoInsert): Result<String> = runCatching {
        val response = client.post("$supabaseUrl/rest/v1/social_videos") {
            header("apikey", anonKey)
            session?.accessToken?.let { bearerAuth(it) }
            header("Content-Type", "application/json")
            header("Prefer", "return=representation")
            url.parameters.append("select", "id,video_url")
            setBody(wireJson.encodeToString(request))
        }
        val responseBody = response.bodyAsText()
        if (response.status.value !in 200..299) {
            error("Não foi possível criar a publicação.")
        }
        wireJson.decodeFromString<List<SocialVideo>>(responseBody)
            .firstOrNull()
            ?.id
            ?.takeIf(String::isNotBlank)
            ?: error("O servidor não devolveu o vídeo recém-publicado.")
    }

    suspend fun deleteOwnVideo(videoId: String): Boolean {
        val userId = session?.user?.id ?: return false
        if (videoId.isBlank()) return false
        return deleteTable(
            "social_videos",
            mapOf("id" to "eq.$videoId", "user_id" to "eq.$userId"),
        )
    }

    suspend fun reportVideo(videoId: String, reportedUserId: String, reason: String): Boolean {
        val reporterId = session?.user?.id ?: return false
        if (videoId.isBlank() || reportedUserId.isBlank() || reporterId == reportedUserId) return false
        return postTable(
            "user_reports",
            mapOf(
                "reporter_id" to reporterId,
                "reported_user_id" to reportedUserId,
                "reason" to "video:$videoId:${reason.trim().take(240)}",
                "status" to "pending",
            ),
        )
    }

    suspend fun reportVideoComment(
        commentId: String,
        reportedUserId: String,
        reason: String,
    ): Boolean {
        val reporterId = session?.user?.id ?: return false
        if (commentId.isBlank() || reportedUserId.isBlank() || reporterId == reportedUserId) return false
        return postTable(
            "user_reports",
            mapOf(
                "reporter_id" to reporterId,
                "reported_user_id" to reportedUserId,
                "reason" to "comment:$commentId:${reason.trim().take(240)}",
                "status" to "pending",
            ),
        )
    }

    suspend fun blockUser(targetUserId: String): Boolean {
        val userId = session?.user?.id ?: return false
        val token = session?.accessToken ?: return false
        if (targetUserId.isBlank() || targetUserId == userId) return false
        val response = client.post("$supabaseUrl/rest/v1/rpc/block_user") {
            header("apikey", anonKey)
            bearerAuth(token)
            header("Content-Type", "application/json")
            setBody(mapOf("target_user_id" to targetUserId))
        }
        return response.status.value in 200..299
    }

    suspend fun recordProductClick(userId: String?, productId: String, source: String = "android"): Boolean {
        if (!configured) return false
        val payload = mapOf("user_id" to userId, "product_id" to productId, "source" to source)
        return postTable("product_clicks", payload)
    }

    suspend fun requestPasswordReset(email: String): Boolean {
        if (!configured || email.isBlank()) return false
        val response = client.post("$supabaseUrl/auth/v1/recover") {
            header("apikey", anonKey)
            header("Content-Type", "application/json")
            setBody(mapOf("email" to email))
        }
        return response.status.value in 200..299
    }

    suspend fun updatePassword(password: String): Boolean {
        val token = session?.accessToken ?: return false
        val response = client.post("$supabaseUrl/auth/v1/user") {
            header("apikey", anonKey)
            bearerAuth(token)
            header("Content-Type", "application/json")
            setBody(AuthUserUpdateRequest(password = password))
        }
        return response.status.value in 200..299
    }

    suspend fun updateProfile(userId: String, profile: ProfileUpdatePayload): Boolean {
        if (!configured || userId.isBlank()) return false
        return patchTable("profiles", profile, mapOf("id" to "eq.$userId"))
    }

    suspend fun loadProfile(userId: String): Profile? {
        if (!configured || userId.isBlank()) return null
        return runCatching { getTable<Profile>("profiles_public", mapOf("select" to "id,display_name,avatar_url,bio,verification_type,is_admin,followers_count,following_count", "id" to "eq.$userId", "limit" to "1")).firstOrNull() }.getOrNull()
    }

    suspend fun loadAdminData(): Result<AdminResponse> = runCatching {
        val token = session?.accessToken ?: error("Sessão administrativa ausente.")
        val response = client.get("${BuildConfig.API_BASE_URL.trimEnd('/')}/api/mobile/admin") { bearerAuth(token) }
        val body = response.body<AdminResponse>()
        if (response.status.value !in 200..299 || !body.ok) error(body.error ?: "Acesso administrativo negado.")
        body
    }

    suspend fun adminAction(request: AdminActionRequest): Result<Boolean> = runCatching {
        val token = session?.accessToken ?: error("Sessão administrativa ausente.")
        val response = client.post("${BuildConfig.API_BASE_URL.trimEnd('/')}/api/mobile/admin") { bearerAuth(token); header("Content-Type", "application/json"); setBody(request) }
        val body = response.body<AdminResponse>()
        if (response.status.value !in 200..299 || !body.ok) error(body.error ?: "Ação administrativa rejeitada.")
        true
    }

    suspend fun isAdmin(userId: String): Boolean {
        if (!configured || userId.isBlank()) return false
        return runCatching { getTable<UserRole>("user_roles", mapOf("select" to "user_id,role", "user_id" to "eq.$userId", "role" to "eq.admin", "limit" to "1")).isNotEmpty() }.getOrDefault(false)
    }

    /**
     * Mesma autoridade usada pelo site para VIP: inclui plano ativo, expiração
     * e os papéis admin/editor. O Android não inventa regras locais.
     */
    suspend fun loadEffectiveTier(userId: String): Int {
        val token = session?.accessToken
        if (!configured || userId.isBlank() || token.isNullOrBlank()) return 0
        return runCatching {
            val response = client.post("$supabaseUrl/rest/v1/rpc/effective_tier") {
                header("apikey", anonKey)
                bearerAuth(token)
                header("Content-Type", "application/json")
                setBody(mapOf("_user_id" to userId))
            }
            if (response.status.value !in 200..299) error("Não foi possível validar o acesso VIP.")
            response.body<Int>().coerceAtLeast(0)
        }.getOrDefault(0)
    }

    suspend fun loadNotifications(userId: String): List<NotificationItem> {
        if (!configured || userId.isBlank()) return emptyList()
        return runCatching {
            val notifications = getTable<NotificationItem>("notifications", mapOf(
                "select" to "id,user_id,title,body,type,link,product_id,read_at,created_at,is_system_protected,actor_id,count",
                "or" to "(user_id.eq.$userId,user_id.is.null)",
                "order" to "created_at.desc",
                "limit" to "80",
            ))
            val broadcastIds = notifications
                .filter { it.isBroadcast }
                .map { it.id }
            val states = if (broadcastIds.isEmpty()) {
                emptyList()
            } else {
                getTable<NotificationUserState>("notification_user_states", mapOf(
                    "select" to "notification_id,read_at,dismissed_at",
                    "user_id" to "eq.$userId",
                    "notification_id" to "in.(${broadcastIds.joinToString(",")})",
                ))
            }.associateBy(NotificationUserState::notificationId)

            notifications.mapNotNull { notification ->
                if (!notification.isBroadcast) return@mapNotNull notification
                val state = states[notification.id]
                if (!state?.dismissedAt.isNullOrBlank()) return@mapNotNull null
                notification.copy(readAt = state?.readAt ?: notification.readAt)
            }
        }.getOrElse { emptyList() }
    }

    suspend fun loadNotificationPreferences(userId: String): NotificationPreferences? {
        if (!configured || userId.isBlank()) return null
        return runCatching {
            getTable<NotificationPreferences>("notification_preferences", mapOf(
                "select" to "allow_promo,allow_price_alerts",
                "user_id" to "eq.$userId",
                "limit" to "1",
            )).firstOrNull()
        }.getOrNull()
    }

    suspend fun registerPushToken(userId: String, token: String): Boolean {
        val accessToken = session?.accessToken
        if (!configured || userId.isBlank() || token.isBlank() || accessToken.isNullOrBlank()) {
            return false
        }
        if (session?.user?.id != userId) return false

        val response = client.post("$supabaseUrl/rest/v1/rpc/register_push_token") {
            header("apikey", anonKey)
            bearerAuth(accessToken)
            header("Content-Type", "application/json")
            setBody(
                mapOf(
                    "_token" to token,
                    "_platform" to "android",
                    "_user_agent" to "AfiliShop Android",
                ),
            )
        }
        if (response.status.value !in 200..299) return false
        return response.bodyAsText().trim().lowercase() != "false"
    }

    suspend fun updateNotificationPreferences(userId: String, allowPromo: Boolean, allowPriceAlerts: Boolean): Boolean {
        if (!configured || userId.isBlank()) return false
        return upsertTable(
            "notification_preferences",
            NotificationPreferencesPayload(userId, allowPromo, allowPriceAlerts),
            onConflict = "user_id",
        )
    }

    suspend fun markNotificationRead(userId: String, notification: NotificationItem): Boolean {
        if (!configured || userId.isBlank() || notification.id.isBlank()) return false
        val now = Instant.now().toString()
        return if (notification.isBroadcast) {
            upsertTable(
                "notification_user_states",
                NotificationUserStatePayload(notification.id, userId, readAt = now),
                onConflict = "notification_id,user_id",
            )
        } else {
            patchTable(
                "notifications",
                NotificationReadUpdate(now),
                mapOf("id" to "eq.${notification.id}", "user_id" to "eq.$userId"),
            )
        }
    }

    suspend fun markAllNotificationsRead(userId: String, notifications: List<NotificationItem>): Boolean {
        if (!configured || userId.isBlank()) return false
        val now = Instant.now().toString()
        val personalIds = notifications
            .filter { !it.isBroadcast && !it.isRead }
            .map { it.id }
        val broadcastIds = notifications
            .filter { it.isBroadcast && !it.isRead }
            .map { it.id }
        val personalOk = personalIds.isEmpty() || patchTable(
            "notifications",
            NotificationReadUpdate(now),
            mapOf(
                "id" to "in.(${personalIds.joinToString(",")})",
                "user_id" to "eq.$userId",
            ),
        )
        val broadcastOk = broadcastIds.isEmpty() || upsertTable(
            "notification_user_states",
            broadcastIds.map { NotificationUserStatePayload(it, userId, readAt = now) },
            onConflict = "notification_id,user_id",
        )
        return personalOk && broadcastOk
    }

    suspend fun deleteNotification(userId: String, notification: NotificationItem): Boolean {
        if (!configured || userId.isBlank() || notification.id.isBlank() || notification.isSystemProtected) {
            return false
        }
        if (!notification.isBroadcast) {
            return deleteTable(
                "notifications",
                mapOf(
                    "user_id" to "eq.$userId",
                    "id" to "eq.${notification.id}",
                    "is_system_protected" to "eq.false",
                ),
            )
        }
        val now = Instant.now().toString()
        return upsertTable(
            "notification_user_states",
            NotificationUserStatePayload(
                notificationId = notification.id,
                userId = userId,
                readAt = notification.readAt ?: now,
                dismissedAt = now,
            ),
            onConflict = "notification_id,user_id",
        )
    }

    suspend fun deletePushToken(userId: String, token: String): Boolean {
        if (!configured || userId.isBlank() || token.isBlank()) return false
        return deleteTable(
            "user_push_tokens",
            mapOf("user_id" to "eq.$userId", "token" to "eq.$token"),
        )
    }

    suspend fun uploadObject(bucket: String, path: String, contentUri: Uri, contentType: String): String? {
        if (!configured || bucket.isBlank() || path.isBlank()) return null
        val resolvedContentType = runCatching { ContentType.parse(contentType) }
            .getOrDefault(ContentType.Application.OctetStream)
        val objectLength = runCatching {
            appContext.contentResolver.openAssetFileDescriptor(contentUri, "r")
                ?.use { descriptor -> descriptor.length.takeIf { it >= 0 } }
        }.getOrNull()
        val response = client.post("$supabaseUrl/storage/v1/object/$bucket/$path") {
            header("apikey", anonKey)
            session?.accessToken?.let { bearerAuth(it) }
            header("x-upsert", "false")
            timeout {
                requestTimeoutMillis = 5 * 60_000
                socketTimeoutMillis = 5 * 60_000
            }
            setBody(
                object : OutgoingContent.ReadChannelContent() {
                    override val contentType: ContentType = resolvedContentType
                    override val contentLength: Long? = objectLength

                    override fun readFrom(): ByteReadChannel {
                        val stream = appContext.contentResolver.openInputStream(contentUri)
                            ?: error("Não foi possível abrir a mídia selecionada.")
                        return stream.toByteReadChannel()
                    }
                },
            )
        }
        return if (response.status.value in 200..299) "$supabaseUrl/storage/v1/object/public/$bucket/$path" else null
    }

    suspend fun deleteStorageObject(bucket: String, path: String): Boolean {
        if (!configured || bucket.isBlank() || path.isBlank()) return false
        return runCatching {
            val response = client.delete("$supabaseUrl/storage/v1/object/$bucket/$path") {
                header("apikey", anonKey)
                session?.accessToken?.let { bearerAuth(it) }
            }
            response.status.value in 200..299 || response.status == HttpStatusCode.NotFound
        }.getOrDefault(false)
    }

    suspend fun startConversation(targetUserId: String): Result<String> = runCatching {
        require(configured && targetUserId.isNotBlank()) { "Conversa inválida." }
        require(session?.user?.id != targetUserId) { "Você não pode enviar mensagem para si mesmo." }
        val token = session?.accessToken ?: error("Entre para enviar mensagem.")
        val response = client.post("$supabaseUrl/rest/v1/rpc/start_conversation") {
            header("apikey", anonKey)
            bearerAuth(token)
            header("Content-Type", "application/json")
            setBody(mapOf("target_user_id" to targetUserId))
        }
        if (response.status.value !in 200..299) {
            error("Não foi possível iniciar a conversa.")
        }
        response.bodyAsText().trim().removeSurrounding("\"").also {
            require(it.isNotBlank()) { "Conversa não criada." }
        }
    }

    suspend fun listConversations(userId: String): List<Conversation> {
        if (!configured || userId.isBlank()) return emptyList()
        return runCatching {
            val a = getTable<Conversation>("conversations", mapOf("select" to "id,user_a,user_b,status,last_message_preview,last_message_at", "user_a" to "eq.$userId", "order" to "last_message_at.desc", "limit" to "50"))
            val b = getTable<Conversation>("conversations", mapOf("select" to "id,user_a,user_b,status,last_message_preview,last_message_at", "user_b" to "eq.$userId", "order" to "last_message_at.desc", "limit" to "50"))
            (a + b).distinctBy { it.id }.sortedByDescending { it.lastMessageAt.orEmpty() }
        }.getOrElse { emptyList() }
    }

    suspend fun listMessages(conversationId: String): List<ChatMessage> {
        if (!configured || conversationId.isBlank()) return emptyList()
        return runCatching {
            getTable<ChatMessage>("messages", mapOf("select" to "id,conversation_id,sender_id,content,media_url,created_at,is_flagged", "conversation_id" to "eq.$conversationId", "order" to "created_at.asc", "limit" to "200"))
        }.getOrElse { emptyList() }
    }

    suspend fun sendMessage(conversationId: String, senderId: String, content: String): Boolean {
        if (!configured || conversationId.isBlank() || senderId.isBlank() || content.isBlank()) return false
        return postTable("messages", ChatMessageInsert(conversationId, senderId, content))
    }

    suspend fun listLiveRooms(): List<LiveRoom> {
        if (!configured) return emptyList()
        return runCatching { getTable<LiveRoom>("lives", mapOf("select" to "id,title,host_id,is_live,started_at,ended_at,channel,cover_url,viewers_count,peak_viewers", "is_live" to "eq.true", "order" to "started_at.desc", "limit" to "40")) }.getOrElse { emptyList() }
    }

    suspend fun listLiveGifts(): List<LiveGift> {
        if (!configured) return emptyList()
        return runCatching { getTable<LiveGift>("live_gifts", mapOf("select" to "id,name,emoji,image_url,cost_points,is_active", "is_active" to "eq.true", "order" to "sort_order.asc", "limit" to "60")) }.getOrElse { emptyList() }
    }

    private suspend fun liveAction(request: LiveActionRequest): Result<LiveActionResponse> = runCatching {
        require(session?.accessToken != null) { "Entre para usar as lives." }
        val response = client.post("${BuildConfig.API_BASE_URL.trimEnd('/')}/api/mobile/lives") {
            header("Content-Type", "application/json")
            session?.accessToken?.let { bearerAuth(it) }
            setBody(request)
        }
        val body = response.body<LiveActionResponse>()
        if (response.status.value !in 200..299 || !body.ok) error(body.error ?: "Não foi possível executar a ação da live.")
        body
    }

    suspend fun startLive(title: String, coverUrl: String? = null): Result<LiveActionResponse> = liveAction(LiveActionRequest("start", title = title, coverUrl = coverUrl))
    suspend fun joinLive(liveId: String): Result<LiveActionResponse> = liveAction(LiveActionRequest("join", liveId = liveId))
    suspend fun leaveLive(liveId: String): Result<Boolean> = liveAction(LiveActionRequest("leave", liveId = liveId)).map { true }
    suspend fun endLive(liveId: String): Result<Boolean> = liveAction(LiveActionRequest("end", liveId = liveId)).map { true }
    suspend fun sendLiveGift(liveId: String, giftId: String, quantity: Int): Result<Boolean> = liveAction(LiveActionRequest("send-gift", liveId = liveId, giftId = giftId, quantity = quantity)).map { true }

    suspend fun activatePlayBilling(sku: String, purchaseToken: String): Result<String> = runCatching {
        val token = session?.accessToken ?: error("Faça login para ativar o plano VIP.")
        val response = client.post("${BuildConfig.API_BASE_URL.trimEnd('/')}/api/mobile/billing/activate") {
            header("Authorization", "Bearer $token")
            header("Content-Type", "application/json")
            setBody(Json.encodeToString(PlayBillingActivationRequest(sku, purchaseToken)))
        }
        if (response.status.value !in 200..299) error(response.bodyAsText().ifBlank { "Falha ao ativar o plano VIP." })
        response.bodyAsText()
    }

    suspend fun loadSubscription(userId: String): UserSubscription? {
        if (!configured || userId.isBlank()) return null
        return runCatching { getTable<UserSubscription>("user_subscriptions", mapOf("select" to "tier,status,plan_id,expires_at,slots_total,slots_used", "user_id" to "eq.$userId", "limit" to "1")).firstOrNull() }.getOrNull()
    }

    suspend fun loadSponsoredRotation(): Result<SponsoredResponse> = sponsoredGet("rotation")

    suspend fun loadSponsoredAdvertiser(): Result<SponsoredResponse> {
        val serverResponse = sponsoredGet("advertiser", true)
        if (serverResponse.isSuccess) return serverResponse

        // A vitrine publicada pode levar alguns minutos para receber uma rota nova.
        // A seleção continua útil nesse intervalo buscando somente produtos da
        // sessão autenticada. Checkout, preço e ativação seguem obrigatoriamente
        // pelo servidor; este fallback nunca cria campanha nem confirma pagamento.
        return runCatching {
            val userId = session?.user?.id ?: error("Entre para acessar seus produtos.")
            require(configured) { "O catálogo ainda não está configurado neste aplicativo." }

            val (premium, catalog) = coroutineScope {
                val premiumRequest = async {
                    getAllTable<PremiumProductRow>(
                        "ml_products",
                        mapOf(
                            "select" to "id,ml_item_id,affiliate_link,original_affiliate_url,title,current_price,original_price,discount_percentage,thumbnail,images,user_id,availability",
                            "user_id" to "eq.$userId",
                            "availability" to "eq.true",
                            "order" to "created_at.desc",
                        ),
                        pageSize = 100,
                    )
                }
                val catalogRequest = async {
                    getAllTable<Product>(
                        "products",
                        mapOf(
                            "select" to "id,title,price,currency,image_url,old_price,discount_percentage,free_shipping,affiliate_url,original_affiliate_url,priority_tier,category_id,created_at",
                            "created_by" to "eq.$userId",
                            "order" to "created_at.desc",
                        ),
                        pageSize = 100,
                    )
                }
                premiumRequest.await() to catalogRequest.await()
            }

            val products = (
                premium.map(PremiumProductRow::toProduct) + catalog
            ).distinctBy { product -> "${product.source}:${product.id}" }
                .map { product ->
                    SponsoredProduct(
                        id = product.id,
                        source = if (product.source == "vip") "ml_products" else "products",
                        title = product.title,
                        price = product.price,
                        imageUrl = product.imageUrl ?: product.images.firstOrNull(),
                        affiliateUrl = product.affiliateUrl,
                        originalAffiliateUrl = product.originalAffiliateUrl,
                        discountPercentage = product.discountPercentage,
                    )
                }

            SponsoredResponse(
                ok = true,
                plans = sponsoredFallbackPlans(),
                settings = SponsoredSettings(maxActive = 5, rotationSeconds = 8),
                products = products,
            )
        }.recoverCatching {
            throw IllegalStateException(
                "Não foi possível carregar seus produtos agora. Verifique a conexão e tente novamente.",
                serverResponse.exceptionOrNull(),
            )
        }
    }

    suspend fun loadSponsoredAdmin(): Result<SponsoredResponse> = sponsoredGet("admin", true)

    suspend fun createSponsoredCheckout(
        productSource: String,
        productId: String,
        planCode: String,
        scheduledAt: String,
        idempotencyKey: String,
    ): Result<SponsoredResponse> = sponsoredPost(
        SponsoredRequest(
            action = "create_checkout",
            productSource = productSource,
            productId = productId,
            planCode = planCode,
            scheduledAt = scheduledAt,
            idempotencyKey = idempotencyKey,
        ),
        authenticated = true,
    )

    suspend fun activateSponsoredPurchase(
        campaignId: String,
        productId: String,
        purchaseToken: String,
    ): Result<SponsoredResponse> = sponsoredPost(
        SponsoredRequest(
            action = "activate_purchase",
            campaignId = campaignId,
            purchaseProductId = productId,
            purchaseToken = purchaseToken,
        ),
        authenticated = true,
    )

    suspend fun recordSponsoredEvent(campaignId: String, eventType: String): Boolean {
        val sessionKey = sponsoredPreferences.getString("session_key", null)
            ?: java.util.UUID.randomUUID().toString().also {
                sponsoredPreferences.edit().putString("session_key", it).apply()
            }
        return sponsoredPost(
            SponsoredRequest(
                action = "event",
                campaignId = campaignId,
                eventType = eventType,
                sessionKey = sessionKey,
            ),
            authenticated = false,
        ).isSuccess
    }

    suspend fun adminSponsoredAction(request: SponsoredRequest): Result<SponsoredResponse> =
        sponsoredPost(request.copy(action = "admin"), authenticated = true)

    private suspend fun sponsoredGet(
        scope: String,
        authenticated: Boolean = false,
    ): Result<SponsoredResponse> = runCatching {
        val token = session?.accessToken
        if (authenticated && token.isNullOrBlank()) error("Entre para acessar os anúncios.")
        val response = client.get("${BuildConfig.API_BASE_URL.trimEnd('/')}/api/mobile/sponsored-ads") {
            header("Accept", "application/json")
            url.parameters.append("scope", scope)
            token?.let { bearerAuth(it) }
        }
        val rawBody = response.bodyAsText()
        val body = runCatching { wireJson.decodeFromString<SponsoredResponse>(rawBody) }
            .getOrElse {
                error("O serviço de anúncios ainda está sendo atualizado. Seus produtos serão carregados diretamente da conta.")
            }
        if (response.status.value !in 200..299 || !body.ok) {
            error(body.message ?: body.error ?: "Não foi possível carregar os anúncios.")
        }
        body
    }

    private suspend fun sponsoredPost(
        request: SponsoredRequest,
        authenticated: Boolean,
    ): Result<SponsoredResponse> = runCatching {
        val token = session?.accessToken
        if (authenticated && token.isNullOrBlank()) error("Entre para continuar.")
        val response = client.post("${BuildConfig.API_BASE_URL.trimEnd('/')}/api/mobile/sponsored-ads") {
            header("Content-Type", "application/json")
            token?.let { bearerAuth(it) }
            setBody(request)
        }
        val rawBody = response.bodyAsText()
        val body = runCatching { wireJson.decodeFromString<SponsoredResponse>(rawBody) }
            .getOrElse {
                error("O pagamento patrocinado ainda não está disponível neste servidor.")
            }
        if (response.status.value !in 200..299 || !body.ok) {
            error(body.message ?: body.error ?: "A operação do anúncio foi rejeitada.")
        }
        body
    }

    private suspend fun deleteTable(table: String, params: Map<String, String>): Boolean {
        val response = client.delete("$supabaseUrl/rest/v1/$table") {
            header("apikey", anonKey)
            session?.accessToken?.let { bearerAuth(it) }
            header("Prefer", "return=minimal")
            params.forEach { (key, value) -> url.parameters.append(key, value) }
        }
        return response.status.value in 200..299
    }

    private suspend inline fun <reified T> patchTable(table: String, payload: T, params: Map<String, String>): Boolean {
        val response = client.patch("$supabaseUrl/rest/v1/$table") {
            header("apikey", anonKey)
            session?.accessToken?.let { bearerAuth(it) }
            header("Content-Type", "application/json")
            header("Prefer", "return=minimal")
            params.forEach { (key, value) -> url.parameters.append(key, value) }
            setBody(wireJson.encodeToString(payload))
        }
        return response.status.value in 200..299
    }

    private suspend inline fun <reified T> postTable(table: String, payload: T, onConflict: String? = null): Boolean {
        val response = client.post("$supabaseUrl/rest/v1/$table") {
            header("apikey", anonKey)
            session?.accessToken?.let { bearerAuth(it) }
            header("Content-Type", "application/json")
            header("Prefer", if (onConflict == null) "return=minimal" else "resolution=merge-duplicates,return=minimal")
            onConflict?.let { url.parameters.append("on_conflict", it) }
            setBody(wireJson.encodeToString(payload))
        }
        return response.status.value in 200..299
    }

    private suspend inline fun <reified T> postSocialEvent(table: String, payload: T): Boolean {
        val response = client.post("$supabaseUrl/rest/v1/$table") {
            header("apikey", anonKey)
            bearerAuth(session?.accessToken ?: anonKey)
            header("Content-Type", "application/json")
            header("Prefer", "return=minimal")
            setBody(wireJson.encodeToString(payload))
        }
        return response.status.value in 200..299
    }

    private suspend inline fun <reified T> upsertTable(table: String, payload: T, onConflict: String): Boolean = postTable(table, payload, onConflict)

    private fun parsePresentation(
        siteRows: List<JsonObject>,
        contentRows: List<JsonObject>,
    ): SitePresentation {
        fun settings(rows: List<JsonObject>): Map<String, JsonElement> = rows.mapNotNull { row ->
            val key = row["key"]?.asString() ?: return@mapNotNull null
            row["value"]?.let { key to it }
        }.toMap()

        val site = settings(siteRows)
        val content = settings(contentRows)
        val branding = content["home_branding"]
        val logo = site["site_logo"]
        val appIcon = site["app_icon_url"]
        val login = site["login_config"]
        val whatsapp = site["whatsapp_config"]
        val alert = content["system_alert"]
        val welcome = content["welcome_message"]
        val whatsappNumber = whatsapp.stringFrom(
            "number", "phone", "phone_number", "whatsapp_number",
        )

        return SitePresentation(
            brandName = branding.stringFrom("brand_name", "name", "title")
                ?: "AfiliShop",
            logoUrl = logo.stringFrom("logo_url", "url", "src", "image_url")
                ?: branding.stringFrom("logo_url", "logo", "url"),
            appIconUrl = appIcon.stringFrom("app_icon_url", "icon_url", "url", "src"),
            loginBackgroundUrl = login.stringFrom(
                "background_url", "background_image", "image_url", "background", "url",
            ),
            loginTitle = login.stringFrom("title", "heading", "welcome_title"),
            loginSubtitle = login.stringFrom("subtitle", "description", "message"),
            whatsappEnabled = whatsapp.booleanFrom("enabled", "is_enabled", "active")
                ?: !whatsappNumber.isNullOrBlank(),
            whatsappNumber = whatsappNumber,
            whatsappMessage = whatsapp.stringFrom("message", "default_message", "text")
                ?: "Olá! Vim pelo aplicativo AfiliShop.",
            systemAlertEnabled = alert.booleanFrom("enabled", "is_enabled", "active", "visible")
                ?: !alert.stringFrom("message", "text", "description").isNullOrBlank(),
            systemAlertTitle = alert.stringFrom("title", "heading"),
            systemAlertMessage = alert.stringFrom("message", "text", "description", "content"),
            welcomeTitle = welcome.stringFrom("title", "heading", "message"),
            welcomeSubtitle = welcome.stringFrom("subtitle", "description", "text"),
        )
    }

    private fun parseProductBoosts(rows: List<JsonObject>): List<ProductBoost> {
        val now = Instant.now()
        return rows.mapNotNull { row ->
            if (row.booleanFrom("is_active", "active", "enabled") == false) return@mapNotNull null

            val startsAt = row.stringFrom("starts_at", "start_at")
                ?.let { runCatching { Instant.parse(it) }.getOrNull() }
            val endsAt = row.stringFrom("ends_at", "end_at", "expires_at")
                ?.let { runCatching { Instant.parse(it) }.getOrNull() }
            if (startsAt != null && startsAt.isAfter(now)) return@mapNotNull null
            if (endsAt != null && !endsAt.isAfter(now)) return@mapNotNull null

            val productId = row.stringFrom("product_id", "productId", "id")
                ?: return@mapNotNull null
            val weight = row.intFrom(
                "weight", "boost_weight", "score", "priority", "priority_weight",
            ) ?: 0
            ProductBoost(productId, weight)
        }
    }

    private fun bundledPremiumProducts(): List<Product> {
        val creators = bundledContent.profiles.associateBy { it.id }
        return bundledContent.premiumProducts.map { row ->
            row.toProduct().copy(sellerProfile = row.userId?.let(creators::get))
        }
    }

    private fun bundledHome(): HomePayload = HomePayload(
        products = bundledContent.products,
        categories = bundledContent.categories,
        banners = bundledContent.banners,
        premiumProducts = bundledPremiumProducts(),
        presentation = parsePresentation(
            bundledContent.siteSettings,
            bundledContent.contentSettings,
        ),
    )

    private fun bundledProduct(id: String): Product? =
        bundledContent.products.firstOrNull { it.id == id }
            ?: bundledPremiumProducts().firstOrNull { it.id == id }

    private fun JsonElement?.stringFrom(vararg keys: String): String? {
        val value = this ?: return null
        if (value is JsonPrimitive) return value.contentOrNull?.takeIf(String::isNotBlank)
        val objectValue = value as? JsonObject ?: return null
        return keys.firstNotNullOfOrNull { key ->
            objectValue[key]?.asString()?.takeIf(String::isNotBlank)
        }
    }

    private fun JsonElement?.booleanFrom(vararg keys: String): Boolean? {
        val value = this ?: return null
        if (value is JsonPrimitive) {
            return value.booleanOrNull ?: value.contentOrNull?.let {
                when (it.lowercase()) {
                    "1", "yes", "sim", "on" -> true
                    "0", "no", "não", "nao", "off" -> false
                    else -> null
                }
            }
        }
        val objectValue = value as? JsonObject ?: return null
        return keys.firstNotNullOfOrNull { key -> objectValue[key]?.booleanFrom() }
    }

    private fun JsonElement?.intFrom(vararg keys: String): Int? {
        val value = this ?: return null
        if (value is JsonPrimitive) return value.intOrNull ?: value.contentOrNull?.toIntOrNull()
        val objectValue = value as? JsonObject ?: return null
        return keys.firstNotNullOfOrNull { key -> objectValue[key]?.intFrom() }
    }

    private fun JsonElement.asString(): String? =
        (this as? JsonPrimitive)?.contentOrNull

    suspend fun signOut() {
        val userId = session?.user?.id
        val pushToken = PushTokenStore.current(appContext) ?: PushTokenStore.pending(appContext)
        if (!userId.isNullOrBlank() && !pushToken.isNullOrBlank()) {
            runCatching { deletePushToken(userId, pushToken) }
        }
        session = null
        sessionStore.clear()
        PushTokenStore.clear(appContext)
        oauthPreferences.edit().remove(PENDING_GOOGLE_STATE).apply()
    }

    fun close() {
        client.close()
    }

    private suspend inline fun <reified T> getAllTable(
        table: String,
        baseParams: Map<String, String>,
        pageSize: Int = 200,
    ): List<T> {
        val safePageSize = pageSize.coerceIn(1, 1_000)
        val params = baseParams - "limit" - "offset"
        val items = mutableListOf<T>()
        var offset = 0
        while (true) {
            val page = getTable<T>(
                table,
                params + mapOf(
                    "limit" to safePageSize.toString(),
                    "offset" to offset.toString(),
                ),
            )
            items += page
            if (page.size < safePageSize) break
            offset += page.size
        }
        return items
    }

    private suspend inline fun <reified T> getTable(table: String, params: Map<String, String>): List<T> {
        val response = client.get("$supabaseUrl/rest/v1/$table") {
            header("apikey", anonKey)
            bearerAuth(session?.accessToken ?: anonKey)
            params.forEach { (key, value) -> url.parameters.append(key, value) }
        }
        if (response.status.value !in 200..299) error("Supabase ${response.status.value}")
        return response.body()
    }
    private companion object {
        const val CONTENT_SNAPSHOT_ASSET = "afilishop_bootstrap.json"
        const val PENDING_GOOGLE_STATE = "pending_google_oauth_state"
    }
}

private fun sponsoredFallbackPlans(): List<SponsoredPlan> = listOf(
    SponsoredPlan("fallback-3h", "3h", "3 horas", 180, 4.90, "sponsored_3h", sortOrder = 10),
    SponsoredPlan("fallback-24h", "24h", "24 horas", 1_440, 14.90, "sponsored_24h", "Mais escolhido", sortOrder = 20),
    SponsoredPlan("fallback-3d", "3d", "3 dias", 4_320, 34.90, "sponsored_3d", sortOrder = 30),
    SponsoredPlan("fallback-7d", "7d", "7 dias", 10_080, 69.90, "sponsored_7d", "Melhor valor", sortOrder = 40),
)
