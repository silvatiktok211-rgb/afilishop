package com.afilishop.app.data

import com.afilishop.app.model.publicationCategoryRequired

import android.graphics.BitmapFactory
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import android.content.Context
import android.net.Uri
import com.afilishop.app.auth.OAuthDeepLink
import android.util.Base64
import com.afilishop.app.BuildConfig
import com.afilishop.app.data.cache.PublicContentCache
import com.afilishop.app.data.cache.PublicRefreshResult
import io.ktor.client.statement.HttpResponse
import kotlinx.coroutines.CancellationException
import com.afilishop.app.model.AuthSession
import com.afilishop.app.model.AgeAssuranceApiResponse
import com.afilishop.app.model.AgeAssuranceRow
import com.afilishop.app.model.DiditSessionResponse
import com.afilishop.app.model.PlayAgeSignalSubmission
import com.afilishop.app.model.ChatMessage
import com.afilishop.app.model.ChatMessageInsert
import com.afilishop.app.model.Conversation
import com.afilishop.app.model.CreatorVideoQualityAnalytics
import com.afilishop.app.model.CreatorBusinessAnalytics
import com.afilishop.app.model.CreatorAudienceAnalytics
import com.afilishop.app.model.LiveActionRequest
import com.afilishop.app.model.LiveActionResponse
import com.afilishop.app.model.LiveGift
import com.afilishop.app.model.*
import com.afilishop.app.model.LiveRoom
import com.afilishop.app.model.SocialLikeState
import com.afilishop.app.model.SocialUser
import com.afilishop.app.model.AdminHistoryEntry
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.realtime.broadcast
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.realtime
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.decodeRecordOrNull
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import com.afilishop.app.model.NotificationItem
import com.afilishop.app.model.NotificationPreferences
import com.afilishop.app.model.NotificationPreferencesPayload
import com.afilishop.app.model.NotificationReadUpdate
import com.afilishop.app.model.NotificationUserState
import com.afilishop.app.model.NotificationUserStatePayload
import com.afilishop.app.model.PlanFeature
import com.afilishop.app.model.AdminActionRequest
import com.afilishop.app.model.AdminBanner
import com.afilishop.app.model.AdminMonetizationSetting
import com.afilishop.app.model.AdminResponse
import com.afilishop.app.model.AdminStats
import com.afilishop.app.model.AdminUser
import com.afilishop.app.model.CommercialAccountApplication
import com.afilishop.app.model.CommercialAccountDocument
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
import com.afilishop.app.model.PhotoAlbum
import com.afilishop.app.model.Store
import com.afilishop.app.model.SubscriptionPlan
import com.afilishop.app.model.VideoComment
import com.afilishop.app.model.VideoCommentExtras
import com.afilishop.app.model.VideoCommentVote
import com.afilishop.app.model.VideoCommentInsert
import com.afilishop.app.model.VideoLikeRow
import com.afilishop.app.model.VideoCountsRow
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
import com.afilishop.app.model.HomeBannerBootstrap
import com.afilishop.app.model.Product
import com.afilishop.app.model.ProductBoost
import com.afilishop.app.model.PremiumProductRow
import com.afilishop.app.model.Profile
import com.afilishop.app.model.SitePresentation
import com.afilishop.app.model.SignInRequest
import com.afilishop.app.model.SignUpRequest
import com.afilishop.app.model.SocialVideo
import com.afilishop.app.notifications.PushTokenStore
import com.afilishop.app.notifications.VideoUploadNotificationManager
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.timeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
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
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName
import kotlinx.serialization.decodeFromString
import java.io.FilterInputStream
import java.io.InputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class HomeLoadResult(
    val home: HomePayload,
    val usingOfflineData: Boolean = false,
    val errorMessage: String? = null,
    val bannersAvailable: Boolean = true,
)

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
private data class MobileAuthRequest(
    val action: String,
    val email: String? = null,
    val password: String? = null,
    val displayName: String? = null,
    val refreshToken: String? = null,
)

@Serializable
private data class MobileAuthResponse(
    val ok: Boolean = false,
    val session: AuthSession? = null,
    val userId: String? = null,
    val requiresEmailConfirmation: Boolean = false,
    val error: String? = null,
)

@Serializable
internal data class MobileAccountSnapshot(
    val ok: Boolean = false,
    val userId: String? = null,
    val profile: Profile? = null,
    val subscription: UserSubscription? = null,
    val isAdmin: Boolean = false,
    val effectiveTier: Int = 0,
    val conversations: List<Conversation> = emptyList(),
    val notificationPreferences: NotificationPreferences = NotificationPreferences(),
    val notifications: List<NotificationItem> = emptyList(),
    val favoriteIds: List<String> = emptyList(),
    val likedVideoIds: List<String> = emptyList(),
    val savedVideoIds: List<String> = emptyList(),
    val points: PointBalance? = null,
    val pointTransactions: List<PointTransaction> = emptyList(),
    val warnings: List<String> = emptyList(),
)

@Serializable
private data class VideoShareEventInsert(
    @SerialName("video_id") val videoId: String,
    @SerialName("user_id") val userId: String? = null,
    val channel: String = "android",
)

@Serializable
private data class R2UploadUrlRequest(
    val fileName: String,
    val contentType: String,
    val sizeBytes: Long,
    val path: String,
)

@Serializable
private data class R2UploadUrlResponse(
    val uploadUrl: String,
    val playbackUrl: String,
    val objectKey: String,
)

@Serializable
private data class R2ModeratedSignedPut(val uploadUrl: String)

@Serializable
private data class R2DeleteRequest(
    val path: String,
)

private class UploadProgressInputStream(
    input: InputStream,
    private val totalBytes: Long,
    private val onProgress: (Int) -> Unit,
) : FilterInputStream(input) {
    private var bytesRead = 0L
    private var lastProgress = -1

    override fun read(): Int {
        val value = super.read()
        if (value >= 0) report(1)
        return value
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val count = super.read(buffer, offset, length)
        if (count > 0) report(count)
        return count
    }

    private fun report(count: Int) {
        bytesRead += count
        if (totalBytes <= 0L) return
        val progress = ((bytesRead * 100L) / totalBytes).toInt().coerceIn(0, 100)
        if (progress != lastProgress) {
            lastProgress = progress
            onProgress(progress)
        }
    }
}

@Serializable
private data class ProfileCoverRow(
    @SerialName("user_id") val userId: String,
    @SerialName("object_path") val objectPath: String,
    @SerialName("duration_ms") val durationMs: Long? = null,
    @SerialName("audio_enabled") val audioEnabled: Boolean = false,
)

@Serializable
private data class ProfileCoverVideoConfig(
    @SerialName("max_duration_ms") val maxDurationMs: Long,
    @SerialName("audio_enabled") val audioEnabled: Boolean = false,
)

@Serializable
private data class ProfileCoverCleanupRow(@SerialName("object_path") val objectPath: String)

@Serializable
data class AdminVideoReviewDraft(
    val id: String,
    @SerialName("video_id") val videoId: String,
    @SerialName("source_url") val sourceUrl: String,
    val labels: List<String>,
    val note: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("viewer_notice") val viewerNotice: Boolean = false,
)

@Serializable
data class AdminVideoAiCandidate(
    @SerialName("video_id") val videoId: String,
    val status: String,
    @SerialName("parecer") val report: AdminVideoAiReport,
    @SerialName("analisado_em") val analyzedAt: String,
)

@Serializable
data class AdminVideoAiReport(
    val labels: List<String> = emptyList(),
    val needsReview: Boolean = true,
    val suggestTemporaryHide: Boolean = false,
)

class AfiliShopRepository(context: Context) : LiveDataSource {
    private val appContext = context.applicationContext
    private val supabaseUrl = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val anonKey = BuildConfig.SUPABASE_ANON_KEY
    private val configured = supabaseUrl.isNotBlank() && anonKey.isNotBlank()
    private val sessionRefreshCoordinator = SessionRefreshCoordinator()
    private val sessionStore = SessionStore(appContext)
    private val agePolicyPreferences = appContext.getSharedPreferences("afilishop_age_policy", Context.MODE_PRIVATE)
    private val recordedProfileVisits = ConcurrentHashMap.newKeySet<String>()
    private val realtimeClientHolder = lazy {
        createSupabaseClient(supabaseUrl, anonKey) {
            httpEngine = io.ktor.client.engine.okhttp.OkHttp.create { config { dns(AfiliShopDns) } }
            accessToken = { sessionStore.read()?.accessToken }
            install(Realtime)
        }
    }

    fun observeDeletedVideos(): Flow<String> = flow {
        if (!configured) return@flow
        val realtime = realtimeClientHolder.value
        val channel = realtime.channel("feed-deletions-" + java.util.UUID.randomUUID())
        val changes = channel.postgresChangeFlow<PostgresAction.Delete>("public") { table = "social_videos" }
        try {
            channel.subscribe(blockUntilSubscribed = true)
            changes.collect { change ->
                change.oldRecord["id"]?.jsonPrimitive?.contentOrNull?.let { id ->
                    publicContentCache.invalidateVideos()
                    emit(id)
                }
            }
        } finally { runCatching { realtime.realtime.removeChannel(channel) } }
    }

    fun observeVideoCounts(videoId: String): Flow<VideoCountsRow> = flow {
        if (!configured || videoId.isBlank()) return@flow
        val realtime = realtimeClientHolder.value
        val channel = realtime.channel("video-counts-$videoId-${java.util.UUID.randomUUID()}")
        val updates = channel.postgresChangeFlow<PostgresAction.Update>(schema = "public") {
            table = "social_videos"
            filter("id", FilterOperator.EQ, videoId)
        }
        try {
            channel.subscribe(blockUntilSubscribed = true)
            updates.collect { action ->
                action.decodeRecordOrNull<VideoCountsRow>()?.takeIf { it.id == videoId }?.let { emit(it) }
            }
        } finally { runCatching { realtime.realtime.removeChannel(channel) } }
    }

    private suspend inline fun <reified T> socialRpc(name: String, payload: JsonObject): T {
        // Use the current token immediately. Only a real 401 pays the refresh
        // cost; social/feed events must not call /auth/v1/user before every RPC.
        val active = session ?: restoreSession()
        val response = requestWithSessionRefresh(
            active?.accessToken?.takeIf(String::isNotBlank),
            { token ->
                client.post("$supabaseUrl/rest/v1/rpc/$name") {
                    header("apikey", anonKey)
                    token?.takeIf(String::isNotBlank)?.let { bearerAuth(it) }
                    header("Content-Type", "application/json")
                    setBody(payload)
                }
            },
            ::refreshAfterUnauthorized,
        )
        requireBackendSuccess(response, name)
        return response.body()
    }

    suspend fun socialUsers(userId: String, followers: Boolean, query: String, offset: Int): List<SocialUser> =
        socialRpc("social_users_get", JsonObject(mapOf(
            "_user_id" to JsonPrimitive(userId), "_followers" to JsonPrimitive(followers),
            "_query" to JsonPrimitive(query.take(80)), "_offset" to JsonPrimitive(offset),
        )))

    suspend fun editVideoComment(id: String, content: String): Boolean =
        socialRpc<SocialModerationReceipt>("moderated_edit_social_text", socialTextEdit("video", id, content))
            .requireAccepted().accepted

    // Read only confirmed labels for the current media URL. A missing row is not a clean verdict.
    suspend fun adminConfirmedVideoLabels(videoId: String, sourceUrl: String): Set<String> {
        val userId = session?.user?.id ?: error("Administrator required")
        check(isAdmin(userId)) { "Administrator required" }
        val rows = getTable<JsonObject>("video_safety_labels", mapOf(
            "select" to "labels",
            "video_id" to "eq.$videoId",
            "source_url" to "eq.$sourceUrl",
            "limit" to "1",
        ))
        val labels = rows.singleOrNull()?.get("labels") as? JsonArray ?: return emptySet()
        return labels.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.toSet()
    }

    // SQL 05/06: private human review only, never a published label or clearance.
    suspend fun adminGetVideoReviewDraft(videoId: String, sourceUrl: String): AdminVideoReviewDraft? {
        val active = session ?: restoreSession()
        val userId = active?.user?.id ?: error("Administrator required")
        check(isAdmin(userId)) { "Administrator required" }
        val result = socialRpc<JsonElement>("admin_get_video_review_draft", JsonObject(mapOf(
            "_video_id" to JsonPrimitive(videoId),
            "_source_url" to JsonPrimitive(sourceUrl),
        )))
        if (result == JsonNull) return null
        return wireJson.decodeFromString<AdminVideoReviewDraft>(result.toString()).also {
            check(it.videoId == videoId && it.sourceUrl == sourceUrl) { "Review source changed" }
        }
    }

    suspend fun adminVideoAiCandidates(videoId: String): List<AdminVideoAiCandidate> {
        val active = session ?: restoreSession()
        val userId = active?.user?.id ?: error("Administrator required")
        check(isAdmin(userId)) { "Administrator required" }
        return socialRpc<List<AdminVideoAiCandidate>>("admin_video_ai_candidates", JsonObject(emptyMap()))
            .filter { it.videoId == videoId && it.status == "candidate" }
    }

    // Public viewer notices contain only label codes, never internal review evidence.
    suspend fun viewerVideoWarnings(videoId: String, sourceUrl: String): Set<String> {
        val response = client.post("$supabaseUrl/rest/v1/rpc/video_viewer_warnings") {
            header("apikey", anonKey)
            if (anonKey.startsWith("eyJ")) bearerAuth(anonKey)
            header("Content-Type", "application/json")
            setBody(JsonObject(mapOf(
                "_video_id" to JsonPrimitive(videoId),
                "_source_url" to JsonPrimitive(sourceUrl),
            )))
        }
        requireBackendSuccess(response, "video_viewer_warnings")
        return response.body<List<String>>().toSet()
    }

    suspend fun adminSaveVideoReviewDraft(videoId: String, sourceUrl: String,
        labels: Set<String>, hold: Boolean, note: String): String {
        val active = session ?: restoreSession()
        val userId = active?.user?.id ?: error("Administrator required")
        check(isAdmin(userId)) { "Administrator required" }
        val allowed = setOf("ai_generated", "age_18", "dangerous_activity", "sensitive_conflict")
        require(labels.all { it in allowed })
        require(note.trim().length in 5..1000)
        require(hold || "age_18" !in labels) { "Adult review requires a hold" }
        val rpc = if (hold) "admin_hold_video_review" else "admin_save_video_viewer_review"
        val id = socialRpc<JsonPrimitive>(rpc, JsonObject(mapOf(
            "_video_id" to JsonPrimitive(videoId),
            "_source_url" to JsonPrimitive(sourceUrl),
            "_labels" to JsonArray(labels.sorted().map { JsonPrimitive(it) }),
            "_note" to JsonPrimitive(note.trim()),
        ))).content
        java.util.UUID.fromString(id)
        return id
    }

    suspend fun socialSafetyViolations(): List<SocialSafetyViolation> =
        socialRpc("admin_social_text_violations", JsonObject(mapOf("_limit" to JsonPrimitive(50))))

    suspend fun reviewSocialSafety(id: String, decision: String, note: String): Boolean =
        socialRpc("admin_review_social_text", JsonObject(mapOf(
            "_event_id" to JsonPrimitive(id), "_decision" to JsonPrimitive(decision), "_note" to JsonPrimitive(note),
        )))

    suspend fun setVideoCommentLike(id: String, liked: Boolean): SocialLikeState =
        socialRpc<List<SocialLikeState>>("set_social_like", JsonObject(mapOf(
            "_kind" to JsonPrimitive("video"), "_id" to JsonPrimitive(id), "_liked" to JsonPrimitive(liked),
        ))).single()

    suspend fun setVideoCommentVote(id: String, vote: String): VideoCommentVote =
        socialRpc("set_video_comment_vote", JsonObject(mapOf(
            "_comment_id" to JsonPrimitive(id), "_vote" to JsonPrimitive(vote),
        )))

    suspend fun setVideoCommentPin(id: String, pinned: Boolean): Boolean =
        socialRpc("set_video_comment_pin", JsonObject(mapOf(
            "_comment_id" to JsonPrimitive(id), "_pinned" to JsonPrimitive(pinned),
        )))

    suspend fun setVideoCommentCreatorHeart(id: String, hearted: Boolean): Boolean =
        socialRpc("set_video_comment_creator_heart", JsonObject(mapOf(
            "_comment_id" to JsonPrimitive(id), "_hearted" to JsonPrimitive(hearted),
        )))

    suspend fun adminModerateUser(id: String, action: String, reason: String): Boolean =
        socialRpc("admin_moderate_user", JsonObject(mapOf(
            "_user_id" to JsonPrimitive(id), "_action" to JsonPrimitive(action),
            "_reason" to JsonPrimitive(reason.take(500)),
        )))

    suspend fun adminUserHistory(id: String): List<AdminHistoryEntry> =
        socialRpc("admin_user_history", JsonObject(mapOf("_user_id" to JsonPrimitive(id))))

    suspend fun recordAppActivity() {
        if (session?.user?.id == null) return
        runCatching { socialRpc<JsonElement>("app_activity", JsonObject(emptyMap())) }
    }

    private val videoUploadNotifications = VideoUploadNotificationManager(appContext)
    private val publicContentCache by lazy { PublicContentCache(appContext) }
    private val oauthPreferences = appContext.getSharedPreferences(
        "afilishop_oauth",
        Context.MODE_PRIVATE,
    )
    private val secureRandom = SecureRandom()
    private val wireJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
    }
    private val clientDelegate = lazy {
        HttpClient(OkHttp) {
            engine {
                config {
                    // O catálogo é o primeiro tráfego crítico do app. Usa o mesmo
                    // fallback DNS já validado pelo feed/comunidade para não deixar
                    // a Home vazia quando o DNS padrão do aparelho falhar.
                    dns(AfiliShopDns)
                }
            }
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
    }
    private val client by clientDelegate
    private val bundledContent: BundledContentSnapshot by lazy {
        runCatching {
            appContext.assets.open(CONTENT_SNAPSHOT_ASSET).bufferedReader().use { reader ->
                wireJson.decodeFromString<BundledContentSnapshot>(reader.readText())
            }
        }.getOrDefault(BundledContentSnapshot())
    }

    private val videoMembershipRequests by lazy {
        VideoMembershipRequests(client, supabaseUrl, anonKey, ::refreshAfterUnauthorized)
    }

    var session: AuthSession? = null
        private set

    /** Conteúdo real do site empacotado no build para a primeira tela não esperar rede. */
    fun startupHome(): HomePayload = bundledHome()

    fun startupVideos(): List<SocialVideo> {
        val profiles = bundledContent.profiles.associateBy { it.id }
        val products = bundledContent.products.associateBy { it.id }
        return bundledContent.videos.map { video ->
            video.copy(
                profile = video.profile ?: video.userId?.let(profiles::get),
                product = video.product ?: video.productId?.let(products::get),
            )
        }
    }

    fun startupPlans(): List<SubscriptionPlan> = bundledContent.plans

    fun startupPlanFeatures(): List<PlanFeature> = bundledContent.planFeatures

    suspend fun warmPrivateScreenCaches() {
        if (!configured) return
        val communityRepository = CommunityRepository(appContext)
        val settingsRepository = AccountSettingsRepository(appContext)
        try {
            coroutineScope {
                val communityRequest = async { communityRepository.loadConversations() }
                val settingsRequest = async { settingsRepository.load() }
                communityRequest.await()
                settingsRequest.await()
            }
        } finally {
            communityRepository.close()
            settingsRepository.close()
        }
    }

    suspend fun exchangeGoogleIdToken(idToken: String, nonce: String): AuthSession {
        check(configured)
        val response = client.post("$supabaseUrl/auth/v1/token?grant_type=id_token") {
            header("apikey", anonKey)
            header("Content-Type", "application/json")
            setBody(JsonObject(mapOf(
                "provider" to JsonPrimitive("google"),
                "id_token" to JsonPrimitive(idToken),
                "nonce" to JsonPrimitive(nonce),
            )))
        }
        check(response.status.value in 200..299)
        val authenticated = response.body<AuthSession>()
        check(authenticated.user != null && authenticated.accessToken.isNotBlank() &&
            !authenticated.refreshToken.isNullOrBlank())
        sessionStore.write(authenticated)
        session = authenticated
        oauthPreferences.edit().remove(PENDING_GOOGLE_STATE).apply()
        return authenticated
    }

    fun googleOAuthUrl(): String? {
        if (!configured) return null

        val randomBytes = ByteArray(32).also(secureRandom::nextBytes)
        val state = Base64.encodeToString(
            randomBytes,
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
        )
        if (!oauthPreferences.edit().putString(PENDING_GOOGLE_STATE, state).commit()) return null

        // Go straight to Lovable-managed Google account selection, without store login UI.
        return OAuthDeepLink.managedGoogleUrl(
            appBaseUrl = BuildConfig.API_BASE_URL,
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
            requireBackendSuccess(response, "sessão")
            val user = response.body<AuthUser>()
            val retainedRefresh = refreshToken?.takeIf(String::isNotBlank)
                ?: session?.takeIf { it.user?.id == user.id }?.refreshToken
            AuthSession(accessToken, retainedRefresh, user = user).also { session = it; sessionStore.write(it) }
        }.getOrNull()
    }

    suspend fun restoreSession(): AuthSession? {
        val stored = sessionStore.read() ?: return null
        session = stored
        return stored
    }

    /**
     * Valida a sessão nativa contra o mesmo Supabase usado pelo site.
     * Se o access token expirou, usa o refresh token antes de sincronizar dados.
     */
    suspend fun synchronizeSession(): AuthSession? {
        val current = session ?: restoreSession() ?: return null
        if (!configured) return current

        return try {
            val response = client.get("$supabaseUrl/auth/v1/user") {
                header("apikey", anonKey)
                bearerAuth(current.accessToken)
            }
            if (response.status.value == 401) {
                response.bodyAsText()
                return refreshAfterUnauthorized(current.accessToken).getOrThrow()
            }
            requireBackendSuccess(response, "sessão")
            current.copy(user = response.body<AuthUser>()).also {
                session = it
                sessionStore.write(it)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            // An outage must not discard the locally authenticated account or refresh token.
            if (error is BackendFailure && error.kind in setOf(
                    BackendFailureKind.AUTHENTICATION, BackendFailureKind.PERMISSION,
                )) throw error
            current
        }
    }

    private suspend fun mobileAuth(request: MobileAuthRequest): MobileAuthResponse? {
        // Mantido apenas por compatibilidade binária do código antigo.
        // O aplicativo nativo não depende mais do backend Lovable.
        return null
    }

    suspend fun refreshSession(): Result<AuthSession> = refreshAfterUnauthorized(session?.accessToken)

    private suspend fun refreshAfterUnauthorized(staleAccessToken: String?): Result<AuthSession> =
        sessionRefreshCoordinator.refresh(staleAccessToken, { sessionStore.read()?.also { session = it } ?: session }, ::refreshSessionLocked)

    private suspend fun refreshSessionLocked(): Result<AuthSession> = runCatching {
        require(configured) { "Supabase não configurado no aplicativo." }
        val refreshToken = session?.refreshToken?.takeIf(String::isNotBlank)
            ?: throw BackendFailure(BackendFailureKind.AUTHENTICATION, null, null, "Sua sessão expirou. Entre novamente.")

        val response = client.post("$supabaseUrl/auth/v1/token?grant_type=refresh_token") {
            header("apikey", anonKey)
            header("Content-Type", "application/json")
            setBody(RefreshTokenRequest(refreshToken))
        }
        requireBackendSuccess(response, "renovação da sessão")

        response.body<AuthSession>().also {
            session = it
            sessionStore.write(it)
        }
    }.onFailure { if (it is CancellationException) throw it }

    suspend fun loadCachedPublicHome(current: HomePayload = bundledHome()): HomePayload {
        val products = publicContentCache.readProducts()
        val categories = publicContentCache.readCategories()
        val banners = publicContentCache.readBanners()

        if (!products.hasStoredValue && !categories.hasStoredValue && !banners.hasStoredValue) {
            return current
        }

        return current.copy(
            products = if (products.hasStoredValue) products.value else current.products,
            categories = if (categories.hasStoredValue) categories.value else current.categories,
            banners = if (banners.hasStoredValue) banners.value else current.banners,
        )
    }

    @Volatile private var lastHomeBanners: List<Banner> = emptyList()

    suspend fun loadHomeBanners(forceRefresh: Boolean = false): PublicRefreshResult<List<Banner>> =
        publicContentCache.banners(
            forceRefresh = forceRefresh,
            fallback = lastHomeBanners,
        ) {
            val response = client.get("${BuildConfig.API_BASE_URL.trimEnd('/')}/api/mobile/bootstrap") {
                header("Cache-Control", "no-cache, no-store")
                header("Accept", "application/json")
            }
            requireBackendSuccess(response, "banners da Home")
            response.body<HomeBannerBootstrap>().requireBanners()
        }.also { result -> lastHomeBanners = result.value }

    /**
     * Caminho estável da primeira tela: replica a arquitetura original do app nativo.
     * Consulta o Supabase diretamente e não depende de snapshot, R2, sessão ou UI.
     */
    suspend fun loadInitialHomeResult(): HomeLoadResult {
        if (!configured) {
            return HomeLoadResult(
                home = HomePayload(),
                errorMessage = "Configuração pública do Supabase ausente no APK.",
            )
        }

        return try {
            // This is intentionally the same public REST path used by the first
            // working native app: products are the source of truth for startup.
            // Categories/banners are optional and may never blank a valid catalogue.
            val products = getAllPublicTable<Product>(
                "products",
                mapOf(
                    "select" to "id,title,price,currency,image_url,old_price,discount_percentage,free_shipping,affiliate_url,original_affiliate_url,priority_tier,category_id,created_at",
                    "order" to "priority_tier.desc,created_at.desc",
                ),
                pageSize = 1_000,
            )

            if (products.isEmpty()) {
                val cached = loadCachedPublicHome(HomePayload())
                return if (hasUsableBundledHome(cached)) {
                    HomeLoadResult(home = cached, usingOfflineData = true)
                } else {
                    HomeLoadResult(
                        home = HomePayload(),
                        errorMessage = "O Supabase respondeu, mas retornou zero produtos visíveis.",
                    )
                }
            }

            val categories = runCatching {
                getAllPublicTable<Category>(
                    "categories",
                    mapOf(
                        "select" to "id,name,slug,icon",
                        "order" to "name.asc",
                    ),
                    pageSize = 1_000,
                )
            }.getOrElse { emptyList() }

            val bannerResult = loadHomeBanners()
            val banners = bannerResult.value

            publicContentCache.seedRemoteContent(
                products = products,
                categories = categories,
                banners = banners,
                videos = emptyList(),
            )

            HomeLoadResult(
                home = HomePayload(
                    products = products,
                    categories = categories,
                    banners = banners,
                ),
                usingOfflineData = false,
                bannersAvailable = bannerResult.failure == null,
            )
        } catch (error: Exception) {
            val cached = loadCachedPublicHome(HomePayload())
            HomeLoadResult(
                home = cached,
                usingOfflineData = hasUsableBundledHome(cached),
                errorMessage = if (hasUsableBundledHome(cached)) {
                    null
                } else {
                    "Falha ao carregar o catálogo do Supabase: ${startupFailureReason(error)}"
                },
            )
        }
    }

    private fun startupFailureReason(error: Throwable): String {
        val raw = error.message
            ?.replace(supabaseUrl, "Supabase")
            ?.replace(anonKey, "[chave pública]")
            ?.trim()
            .orEmpty()
        return raw.take(180).ifBlank { error::class.java.simpleName.ifBlank { "erro de rede" } }
    }

    /**
     * Home and videos share a refresh operation against the existing Supabase.
     * Deliver Home first; a slow feed must not delay the first usable screen.
     */
    suspend fun loadHomeAndVideos(
        forceRefresh: Boolean = false,
        onHomeLoaded: suspend (HomeLoadResult) -> Unit = {},
    ): Pair<HomeLoadResult, PublicRefreshResult<List<SocialVideo>>> = loadPublicScreens(
        loadHome = { kotlinx.coroutines.withTimeout(20_000L) { loadHomeResult(forceRefresh) } },
        loadVideos = {
            try {
                kotlinx.coroutines.withTimeout(20_000L) { loadVideosResult(forceRefresh) }
            } catch (cancelled: kotlinx.coroutines.TimeoutCancellationException) {
                PublicRefreshResult(loadCachedPublicVideos(), true, false, true, cancelled)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                PublicRefreshResult(loadCachedPublicVideos(), true, false, true, error)
            }
        },
        onHomeLoaded = onHomeLoaded,
    )

    suspend fun loadHomeResult(forceRefresh: Boolean = false): HomeLoadResult {
        if (!configured) {
            val local = loadCachedPublicHome(bundledHome())
            return HomeLoadResult(
                home = local,
                usingOfflineData = hasUsableBundledHome(local),
                errorMessage = if (hasUsableBundledHome(local)) null else "Configuração pública do Supabase ausente no APK.",
            )
        }

        val direct = coroutineScope {
            val productsRequest = async {
                publicContentCache.products(
                    forceRefresh = forceRefresh,
                    fallback = bundledContent.products,
                ) {
                    getAllPublicTable<Product>(
                        "products",
                        mapOf(
                            "select" to "id,title,price,currency,image_url,old_price,discount_percentage,free_shipping,affiliate_url,original_affiliate_url,priority_tier,category_id,created_at",
                            "order" to "priority_tier.desc,created_at.desc",
                        ),
                        pageSize = 1_000,
                    ).also { products ->
                        if (products.isEmpty()) error("Supabase retornou zero produtos visíveis")
                    }
                }
            }
            val categoriesRequest = async {
                publicContentCache.categories(
                    forceRefresh = forceRefresh,
                    fallback = bundledContent.categories,
                ) {
                    getAllPublicTable<Category>(
                        "categories",
                        mapOf(
                            "select" to "id,name,slug,icon",
                            "order" to "name.asc",
                        ),
                        pageSize = 1_000,
                    )
                }
            }
            val bannersRequest = async {
                loadHomeBanners(forceRefresh)
            }
            val premiumRequest = async {
                runCatching {
                    val rows = getAllPublicTable<PremiumProductRow>("ml_products", mapOf(
                        "select" to "id,ml_item_id,affiliate_link,original_affiliate_url,title,current_price,original_price,discount_percentage,thumbnail,images,user_id,availability",
                        "availability" to "eq.true",
                        "order" to "last_updated.desc",
                    ), pageSize = 1_000).ifEmpty { bundledContent.premiumProducts }
                    val creatorIds = rows.mapNotNull { it.userId }.distinct()
                    val creators = if (creatorIds.isEmpty()) {
                        emptyMap()
                    } else {
                        runCatching {
                            getAllPublicTable<Profile>("profiles_public", mapOf(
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
                    getAllPublicTable<JsonObject>("site_settings", mapOf("select" to "key,value"), pageSize = 1_000)
                }.getOrElse { emptyList() }.ifEmpty { bundledContent.siteSettings }
            }
            val contentSettingsRequest = async {
                runCatching {
                    getAllPublicTable<JsonObject>("content_settings", mapOf("select" to "key,value"), pageSize = 1_000)
                }.getOrElse { emptyList() }.ifEmpty { bundledContent.contentSettings }
            }
            val boostsRequest = async {
                runCatching {
                    getAllPublicTable<JsonObject>("product_boosts", mapOf("select" to "*"), pageSize = 1_000)
                }.getOrElse { emptyList() }
            }

            val productResult = productsRequest.await()
            val categoryResult = categoriesRequest.await()
            val bannerResult = bannersRequest.await()
            val loadFailure = productResult.failure ?: categoryResult.failure ?: bannerResult.failure
            val boosts = parseProductBoosts(boostsRequest.await()).associateBy(ProductBoost::productId)
            val products = productResult.value.sortedWith(
                compareByDescending<Product> { boosts[it.id]?.weight ?: 0 }
                    .thenByDescending { it.priorityTier ?: 0 }
                    .thenByDescending { it.createdAt.orEmpty() },
            )
            val premium = premiumRequest.await()

            HomeLoadResult(
                home = HomePayload(
                    products = products,
                    categories = categoryResult.value,
                    banners = bannerResult.value,
                    premiumProducts = premium.ifEmpty {
                        products.filter { (it.priorityTier ?: 0) > 0 }.take(16)
                    },
                    presentation = parsePresentation(
                        siteSettingsRequest.await(),
                        contentSettingsRequest.await(),
                    ),
                ),
                usingOfflineData = productResult.offlineFallback ||
                    categoryResult.offlineFallback ||
                    bannerResult.offlineFallback,
                errorMessage = loadFailure?.let { backendFailureMessage(it, "catálogo") },
                bannersAvailable = bannerResult.failure == null,
            )
        }

        return direct
    }

    private fun hasUsableBundledHome(home: HomePayload): Boolean =
        home.products.isNotEmpty() || home.premiumProducts.isNotEmpty()

    suspend fun loadHome(): HomePayload = loadHomeResult().home

    suspend fun shouldRefreshPublicHome(): Boolean =
        publicContentCache.needsHomeRefresh()

    suspend fun loadProductsByCategory(categoryId: String): List<Product> {
        if (categoryId.isBlank()) return loadHome().products

        val cached = publicContentCache.readProducts()
        if (cached.hasStoredValue && cached.isFresh) {
            return cached.value.filter { it.categoryId == categoryId }
        }

        if (!configured) {
            return if (cached.hasStoredValue) {
                cached.value.filter { it.categoryId == categoryId }
            } else {
                bundledContent.products.filter { it.categoryId == categoryId }
            }
        }

        return runCatching {
            getAllPublicTable<Product>("products", mapOf(
                "select" to "id,title,price,currency,image_url,old_price,discount_percentage,free_shipping,affiliate_url,original_affiliate_url,priority_tier,category_id",
                "category_id" to "eq.$categoryId",
                "order" to "priority_tier.desc,created_at.desc",
            ))
        }.getOrElse {
            if (it is CancellationException) throw it
            if (cached.hasStoredValue) cached.value.filter { it.categoryId == categoryId } else emptyList()
        }.ifEmpty {
            bundledContent.products.filter { it.categoryId == categoryId }
        }
    }

    suspend fun searchProducts(query: String): List<Product> {
        val normalizedQuery = query.trim()
        if (normalizedQuery.isBlank()) return loadHome().products

        val terms = videoTopicTerms(normalizedQuery)
        val normalized = normalizedSearchText(normalizedQuery)
        val words = terms.map { normalizedSearchText(it) }.filter { it.isNotEmpty() }
        suspend fun matches(products: List<Product>) = withContext(Dispatchers.Default) {
            products.filter { product ->
                val title = normalizedSearchText(product.title)
                if (words.isEmpty()) product.title.contains(normalizedQuery, ignoreCase = true)
                else title.contains(normalized) || words.all { title.contains(it) }
            }
        }
        val cached = publicContentCache.readProducts()
        if (cached.hasStoredValue && cached.isFresh) {
            val local = matches(cached.value)
            if (local.isNotEmpty()) return local
        }

        if (!configured) {
            val source = if (cached.hasStoredValue) cached.value else bundledContent.products
            return matches(source)
        }

        return runCatching {
            getAllPublicTable<Product>("products", mapOf(
                "select" to "id,title,price,currency,image_url,old_price,discount_percentage,free_shipping,affiliate_url,original_affiliate_url",
                "title" to "ilike.*$normalizedQuery*",
                "order" to "created_at.desc",
            ), pageSize = 100)
        }.getOrElse {
            if (it is CancellationException) throw it
            if (cached.hasStoredValue) {
                matches(cached.value)
            } else {
                emptyList()
            }
        }.ifEmpty {
            matches(if (cached.hasStoredValue) cached.value else bundledContent.products)
        }
    }

    suspend fun getProduct(id: String): Product? {
        if (!configured) return bundledProduct(id)
        return runCatching {
            val regular = getPublicTable<Product>("products", mapOf(
                "select" to "id,title,description,price,currency,image_url,images,affiliate_url,original_affiliate_url,old_price,discount_percentage,free_shipping,category_id",
                "id" to "eq.$id",
                "limit" to "1"
            )).firstOrNull()
            regular ?: getPublicTable<PremiumProductRow>("ml_products", mapOf(
                "select" to "id,ml_item_id,affiliate_link,original_affiliate_url,title,current_price,original_price,discount_percentage,thumbnail,images,user_id,availability",
                "id" to "eq.$id",
                "availability" to "eq.true",
                "limit" to "1",
            )).firstOrNull()?.toProduct()
        }.getOrNull() ?: bundledProduct(id)
    }

    private suspend fun loadSiteBootstrapVideos(): List<SocialVideo> {
        // Fallback web desativado: o feed vem diretamente do Supabase.
        return emptyList()
    }

    suspend fun loadCachedPublicVideos(
        current: List<SocialVideo> = bundledContent.videos,
    ): List<SocialVideo> {
        val cached = publicContentCache.readVideos()
        return if (cached.hasStoredValue) cached.value else current
    }

    suspend fun loadVideos(forceRefresh: Boolean = false): List<SocialVideo> {
        val result = loadVideosResult(forceRefresh)
        if (result.value.isEmpty()) result.failure?.let { throw it }
        return result.value
    }

    suspend fun loadVideosResult(forceRefresh: Boolean = false): PublicRefreshResult<List<SocialVideo>> {
        if (!configured) {
            error("Configuração pública do Supabase ausente no APK.")
        }

        return publicContentCache.videos(
            forceRefresh = forceRefresh,
            fallback = bundledContent.videos,
        ) {
            val common = mapOf(
                "is_active" to "eq.true",
                "moderation_disabled" to "eq.false",
                "order" to "created_at.desc",
                "limit" to "40",
            )
            // The current public catalog has AI topics and counters, but not
            // category_id. Avoid a failed request during startup prefetch.
            val videos = runCatching {
                getPublicTable<SocialVideo>(
                    "social_videos",
                    common + ("select" to "id,video_url,thumbnail_url,description,is_active,is_featured,product_id,product_external_url,product_title,product_price,product_image,shares_count,views_count,user_id,likes_count,comments_count,saves_count,created_at,ai_topics"),
                )
            }.getOrElse {
                if (it is CancellationException) throw it
                if ((it as? BackendFailure)?.kind != BackendFailureKind.SCHEMA) throw it
                getPublicTable<SocialVideo>(
                    "social_videos",
                    common + ("select" to "id,video_url,thumbnail_url,description,is_active,is_featured,product_id,product_external_url,product_title,product_price,product_image,views_count,user_id,likes_count,comments_count,created_at"),
                )
            }
            // Profiles are supplementary; a slow avatar/name lookup must not
            // delay availability of the public video catalog.
            kotlinx.coroutines.withTimeoutOrNull(1_200L) { attachVideoProfiles(videos) } ?: videos
        }
    }

    suspend fun shouldRefreshPublicVideos(): Boolean =
        publicContentCache.needsVideosRefresh()

    /**
     * Perfil social não pode depender do recorte do feed geral. Esta consulta é
     * a mesma usada pelo site: todos os vídeos ativos do criador, em ordem de
     * publicação, com capa ou frame do próprio vídeo no cliente.
     */
    suspend fun ownSharePublications(userId: String): List<SocialVideo> {
        require(configured && session?.user?.id == userId)
        val rows = getAllTable<SocialVideo>("social_videos", mapOf(
            "select" to "*", "user_id" to "eq.$userId", "is_active" to "eq.true",
            "order" to "created_at.desc,id.desc",
        ))
        check(session?.user?.id == userId)
        return rows.filter { it.userId == userId && it.isActive }.distinctBy { it.id }
    }

    suspend fun loadProfileVideos(userId: String, limit: Int = 100): List<SocialVideo> {
        if (!configured || userId.isBlank()) return emptyList()
        val common = mapOf(
            "user_id" to "eq.$userId",
            "is_active" to "eq.true",
            "order" to "created_at.desc",
            "limit" to limit.coerceIn(1, 200).toString(),
        )
        return runCatching {
            getPublicTable<SocialVideo>(
                "social_videos",
                common + ("select" to "id,video_url,thumbnail_url,description,category_id,is_active,is_featured,product_id,product_external_url,product_title,product_price,product_image,shares_count,views_count,user_id,likes_count,comments_count,saves_count,created_at"),
            )
        }.getOrElse {
            if (it is CancellationException) throw it
            if ((it as? BackendFailure)?.kind != BackendFailureKind.SCHEMA) throw it
            getPublicTable<SocialVideo>(
                "social_videos",
                common + ("select" to "id,video_url,thumbnail_url,description,is_active,is_featured,product_id,product_external_url,product_title,product_price,product_image,views_count,user_id,likes_count,comments_count,created_at"),
            )
        }
    }

    suspend fun loadSavedVideosSnapshot(userId: String, limit: Int = Int.MAX_VALUE): List<SocialVideo>? {
        if (!configured || userId.isBlank()) return emptyList()
        return runCatching {
            val savedIds = getAllTable<VideoLikeRow>(
                "video_saves",
                mapOf(
                    "select" to "video_id",
                    "user_id" to "eq.$userId",
                    "order" to "created_at.desc,video_id.asc",
                ),
            ).map(VideoLikeRow::videoId).distinct().take(limit.coerceAtLeast(1))
            if (savedIds.isEmpty()) return@runCatching emptyList()

            val videos = savedIds.chunked(100).flatMap { batch ->
                getTable<SocialVideo>(
                    "social_videos",
                    mapOf(
                        "select" to "id,video_url,thumbnail_url,description,is_active,is_featured,product_id,product_external_url,product_title,product_price,product_image,shares_count,views_count,user_id,likes_count,comments_count,saves_count,created_at",
                        "id" to "in.(${batch.joinToString(",")})",
                        "is_active" to "eq.true",
                        "limit" to batch.size.toString(),
                    ),
                )
            }
            val videosById = attachVideoProfiles(videos).associateBy(SocialVideo::id)
            savedIds.mapNotNull(videosById::get)
        }.getOrNull()
    }

    suspend fun loadSavedVideos(userId: String, limit: Int = Int.MAX_VALUE): List<SocialVideo> =
        loadSavedVideosSnapshot(userId, limit).orEmpty()

    suspend fun isVideoReposted(userId: String, videoId: String): Boolean {
        check(session?.user?.id == userId)
        return getTable<VideoLikeRow>("video_reposts", mapOf(
            "select" to "video_id", "user_id" to "eq.$userId", "video_id" to "eq.$videoId", "limit" to "1",
        )).isNotEmpty()
    }

    /** PostgREST exact count under the caller's existing RLS; never count a limited page. */
    suspend fun loadVideoRepostCount(userId: String, videoId: String): Int {
        check(configured && session?.user?.id == userId && videoId.isNotBlank())
        val response = authenticatedTableResponse("video_reposts", mapOf(
            "select" to "video_id", "video_id" to "eq.$videoId", "limit" to "1",
        ), exactCount = true)
        val count = response.headers["Content-Range"]?.substringAfterLast('/')?.toIntOrNull()
        check(session?.user?.id == userId)
        return requireNotNull(count?.takeIf { it >= 0 }) { "Contagem de republicações indisponível." }
    }

    suspend fun setVideoRepost(userId: String, videoId: String, enabled: Boolean): Boolean {
        check(configured && session?.user?.id == userId)
        return videoMembershipRequests.set("video_reposts", userId, videoId, enabled, requireNotNull(session).accessToken)
    }

    suspend fun loadProfileReposts(userId: String): List<SocialVideo> {
        check(configured && userId.isNotBlank())
        val ids = getTable<VideoLikeRow>("video_reposts", mapOf(
            "select" to "video_id", "user_id" to "eq.$userId", "order" to "created_at.desc,video_id.asc", "limit" to "200",
        )).map(VideoLikeRow::videoId).distinct()
        if (ids.isEmpty()) return emptyList()
        val videos = ids.chunked(50).flatMap { batch ->
            getTable<SocialVideo>("social_videos", mapOf(
                "select" to "id,user_id,video_url,thumbnail_url,description,is_active,views_count,created_at",
                "id" to "in.(${batch.joinToString(",")})", "is_active" to "eq.true", "limit" to batch.size.toString(),
            ))
        }.filter { it.isActive }.associateBy(SocialVideo::id)
        return ids.mapNotNull(videos::get)
    }

    suspend fun loadProfileProducts(userId: String, limit: Int = 30): List<Product> {
        if (!configured || userId.isBlank()) return emptyList()
        return getPublicTable<Product>("products", mapOf(
                "select" to "id,title,price,currency,image_url,old_price,discount_percentage,free_shipping,affiliate_url,original_affiliate_url,priority_tier,category_id,created_at",
                "created_by" to "eq.$userId",
                "order" to "created_at.desc",
                "limit" to limit.coerceIn(1, 100).toString(),
        ))
    }

    private suspend fun attachVideoProfiles(videos: List<SocialVideo>): List<SocialVideo> {
        val userIds = videos.mapNotNull { it.userId }.distinct()
        if (userIds.isEmpty()) return videos
        val profiles = runCatching {
            getPublicTable<Profile>("profiles_public", mapOf(
                "select" to "id,display_name,avatar_url,bio,verification_type,is_admin,followers_count,following_count",
                "id" to "in.(${userIds.joinToString(",")})",
            ))
        }.getOrElse {
            if (it is CancellationException) throw it
            emptyList()
        }
        val byId = profiles.associateBy { it.id }
        return videos.map { video -> video.copy(profile = video.userId?.let(byId::get) ?: video.profile) }
    }

    suspend fun signIn(email: String, password: String): Result<AuthSession> = runCatching {
        require(configured) { "Supabase não configurado no aplicativo." }
        val normalizedEmail = email.trim()
        require(normalizedEmail.isNotBlank() && password.isNotBlank()) { "Informe e-mail e senha." }

        val response = client.post("$supabaseUrl/auth/v1/token?grant_type=password") {
            header("apikey", anonKey)
            header("Content-Type", "application/json")
            setBody(SignInRequest(normalizedEmail, password))
        }
        if (response.status.value !in 200..299) {
            val body = response.bodyAsText().lowercase()
            when {
                "email not confirmed" in body -> error("Confirme seu e-mail antes de entrar.")
                "invalid" in body || response.status.value == 400 -> error("E-mail ou senha inválidos.")
                else -> error("Não foi possível entrar agora. Tente novamente.")
            }
        }

        response.body<AuthSession>().also {
            session = it
            sessionStore.write(it)
        }
    }

    suspend fun signUp(
        email: String,
        password: String,
        displayName: String,
    ): Result<AuthSession?> = runCatching {
        require(configured) { "Supabase não configurado no aplicativo." }
        val normalizedEmail = email.trim()
        require(normalizedEmail.isNotBlank() && password.length >= 6) {
            "Informe um e-mail válido e uma senha com pelo menos 6 caracteres."
        }
        val response = client.post("$supabaseUrl/auth/v1/signup") {
            header("apikey", anonKey)
            header("Content-Type", "application/json")
            setBody(
                SignUpRequest(
                    normalizedEmail,
                    password,
                    mapOf(
                        "display_name" to displayName.trim(),
                    ),
                ),
            )
        }
        if (response.status.value !in 200..299) {
            val body = response.bodyAsText().lowercase()
            when {
                "already" in body || "registered" in body -> error("Este e-mail já está cadastrado.")
                "password" in body -> error("A senha informada não foi aceita.")
                "email" in body -> error("Informe um e-mail válido.")
                else -> error("Não foi possível criar a conta agora.")
            }
        }

        val body = response.bodyAsText()
        if (body.isBlank() || !body.contains("\"access_token\"")) {
            null
        } else {
            wireJson.decodeFromString<AuthSession>(body).also {
                session = it
                sessionStore.write(it)
            }
        }
    }

    /** Unlike the legacy convenience check, lookup failures are not interpreted as non-following. */
    suspend fun confirmedFollowing(followerId: String, followingId: String): Boolean {
        require(configured && session?.user?.id == followerId && followerId != followingId)
        val following = getTable<FollowRow>("user_follows", mapOf(
            "select" to "follower_id,following_id", "follower_id" to "eq.$followerId",
            "following_id" to "eq.$followingId", "limit" to "1",
        )).isNotEmpty()
        check(session?.user?.id == followerId)
        return following
    }

    override suspend fun isFollowing(followerId: String, followingId: String): Boolean {
        if (!configured || followerId.isBlank() || followingId.isBlank() || followerId == followingId) return false
        return runCatching { getTable<FollowRow>("user_follows", mapOf("select" to "follower_id,following_id", "follower_id" to "eq.$followerId", "following_id" to "eq.$followingId", "limit" to "1")).isNotEmpty() }.getOrDefault(false)
    }

    override suspend fun setFollow(followerId: String, followingId: String, following: Boolean): Boolean {
        require(followerId != followingId && session?.user?.id == followerId) { "Entre para seguir este perfil." }
        return socialRpc("set_social_follow", JsonObject(mapOf(
            "_target_user_id" to JsonPrimitive(followingId), "_following" to JsonPrimitive(following),
        )))
    }

    suspend fun toggleFollow(followerId: String, followingId: String): Result<Boolean> = runCatching {
        require(followerId != followingId) { "Você não pode seguir a própria conta." }
        val exists = isFollowing(followerId, followingId)
        setFollow(followerId, followingId, !exists)
    }

    suspend fun loadFavoriteIds(userId: String): Set<String> {
        if (!configured || userId.isBlank()) return emptySet()
        return getTable<FavoriteRow>("favorites", mapOf("select" to "product_id", "user_id" to "eq.$userId", "limit" to "500")).map { it.productId }.toSet()
    }

    suspend fun loadFavoriteProducts(): List<Product> {
        val active = synchronizeSession() ?: return emptyList()
        val userId = active.user?.id ?: return emptyList()
        val ids = loadFavoriteIds(userId).toList()
        if (ids.isEmpty()) return emptyList()
        val products = ids.chunked(100).flatMap { batch ->
            getPublicTable<Product>("products", mapOf(
                "select" to "id,title,price,currency,image_url,images,old_price,discount_percentage,free_shipping,affiliate_url,original_affiliate_url,priority_tier,category_id,created_at",
                "id" to "in.(${batch.joinToString(",")})",
                "limit" to batch.size.toString(),
            ))
        }.associateBy(Product::id)
        return ids.mapNotNull(products::get)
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
        return getTable<PointBalance>("user_points", mapOf("select" to "balance,updated_at", "user_id" to "eq.$userId", "limit" to "1")).firstOrNull()
    }

    suspend fun loadPointTransactions(userId: String): List<PointTransaction> {
        if (!configured || userId.isBlank()) return emptyList()
        return getTable<PointTransaction>("point_transactions", mapOf("select" to "id,delta,reason,ref_id,created_at", "user_id" to "eq.$userId", "order" to "created_at.desc", "limit" to "100"))
    }

    suspend fun loadStore(slug: String): Store? {
        if (!configured || slug.isBlank()) return null
        return runCatching { getTable<Store>("stores", mapOf("select" to "id,name,slug,description,logo_url,banner_url,owner_id,is_verified,rating_avg,rating_count", "slug" to "eq.$slug", "is_active" to "eq.true", "limit" to "1")).firstOrNull() }.getOrNull()
    }

    suspend fun loadStoreProducts(storeId: String): List<Product> {
        if (!configured || storeId.isBlank()) return emptyList()
        return runCatching { getPublicTable<Product>("products", mapOf("select" to "id,title,price,currency,image_url,old_price,discount_percentage,free_shipping,affiliate_url,original_affiliate_url,store_id", "store_id" to "eq.$storeId", "order" to "created_at.desc", "limit" to "100")) }.getOrElse { emptyList() }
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
        return postComment("product", userId, productId, content, parentId)
    }

    suspend fun listVideoComments(videoId: String): List<VideoComment> {
        if (!configured || videoId.isBlank()) return emptyList()
        return runCatching {
            val comments = getAllTable<VideoComment>(
                "video_comments",
                mapOf(
                    "select" to "id,video_id,user_id,content,parent_id,created_at,likes_count,edited_at",
                    "video_id" to "eq.$videoId",
                    "order" to "created_at.asc,id.asc",
                ),
                pageSize = 200,
            ).distinctBy { it.id }
            val userIds = comments.map(VideoComment::userId).distinct()
            if (userIds.isEmpty()) return@runCatching comments
            val profiles = userIds.chunked(100).flatMap { ids ->
                getTable<Profile>("profiles_public", mapOf(
                    "select" to "id,display_name,avatar_url,bio,verification_type,is_admin,followers_count,following_count",
                    "id" to "in.(${ids.joinToString(",")})",
                ))
            }.associateBy(Profile::id)
            val likes = comments.chunked(200).flatMap { batch ->
                socialRpc<List<SocialLikeState>>("social_likes_get", JsonObject(mapOf(
                    "_kind" to JsonPrimitive("video"),
                    "_ids" to kotlinx.serialization.json.JsonArray(batch.map { JsonPrimitive(it.id) }),
                )))
            }.associateBy { it.id }
            // Existing installations remain readable if the optional new RPC is not deployed.
            // Never treat a failed or unauthorized reaction as a successful write.
            val extras = try {
                comments.chunked(200).flatMap { batch ->
                    socialRpc<List<VideoCommentExtras>>("get_video_comment_extras", JsonObject(mapOf(
                        "_video_id" to JsonPrimitive(videoId),
                        "_ids" to kotlinx.serialization.json.JsonArray(batch.map { JsonPrimitive(it.id) }),
                    )))
                }.associateBy { it.id }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyMap()
            }
            comments.map {
                val extra = extras[it.id]
                val liked = likes[it.id]?.liked ?: false
                it.copy(profile = profiles[it.userId], liked = liked,
                    likesCount = likes[it.id]?.likesCount ?: it.likesCount,
                    disliked = extra?.disliked == true && !liked,
                    pinned = extra?.pinned == true,
                    creatorHearted = extra?.creatorHearted == true,
                    extrasAvailable = extra != null)
            }
        }.getOrThrow()
    }

    suspend fun addVideoComment(userId: String, videoId: String, content: String, parentId: String? = null): Boolean {
        if (content.isBlank()) return false
        return postComment("video", userId, videoId, content, parentId)
    }

    private suspend fun postComment(kind: String, userId: String, targetId: String, content: String, parentId: String?): Boolean {
        require(configured) { "Supabase não configurado no aplicativo." }
        val active = session ?: restoreSession()
            ?: throw BackendFailure(BackendFailureKind.AUTHENTICATION, null, null, "Entre para comentar.")
        require(active.user?.id == userId) { "Sua sessão expirou. Entre novamente." }
        return socialRpc<SocialModerationReceipt>("submit_social_text", socialTextSubmission(kind, targetId, content, parentId))
            .requireAccepted().accepted
    }

    suspend fun deleteOwnVideoComment(commentId: String): Boolean {
        val userId = session?.user?.id ?: return false
        if (commentId.isBlank()) return false
        return deleteTable(
            "video_comments",
            mapOf("id" to "eq.$commentId", "user_id" to "eq.$userId"),
        )
    }

    suspend fun loadLikedVideoIdsSnapshot(userId: String): Set<String>? {
        if (!configured || userId.isBlank()) return emptySet()
        return runCatching {
            getAllTable<VideoLikeRow>(
                "video_likes",
                mapOf("select" to "video_id", "user_id" to "eq.$userId", "order" to "video_id.asc"),
                pageSize = 500,
            ).map(VideoLikeRow::videoId).toSet()
        }.getOrNull()
    }

    suspend fun loadLikedVideoIds(userId: String): Set<String> =
        loadLikedVideoIdsSnapshot(userId).orEmpty()

    suspend fun loadSavedVideoIdsSnapshot(userId: String): Set<String>? {
        if (!configured || userId.isBlank()) return emptySet()
        return runCatching {
            getAllTable<VideoLikeRow>(
                "video_saves",
                mapOf("select" to "video_id", "user_id" to "eq.$userId", "order" to "video_id.asc"),
                pageSize = 500,
            ).map(VideoLikeRow::videoId).toSet()
        }.getOrNull()
    }

    suspend fun loadSavedVideoIds(userId: String): Set<String> =
        loadSavedVideoIdsSnapshot(userId).orEmpty()

    suspend fun setVideoSave(userId: String, videoId: String, saved: Boolean): Result<Boolean> = runCatching {
        require(configured && userId.isNotBlank() && videoId.isNotBlank()) { "Dados inválidos para salvar o vídeo." }
        require(session?.user?.id == userId) { "Sua sessão expirou. Entre novamente." }
        videoMembershipRequests.set("video_saves", userId, videoId, saved, session!!.accessToken)
    }

    suspend fun toggleVideoSave(userId: String, videoId: String): Result<Boolean> = runCatching {
        val exists = getTable<VideoLikeRow>(
            "video_saves",
            mapOf("select" to "video_id", "user_id" to "eq.$userId", "video_id" to "eq.$videoId", "limit" to "1"),
        ).isNotEmpty()
        setVideoSave(userId, videoId, !exists).getOrThrow()
    }

    /** Contadores oficiais do site, usados para o app nunca exibir número desatualizado. */
    suspend fun loadVideoCounts(videoId: String): VideoCountsRow? {
        if (!configured || videoId.isBlank()) return null
        return runCatching {
            getTable<VideoCountsRow>(
                "social_videos",
                mapOf(
                    "select" to "id,likes_count,comments_count,saves_count,shares_count,views_count",
                    "id" to "eq.$videoId",
                    "limit" to "1",
                ),
            ).firstOrNull()
        }.getOrNull()
    }

    suspend fun setVideoLike(userId: String, videoId: String, liked: Boolean): Result<Boolean> = runCatching {
        require(configured && userId.isNotBlank() && videoId.isNotBlank()) { "Dados inválidos para curtir o vídeo." }
        require(session?.user?.id == userId) { "Sua sessão expirou. Entre novamente." }
        videoMembershipRequests.set("video_likes", userId, videoId, liked, session!!.accessToken)
    }

    suspend fun toggleVideoLike(userId: String, videoId: String): Result<Boolean> = runCatching {
        val exists = getTable<VideoLikeRow>(
            "video_likes",
            mapOf("select" to "video_id", "user_id" to "eq.$userId", "video_id" to "eq.$videoId", "limit" to "1"),
        ).isNotEmpty()
        setVideoLike(userId, videoId, !exists).getOrThrow()
    }

    private val videoViewPreferences = context.applicationContext.getSharedPreferences("afilishop_video_view_guest", Context.MODE_PRIVATE)
    private val qualifiedVideoViews = QualifiedVideoViewRequests(
        guestStore = object : VideoViewGuestStore {
            override fun read(): String? = videoViewPreferences.getString("viewer_token", null)
            override fun write(token: String?) { videoViewPreferences.edit().putString("viewer_token", token).apply() }
        },
        identity = { session?.user?.id ?: "guest" },
        beginRequest = { videoId, impressionId, viewerToken ->
            socialRpc<QualifiedVideoViewStart>("begin_qualified_video_view", JsonObject(mapOf(
                "_video_id" to JsonPrimitive(videoId), "_impression_id" to JsonPrimitive(impressionId),
                "_viewer_token" to (viewerToken?.let(::JsonPrimitive) ?: JsonNull),
                "_source" to JsonPrimitive("android_feed"),
            )))
        },
        confirmRequest = { viewToken, watchedMs, viewerToken ->
            socialRpc<QualifiedVideoViewReceipt>("confirm_qualified_video_view", JsonObject(mapOf(
                "_view_token" to JsonPrimitive(viewToken), "_watch_time_ms" to JsonPrimitive(watchedMs),
                "_viewer_token" to (viewerToken?.let(::JsonPrimitive) ?: JsonNull),
            )))
        },
    )

    suspend fun beginVideoView(videoId: String, impressionId: String, expectedViewerId: String? = session?.user?.id): QualifiedVideoViewStart? {
        if (expectedViewerId == null || session?.user?.id != expectedViewerId ||
            !configured || videoId.isBlank() || impressionId.isBlank()) return null
        return qualifiedVideoViews.begin(videoId, impressionId)
    }

    suspend fun recordVideoView(videoId: String, impressionId: String, watchedMs: Long, expectedViewerId: String? = session?.user?.id): QualifiedVideoViewReceipt? {
        if (expectedViewerId == null || session?.user?.id != expectedViewerId ||
            !configured || videoId.isBlank() || impressionId.isBlank()) return null
        // No INSERT or legacy RPC fallback: missing server validation is not a view.
        return qualifiedVideoViews.confirm(videoId, impressionId, watchedMs)
    }

    suspend fun recordVideoEngagement(
        videoId: String,
        impressionId: String,
        watchTimeMs: Long,
        videoDurationMs: Long,
        completed: Boolean,
        replayCount: Int,
        quickSkip: Boolean,
        expectedViewerId: String? = session?.user?.id,
    ): Boolean {
        // Bind each request to the captured account's token, never a replacement
        // account's token after a sign-out or account switch.
        val active = session ?: return false
        if (expectedViewerId == null || active.user?.id != expectedViewerId ||
            videoId.isBlank() || impressionId.isBlank()) return false
        val token = active.accessToken.takeIf(String::isNotBlank) ?: return false
        return try {
            val response = client.post("$supabaseUrl/rest/v1/rpc/record_video_engagement") {
                header("apikey", anonKey)
                bearerAuth(token)
                header("Content-Type", "application/json")
                setBody(JsonObject(mapOf(
                    "_video_id" to JsonPrimitive(videoId),
                    "_impression_id" to JsonPrimitive(impressionId),
                    "_watch_time_ms" to JsonPrimitive(watchTimeMs.coerceAtLeast(0L)),
                    "_video_duration_ms" to JsonPrimitive(videoDurationMs),
                    "_completed" to JsonPrimitive(completed),
                    "_replay_count" to JsonPrimitive(replayCount.coerceAtLeast(0)),
                    "_quick_skip" to JsonPrimitive(quickSkip),
                )))
            }
            requireBackendSuccess(response, "record_video_engagement")
            response.body<Boolean>()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
    }

    suspend fun setVideoNotInterested(videoId: String, value: Boolean = true): Boolean {
        if (session?.user?.id == null || videoId.isBlank()) return false
        return runCatching {
            socialRpc<Boolean>(
                "set_video_not_interested",
                JsonObject(
                    mapOf(
                        "_video_id" to JsonPrimitive(videoId),
                        "_value" to JsonPrimitive(value),
                    ),
                ),
            )
        }.getOrDefault(false)
    }

    suspend fun recordVideoRecommendationAction(videoId: String, eventType: String): Boolean {
        if (session?.user?.id == null || videoId.isBlank()) return false
        return runCatching {
            socialRpc<Boolean>(
                "record_video_recommendation_action",
                JsonObject(
                    mapOf(
                        "_video_id" to JsonPrimitive(videoId),
                        "_event_type" to JsonPrimitive(eventType.take(40)),
                    ),
                ),
            )
        }.getOrDefault(false)
    }

    suspend fun recordSearchInterest(query: String): Boolean {
        if (session?.user?.id == null || query.isBlank()) return false
        return runCatching {
            socialRpc<Boolean>(
                "record_search_interest",
                JsonObject(mapOf("_query" to JsonPrimitive(query.take(240)))),
            )
        }.getOrDefault(false)
    }

    suspend fun loadCreatorVideoQualityAnalytics(): List<CreatorVideoQualityAnalytics> {
        if (session?.user?.id == null) return emptyList()
        return runCatching {
            socialRpc<List<CreatorVideoQualityAnalytics>>(
                "get_creator_video_quality_analytics",
                JsonObject(emptyMap()),
            )
        }.getOrElse { emptyList() }
    }

    suspend fun loadCreatorBusinessAnalytics(days: Int = 30): CreatorBusinessAnalytics? {
        if (session?.user?.id == null) return null
        val safeDays = if (days <= 7) 7 else 30
        val since = Instant.now().minusSeconds(safeDays.toLong() * 24L * 60L * 60L).toString()
        return runCatching {
            socialRpc<CreatorBusinessAnalytics>(
                "get_creator_vip_analytics",
                JsonObject(mapOf("_since" to JsonPrimitive(since))),
            )
        }.getOrNull()
    }

    suspend fun profileSocialState(profileUserId: String): com.afilishop.app.model.ProfileSocialState =
        socialRpc("native_profile_social_get", JsonObject(mapOf("_profile_user_id" to JsonPrimitive(profileUserId))))

    suspend fun setProfileHistory(viewerId: String, enabled: Boolean): com.afilishop.app.model.ProfileSocialState {
        require(session?.user?.id == viewerId) { "Sua conta mudou. Abra o perfil novamente." }
        return socialRpc("native_profile_history_set", JsonObject(mapOf("_enabled" to JsonPrimitive(enabled))))
    }

    suspend fun profileVisitors(before: com.afilishop.app.model.ProfileVisitor?): List<com.afilishop.app.model.ProfileVisitor> =
        socialRpc("native_profile_visitors_get", JsonObject(buildMap {
            put("_limit", JsonPrimitive(30))
            before?.let {
                put("_before", JsonPrimitive(it.lastVisitedAt))
                put("_before_user_id", JsonPrimitive(it.userId))
            }
        }))

    suspend fun setProfileLike(viewerId: String, profileUserId: String, liked: Boolean): com.afilishop.app.model.ProfileSocialState {
        require(session?.user?.id == viewerId) { "Sua conta mudou. Abra o perfil novamente." }
        return socialRpc("native_profile_like_set", JsonObject(mapOf(
            "_profile_user_id" to JsonPrimitive(profileUserId), "_liked" to JsonPrimitive(liked),
        )))
    }

    suspend fun recordIdentifiedProfileVisit(viewerId: String, profileUserId: String): Boolean {
        require(session?.user?.id == viewerId) { "Sua conta mudou. Abra o perfil novamente." }
        return socialRpc("native_profile_visit_record", JsonObject(mapOf("_profile_user_id" to JsonPrimitive(profileUserId))))
    }

    suspend fun recordProfileVisit(profileUserId: String, source: String = "profile"): Boolean {
        val viewerId = session?.user?.id ?: return false
        if (profileUserId.isBlank() || profileUserId == viewerId) return false
        val safeSource = source.trim().ifBlank { "profile" }.take(40)
        val visitKey = "$viewerId:$profileUserId:$safeSource"
        if (!recordedProfileVisits.add(visitKey)) return true

        val saved = runCatching {
            socialRpc<Boolean>(
                "record_profile_visit",
                JsonObject(
                    mapOf(
                        "_profile_user_id" to JsonPrimitive(profileUserId),
                        "_source" to JsonPrimitive(safeSource),
                    ),
                ),
            )
        }.getOrDefault(false)

        // Network/backend failure is retryable; successful calls stay collapsed
        // for the lifetime of this repository.
        if (!saved) recordedProfileVisits.remove(visitKey)
        return saved
    }

    suspend fun loadCreatorAudienceAnalytics(days: Int = 30): CreatorAudienceAnalytics? {
        if (session?.user?.id == null) return null
        val safeDays = if (days <= 7) 7 else 30
        val since = Instant.now().minusSeconds(safeDays.toLong() * 24L * 60L * 60L).toString()
        return runCatching {
            socialRpc<List<CreatorAudienceAnalytics>>(
                "get_creator_audience_analytics",
                JsonObject(mapOf("_since" to JsonPrimitive(since))),
            ).firstOrNull()
        }.getOrNull()
    }

    suspend fun loadAgeAssurance(userId: String): AgeAssuranceRow? {
        if (!configured || userId.isBlank() || session?.user?.id != userId) return null
        try {
            val snapshot = socialRpc<AgeAssuranceRow>("progressive_age_snapshot", JsonObject(emptyMap()))
            if (session?.user?.id != userId || snapshot.userId != userId || snapshot.contractVersion != 1) {
                error("age_snapshot_account_mismatch")
            }
            if (snapshot.progressiveEnabled) agePolicyPreferences.edit().putBoolean("enabled_seen", true).apply()
            return snapshot
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            // A missing or unavailable policy cannot reopen legacy paid verification.
            return AgeAssuranceRow(userId = userId, progressiveEnabled = true,
                ageVerificationStatus = "pending_birth_date", loadError = true)
        }
    }

    suspend fun setDeclaredBirthDate(birthDate: String): Result<AgeAssuranceRow?> = runCatching {
        val active = synchronizeSession() ?: error("Sua sessão expirou. Entre novamente.")
        val userId = active.user?.id ?: error("Sua sessão expirou. Entre novamente.")
        val normalized = birthDate.trim()

        val current = loadAgeAssurance(userId)
        if (!current?.declaredBirthDate.isNullOrBlank()) {
            if (current?.declaredBirthDate == normalized) return@runCatching current
            error("A data de nascimento já foi confirmada para esta conta.")
        }

        if (current?.progressiveEnabled == true || current?.contractVersion == 1) {
            val saved = socialRpc<AgeAssuranceRow>("progressive_declare_birth_date",
                JsonObject(mapOf("_birth_date" to JsonPrimitive(normalized))))
            check(saved.userId == userId && session?.user?.id == userId)
            return@runCatching saved
        }
        socialRpc<String>("set_declared_birth_date", JsonObject(mapOf("_birth_date" to JsonPrimitive(normalized))))
        loadAgeAssurance(userId)
    }

    suspend fun appealAgeDecision(explanation: String): Result<String> = runCatching {
        socialRpc<String>("appeal_age_decision", JsonObject(mapOf("_explanation" to JsonPrimitive(explanation))))
    }

    suspend fun cancelProgressiveAgeAttempt(reviewId: String): Result<Unit> = runCatching {
        socialRpc<JsonElement>("cancel_progressive_age_attempt", JsonObject(mapOf("_review" to JsonPrimitive(reviewId))))
        Unit
    }

    suspend fun submitPlayAgeSignal(signal: PlayAgeSignalSubmission): Result<AgeAssuranceApiResponse> = runCatching {
        val active = synchronizeSession() ?: error("Sua sessão expirou. Entre novamente.")
        val response = client.post("${BuildConfig.API_BASE_URL.trimEnd('/')}/api/mobile/age-assurance") {
            header("Authorization", "Bearer ${active.accessToken}")
            header("Content-Type", "application/json")
            setBody(wireJson.encodeToString(signal))
        }
        requireBackendSuccess(response, "verificação de idade")
        response.body()
    }

    suspend fun createDiditVerificationSession(): Result<DiditSessionResponse> = runCatching {
        val active = synchronizeSession() ?: error("Sua sessão expirou. Entre novamente.")
        val response = client.post("${BuildConfig.API_BASE_URL.trimEnd('/')}/api/mobile/didit/session") {
            header("Authorization", "Bearer ${active.accessToken}")
            header("Content-Type", "application/json")
            setBody("{}")
        }
        requireBackendSuccess(response, "verificação de identidade")
        response.body()
    }

    suspend fun recordVideoShare(videoId: String): Boolean {
        if (!configured || videoId.isBlank()) return false
        return postSocialEvent(
            "video_shares",
            VideoShareEventInsert(videoId = videoId, userId = session?.user?.id),
        )
    }

    private val mediaModerationPreferences by lazy {
        appContext.getSharedPreferences("afilishop_media_moderation", Context.MODE_PRIVATE)
    }

    suspend fun beginModeratedMedia(photoCount: Int): MediaUploadDraft? {
        val enabled = try {
            socialRpc<Boolean>("media_moderation_enabled", JsonObject(emptyMap()))
        } catch (error: BackendFailure) {
            // Compatibility during the explicitly deferred rollout only. An outage,
            // permission error or a missing RPC after activation never enables bypass.
            if (missingMediaRollout(error, mediaModerationPreferences.getBoolean("activated", false))) false
            else throw error
        }
        if (!enabled) return null
        mediaModerationPreferences.edit().putBoolean("activated", true).apply()
        return socialRpc("begin_media_upload", JsonObject(mapOf("_photo_count" to JsonPrimitive(photoCount))))
    }

    /**
     * Only an owner-authorized draft asset receives a 10-minute PUT URL for
     * PRIVATE R2 staging. No R2 credentials or public playback URL are used
     * until the server has inspected the entire bundle.
     */
    suspend fun uploadModeratedR2Asset(
        draft: MediaUploadDraft,
        path: String,
        contentUri: Uri,
        contentType: String,
        onProgress: (Int) -> Unit = {},
    ): Boolean {
        val activeSession = synchronizeSession() ?: return false
        val normalizedType = contentType.lowercase()
        if (path !in draft.paths || normalizedType !in setOf("image/jpeg", "video/mp4")) return false
        if ((path.endsWith(".jpg") && normalizedType != "image/jpeg") ||
            (path.endsWith(".mp4") && normalizedType != "video/mp4")) return false
        val bytes = mediaLength(contentUri)?.takeIf { it in 12L..41943040L }
            ?: return false
        val signed = client.post("$R2_BRIDGE_BASE_URL/media-moderation") {
            bearerAuth(activeSession.accessToken)
            header("Content-Type", "application/json")
            setBody(JsonObject(mapOf(
                "action" to JsonPrimitive("upload-url"),
                "id" to JsonPrimitive(draft.id),
                "path" to JsonPrimitive(path),
                "contentType" to JsonPrimitive(normalizedType),
                "sizeBytes" to JsonPrimitive(bytes),
            )))
            timeout { requestTimeoutMillis = 30_000; socketTimeoutMillis = 30_000 }
        }
        if (signed.status.value !in 200..299) return false
        val uploadUrl = runCatching { signed.body<R2ModeratedSignedPut>().uploadUrl }.getOrNull()
            ?: return false
        // Signed URLs always point at Cloudflare's S3 endpoint, never at an
        // arbitrary domain supplied by the response.
        val allowedHost = Regex("^[a-f0-9]{32}\\.r2\\.cloudflarestorage\\.com$")
        val parsed = runCatching { java.net.URI(uploadUrl) }.getOrNull() ?: return false
        if (parsed.scheme != "https" || !allowedHost.matches(parsed.host.orEmpty()) ||
            parsed.userInfo != null || parsed.fragment != null) return false
        val resolvedType = ContentType.parse(normalizedType)
        val upload = client.put(uploadUrl) {
            timeout { requestTimeoutMillis = 10 * 60_000; socketTimeoutMillis = 10 * 60_000 }
            setBody(object : OutgoingContent.ReadChannelContent() {
                override val contentType: ContentType = resolvedType
                override val contentLength: Long = bytes
                override fun readFrom(): ByteReadChannel {
                    val stream = appContext.contentResolver.openInputStream(contentUri)
                        ?: error("Não foi possível abrir a mídia selecionada.")
                    return UploadProgressInputStream(stream, bytes, onProgress).toByteReadChannel()
                }
            })
        }
        return upload.status.value in 200..299
    }

    suspend fun submitModeratedMedia(draft: MediaUploadDraft, request: SocialVideoInsert): MediaPublicationReceipt {
        val owner = session?.user?.id ?: error("Entre novamente para publicar.")
        // Save before submitting: a lost HTTP response can still have committed.
        mediaModerationPreferences.edit().putString("pending_$owner", draft.id).apply()
        val receipt = socialRpc<MediaPublicationReceipt>("submit_media_upload", JsonObject(mapOf(
            "_id" to JsonPrimitive(draft.id), "_post" to wireJson.encodeToJsonElement(request),
        )))
        kickMediaModeration(draft.id)
        return receipt
    }

    fun lastModeratedPublicationId(): String? = session?.user?.id?.let {
        mediaModerationPreferences.getString("pending_$it", null)
    }

    suspend fun mediaPublicationStatus(id: String): MediaPublicationReceipt {
        val receipt = socialRpc<MediaPublicationReceipt>("media_upload_status", JsonObject(mapOf("_id" to JsonPrimitive(id))))
        if (receipt.status == "approved") publicContentCache.invalidateVideos()
        if (receipt.status != "pending") session?.user?.id?.let { owner ->
            if (mediaModerationPreferences.getString("pending_$owner", null) == id)
                mediaModerationPreferences.edit().remove("pending_$owner").apply()
        }
        return receipt
    }

    private suspend fun kickMediaModeration(id: String) {
        try {
            client.post("$R2_BRIDGE_BASE_URL/media-moderation") {
                session?.accessToken?.let { bearerAuth(it) }
                header("Content-Type", "application/json")
                setBody(JsonObject(mapOf("id" to JsonPrimitive(id))))
            }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { /* The persisted queue and scheduler retry without the app. */ }
    }

    suspend fun publishVideo(
        request: SocialVideoInsert,
        thematicPublicationId: String? = null,
        thematicReceipt: String? = null,
    ): Result<Boolean> = runCatching {
        require(!publicationCategoryRequired(request.productId, request.productExternalUrl) || !request.categoryId.isNullOrBlank()) {
            "Escolha uma categoria para o produto."
        }
        val canIndex = thematicPublicationId != null && !thematicReceipt.isNullOrBlank() &&
            session?.user?.id == request.userId
        val published = if (canIndex) {
            val fields = wireJson.encodeToJsonElement(request) as JsonObject
            val payload = JsonObject(fields + ("id" to JsonPrimitive(requireNotNull(thematicPublicationId))))
            postTable("social_videos", payload)
        } else postTable("social_videos", request)
        if (published) publicContentCache.invalidateVideos()
        published
    }

    /** The signed receipt binds the topics to the approved video and its owner. */
    suspend fun indexPublishedVideo(owner: String, publicationId: String, receipt: String) {
        repeat(2) { attempt ->
            val token = session?.takeIf { it.user?.id == owner }?.accessToken ?: return
            val status = try {
                client.post("${BuildConfig.API_BASE_URL.trimEnd('/')}/api/mobile/video-check") {
                    bearerAuth(token)
                    header("Content-Type", "application/json")
                    setBody(JsonObject(mapOf(
                        "action" to JsonPrimitive("index"),
                        "videoId" to JsonPrimitive(publicationId),
                        "receipt" to JsonPrimitive(receipt),
                    )))
                    timeout { requestTimeoutMillis = 20_000 }
                }.status.value
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            if (status != null && status in 200..299) {
                try {
                    publicContentCache.invalidateVideos()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // The next scheduled refresh will pick up the server's topics.
                }
                return
            }
            if (status != null && status < 500 && status != 408 && status != 429) return
            if (attempt == 0) kotlinx.coroutines.delay(2_000L)
        }
    }

    suspend fun publishPhotoAlbum(request: SocialVideoInsert): Result<Boolean> = runCatching {
        if (!configured || session?.user?.id != request.userId) return@runCatching false
        val album = PhotoAlbum.fromVideoUrl(request.videoUrl) ?: return@runCatching false
        if (!album.storageDirectory.startsWith("${request.userId}/")) return@runCatching false
        val fields = wireJson.parseToJsonElement(wireJson.encodeToString(request)) as JsonObject
        suspend fun postPayload(payload: JsonObject) = client.post("$supabaseUrl/rest/v1/social_videos") {
            header("apikey", anonKey)
            session?.accessToken?.let { bearerAuth(it) }
            header("Content-Type", "application/json")
            header("Prefer", "resolution=ignore-duplicates,return=minimal")
            setBody(wireJson.encodeToString(payload))
        }
        val payload = JsonObject(fields + ("id" to JsonPrimitive(album.publicationId)))
        require(!publicationCategoryRequired(request.productId, request.productExternalUrl) || !request.categoryId.isNullOrBlank()) {
            "Escolha uma categoria para o produto."
        }
        val response = postPayload(payload)
        if (response.status.value !in 200..299) return@runCatching false
        // A retry uses the same primary key. Confirm ownership and the exact asset
        // bundle rather than treating an ignored conflict as a new publication.
        val published = getTable<SocialVideo>("social_videos", mapOf(
            "select" to "id,user_id,video_url", "id" to "eq.${album.publicationId}",
            "user_id" to "eq.${request.userId}", "limit" to "1",
        )).any { it.videoUrl == request.videoUrl && it.userId == request.userId }
        if (published) publicContentCache.invalidateVideos()
        published
    }

    suspend fun deleteOwnVideo(videoId: String): Boolean {
        val userId = session?.user?.id ?: return false
        if (videoId.isBlank()) return false
        // A 204 with no affected rows is not a confirmed deletion.
        val response = requestWithSessionRefresh(session?.accessToken, { token ->
            client.delete("$supabaseUrl/rest/v1/social_videos") {
                header("apikey", anonKey)
                token?.let { bearerAuth(it) }
                header("Prefer", "return=representation")
                url.parameters.append("id", "eq.$videoId")
                url.parameters.append("user_id", "eq.$userId")
                url.parameters.append("select", "id,user_id")
            }
        }, ::refreshAfterUnauthorized)
        requireBackendSuccess(response, "social_videos")
        val deleted = response.body<List<JsonObject>>().any {
            it["id"]?.jsonPrimitive?.contentOrNull == videoId &&
                it["user_id"]?.jsonPrimitive?.contentOrNull == userId
        }
        if (deleted) publicContentCache.invalidateVideos()
        return deleted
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
        return (response.status.value in 200..299).also { saved ->
            if (saved) AccountSettingsRepository.invalidate(userId)
        }
    }

    suspend fun recordProductClick(userId: String?, productId: String, source: String = "android"): Boolean {
        if (!configured) return false
        val payload = mapOf("user_id" to userId, "product_id" to productId, "source" to source)
        return postTable("product_clicks", payload)
    }

    suspend fun requestPasswordReset(email: String): Boolean {
        if (!configured) return false
        val normalizedEmail = email.trim()
        if (normalizedEmail.isBlank()) return false

        return runCatching {
            val response = client.post("$supabaseUrl/auth/v1/recover") {
                header("apikey", anonKey)
                header("Content-Type", "application/json")
                setBody(mapOf("email" to normalizedEmail))
            }
            response.status.value in 200..299
        }.getOrDefault(false)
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
        return patchTable("profiles", profile, mapOf("id" to "eq.$userId")).also { saved ->
            if (saved) AccountSettingsRepository.invalidate(userId)
        }
    }

    suspend fun loadProfile(userId: String): Profile? {
        if (!configured || userId.isBlank()) return null
        val profile = getPublicTable<Profile>("profiles_public", mapOf("select" to "id,display_name,avatar_url,bio,verification_type,is_admin,followers_count,following_count", "id" to "eq.$userId", "limit" to "1")).firstOrNull() ?: return null
        // The optional cover must not break existing profiles while its additive migration is pending.
        val cover = try {
            loadProfileCoverRow(userId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        return profile.copy(
            coverUrl = cover?.objectPath?.let(::profileCoverUrl),
            coverAudioEnabled = profileCoverAudioAllowed(userId, profile.isAdmin && cover?.audioEnabled == true),
        )
    }

    private fun profileCoverUrl(path: String) = "$supabaseUrl/storage/v1/object/public/profile-covers/$path"

    private suspend fun loadProfileCoverRow(userId: String): ProfileCoverRow? =
        getPublicTable<ProfileCoverRow>("profile_covers", mapOf(
            "select" to "*", "user_id" to "eq.$userId", "limit" to "1",
        )).firstOrNull()?.takeIf {
            validProfileCoverPath(userId, it.objectPath) &&
                (!isProfileCoverVideo(it.objectPath) || it.durationMs?.let { ms -> ms in 1..PROFILE_COVER_MAX_VIDEO_MS } == true)
        }

    private suspend fun loadProfileCoverPath(userId: String): String? = loadProfileCoverRow(userId)?.objectPath

    /** The database queues the exact replaced object atomically, including replacements on another device. */
    suspend fun flushProfileCoverCleanup(userId: String, legacyOldPath: String? = null) {
        if (session?.user?.id != userId) return
        try {
            kotlinx.coroutines.withTimeout(5_000L) {
                val pending = getTable<ProfileCoverCleanupRow>("profile_cover_object_cleanup", mapOf(
                    "select" to "object_path", "user_id" to "eq.$userId", "limit" to "3", "order" to "queued_at.asc",
                ))
                if (pending.isEmpty()) return@withTimeout
                val current = loadProfileCoverPath(userId)
                for (item in pending) {
                    if (session?.user?.id != userId) return@withTimeout
                    if (!validProfileCoverPath(userId, item.objectPath) || item.objectPath == current) continue
                    if (deleteStorageObject("profile-covers", item.objectPath)) {
                        val acknowledged = client.delete("$supabaseUrl/rest/v1/profile_cover_object_cleanup") {
                            header("apikey", anonKey)
                            session?.accessToken?.let { bearerAuth(it) }
                            url.parameters.append("user_id", "eq.$userId")
                            url.parameters.append("object_path", "eq.${item.objectPath}")
                        }
                        requireBackendSuccess(acknowledged, "limpeza da capa antiga")
                    }
                }
            }
        } catch (_: kotlinx.coroutines.TimeoutCancellationException) {
            // Retain the database job for the next own-profile visit.
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Images/GIFs still work before the new additive migration is applied.
            if (legacyOldPath != null && session?.user?.id == userId && validProfileCoverPath(userId, legacyOldPath)) {
                try {
                    if (legacyOldPath != loadProfileCoverPath(userId)) deleteStorageObject("profile-covers", legacyOldPath)
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { }
            }
        }
    }

    suspend fun claimProfileCoverAudio(ownerId: String): Boolean {
        if (ownerId != PROFILE_COVER_AUDIO_OWNER) return false
        val viewerId = session?.user?.id
        if (viewerId == ownerId) return false
        if (viewerId == null) return ProfileCoverAudioVisits(appContext).claimAnonymous(ownerId)
        return try {
            kotlinx.coroutines.withTimeout(4_000L) {
                socialRpc<Boolean>("claim_profile_cover_audio", JsonObject(mapOf("_profile_id" to JsonPrimitive(ownerId))))
            }
        } catch (cancelled: kotlinx.coroutines.TimeoutCancellationException) {
            false
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
    }

    suspend fun uploadProfileCover(userId: String, uri: Uri): ProfileCoverState = withContext(Dispatchers.IO) {
        require(configured && synchronizeSession()?.user?.id == userId) { "Entre novamente para alterar sua capa." }
        // Read/validate on IO, including providers that omit or misreport their size and MIME type.
        val media = appContext.contentResolver.openInputStream(uri)?.use(::readProfileCoverMedia)
            ?: error("Não foi possível abrir a capa escolhida.")
        val video = media.contentType == "video/mp4"
        val videoConfig = if (video) {
            try {
                socialRpc<ProfileCoverVideoConfig>("profile_cover_video_config", JsonObject(mapOf("_user_id" to JsonPrimitive(userId))))
                    .also { require(it.maxDurationMs == PROFILE_COVER_MAX_VIDEO_MS) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { throw IllegalArgumentException("Capas em vídeo precisam da nova migration no banco da Lovable.") }
        } else null
        val keepAudio = profileCoverAudioAllowed(userId, videoConfig?.audioEnabled == true)
        if (!video) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(media.bytes, 0, media.bytes.size, bounds)
            require(bounds.outWidth in 1..4096 && bounds.outHeight in 1..4096) {
                "Escolha uma imagem válida com até 4096 pixels de largura e altura."
            }
        }
        val oldPath = loadProfileCoverPath(userId)
        val path = "$userId/${UUID.randomUUID()}.${media.extension}"
        val staged = File.createTempFile("profile-cover-", ".${media.extension}", appContext.cacheDir)
        var saved = false
        var saveOutcomeUnknown = false
        var prepared: PreparedProfileCoverVideo? = null
        try {
            staged.writeBytes(media.bytes)
            if (video) prepared = prepareProfileCoverVideo(appContext, staged, keepAudio)
            require(synchronizeSession()?.user?.id == userId) { "Entre novamente para alterar sua capa." }
            val uploadedUrl = uploadObject("profile-covers", path, Uri.fromFile(prepared?.file ?: staged), media.contentType)
                ?: error("Não foi possível enviar a capa. Tente novamente.")
            require(synchronizeSession()?.user?.id == userId) { "Entre novamente para alterar sua capa." }
            // A lost response may follow a committed write: retain the object in that case.
            saveOutcomeUnknown = true
            val response = client.post("$supabaseUrl/rest/v1/profile_covers") {
                header("apikey", anonKey)
                session?.accessToken?.let { bearerAuth(it) }
                header("Content-Type", "application/json")
                header("Prefer", "resolution=merge-duplicates,return=minimal")
                url.parameters.append("on_conflict", "user_id")
                if (video) setBody(JsonObject(mapOf(
                    "user_id" to JsonPrimitive(userId),
                    "object_path" to JsonPrimitive(path),
                    "duration_ms" to JsonPrimitive(requireNotNull(prepared).durationMs),
                    "audio_enabled" to JsonPrimitive(prepared?.hasAudio == true),
                ))) else setBody(ProfileCoverRow(userId, path))
            }
            if (response.status.value !in 200..299) saveOutcomeUnknown = false
            requireBackendSuccess(response, "capa de perfil")
            saved = true
            flushProfileCoverCleanup(userId, oldPath)
            ProfileCoverState(uploadedUrl, prepared?.hasAudio == true)
        } finally {
            staged.delete()
            prepared?.file?.delete()
            if (!saved && !saveOutcomeUnknown) withContext(NonCancellable) {
                runCatching { deleteStorageObject("profile-covers", path) }
            }
        }
    }

    suspend fun removeProfileCover(userId: String) {
        require(configured && synchronizeSession()?.user?.id == userId) { "Entre novamente para alterar sua capa." }
        val oldPath = loadProfileCoverPath(userId)
        val response = client.delete("$supabaseUrl/rest/v1/profile_covers") {
            header("apikey", anonKey)
            session?.accessToken?.let { bearerAuth(it) }
            url.parameters.append("user_id", "eq.$userId")
        }
        requireBackendSuccess(response, "capa de perfil")
        flushProfileCoverCleanup(userId, oldPath)
    }

    suspend fun loadCommercialAccount(userId: String): CommercialAccountApplication? {
        if (!configured || userId.isBlank()) return null
        return runCatching {
            getTable<CommercialAccountApplication>(
                "commercial_accounts",
                mapOf(
                    "select" to "user_id,account_type,company_name,cnpj,website,segment,status,billing_status,billing_expires_at,billing_provider,review_note,approved_at,approved_by,created_at,updated_at",
                    "user_id" to "eq.$userId",
                    "limit" to "1",
                ),
            ).firstOrNull()
        }.getOrNull()
    }

    suspend fun loadCommercialDocuments(userId: String): List<CommercialAccountDocument> {
        if (!configured || userId.isBlank()) return emptyList()
        return runCatching {
            getTable<CommercialAccountDocument>(
                "commercial_account_documents",
                mapOf(
                    "select" to "id,user_id,kind,storage_path,file_name,content_type,size_bytes,created_at,updated_at",
                    "user_id" to "eq.$userId",
                    "order" to "created_at.asc",
                    "limit" to "20",
                ),
            )
        }.getOrElse { emptyList() }
    }

    suspend fun uploadCommercialDocument(
        kind: String,
        contentUri: Uri,
        fileName: String,
        contentType: String,
        sizeBytes: Long,
    ): Result<CommercialAccountDocument> = runCatching {
        val userId = session?.user?.id ?: error("Faça login para enviar os documentos.")
        val safeKind = kind.takeIf {
            it in setOf("responsible_id", "activity_proof", "address_proof")
        } ?: error("Tipo de documento inválido.")
        val normalizedType = contentType.lowercase()
        if (normalizedType !in setOf(
                "image/jpeg",
                "image/png",
                "image/webp",
                "application/pdf",
            )
        ) {
            error("Formato inválido. Envie PDF, JPG, PNG ou WebP.")
        }
        if (sizeBytes <= 0L || sizeBytes > 10L * 1024L * 1024L) {
            error("O documento deve ter no máximo 10 MB.")
        }

        val previous = loadCommercialDocuments(userId).firstOrNull { it.kind == safeKind }
        val extension = when (normalizedType) {
            "application/pdf" -> "pdf"
            "image/png" -> "png"
            "image/webp" -> "webp"
            else -> "jpg"
        }
        val storagePath = "$userId/$safeKind-${UUID.randomUUID()}.$extension"
        val uploaded = uploadPrivateObject(
            bucket = "commercial-documents",
            path = storagePath,
            contentUri = contentUri,
            contentType = normalizedType,
            maxBytes = 10L * 1024L * 1024L,
        )
        if (!uploaded) error("Não foi possível enviar o documento.")

        val safeFileName = fileName.trim().take(180).ifBlank { "$safeKind.$extension" }
        val metadataSaved = postTable(
            "commercial_account_documents",
            JsonObject(
                mapOf(
                    "user_id" to JsonPrimitive(userId),
                    "kind" to JsonPrimitive(safeKind),
                    "storage_path" to JsonPrimitive(storagePath),
                    "file_name" to JsonPrimitive(safeFileName),
                    "content_type" to JsonPrimitive(normalizedType),
                    "size_bytes" to JsonPrimitive(sizeBytes),
                ),
            ),
            onConflict = "user_id,kind",
        )
        if (!metadataSaved) {
            deleteStorageObject("commercial-documents", storagePath)
            error("Não foi possível registrar o documento.")
        }

        previous?.storagePath
            ?.takeIf { it.isNotBlank() && it != storagePath }
            ?.let { oldPath ->
                runCatching { deleteStorageObject("commercial-documents", oldPath) }
            }

        loadCommercialDocuments(userId)
            .firstOrNull { it.kind == safeKind }
            ?: error("Documento enviado, mas não foi possível sincronizar o cadastro.")
    }

    suspend fun createCommercialDocumentSignedUrl(storagePath: String): String? {
        if (!configured || storagePath.isBlank()) return null
        val token = session?.accessToken ?: return null
        return runCatching {
            val response = client.post(
                "$supabaseUrl/storage/v1/object/sign/commercial-documents/$storagePath",
            ) {
                header("apikey", anonKey)
                bearerAuth(token)
                header("Content-Type", "application/json")
                setBody(JsonObject(mapOf("expiresIn" to JsonPrimitive(600))))
            }
            if (response.status.value !in 200..299) return@runCatching null
            val payload = response.body<JsonObject>()
            val signed = (payload["signedURL"] as? JsonPrimitive)?.contentOrNull
                ?: (payload["signedUrl"] as? JsonPrimitive)?.contentOrNull
                ?: return@runCatching null
            if (signed.startsWith("http://") || signed.startsWith("https://")) {
                signed
            } else {
                "$supabaseUrl/storage/v1$signed"
            }
        }.getOrNull()
    }

    private suspend fun uploadPrivateObject(
        bucket: String,
        path: String,
        contentUri: Uri,
        contentType: String,
        maxBytes: Long,
    ): Boolean {
        val token = session?.accessToken ?: return false
        val objectLength = runCatching {
            appContext.contentResolver.openAssetFileDescriptor(contentUri, "r")
                ?.use { descriptor -> descriptor.length.takeIf { it >= 0L } }
        }.getOrNull() ?: return false
        if (objectLength <= 0L || objectLength > maxBytes) return false

        val resolvedContentType = runCatching { ContentType.parse(contentType) }
            .getOrDefault(ContentType.Application.OctetStream)
        val response = client.post("$supabaseUrl/storage/v1/object/$bucket/$path") {
            header("apikey", anonKey)
            bearerAuth(token)
            header("x-upsert", "false")
            timeout {
                requestTimeoutMillis = 2 * 60_000
                socketTimeoutMillis = 2 * 60_000
            }
            setBody(
                object : OutgoingContent.ReadChannelContent() {
                    override val contentType: ContentType = resolvedContentType
                    override val contentLength: Long = objectLength

                    override fun readFrom(): ByteReadChannel {
                        val stream = appContext.contentResolver.openInputStream(contentUri)
                            ?: error("Não foi possível abrir o documento selecionado.")
                        return stream.toByteReadChannel()
                    }
                },
            )
        }
        return response.status.value in 200..299
    }

    suspend fun submitCommercialAccount(
        accountType: String,
        companyName: String,
        cnpj: String?,
        website: String?,
        segment: String,
    ): Result<CommercialAccountApplication> = runCatching {
        val userId = session?.user?.id ?: error("Faça login para solicitar a conta comercial.")
        val token = session?.accessToken ?: error("Sessão expirada.")
        val response = client.post("$supabaseUrl/rest/v1/rpc/submit_commercial_account") {
            header("apikey", anonKey)
            bearerAuth(token)
            header("Content-Type", "application/json")
            setBody(
                mapOf(
                    "_account_type" to accountType.trim().take(40),
                    "_company_name" to companyName.trim().take(120),
                    "_cnpj" to cnpj?.filter(Char::isDigit)?.take(14),
                    "_website" to website?.trim()?.take(300),
                    "_segment" to segment.trim().take(80),
                ),
            )
        }
        if (response.status.value !in 200..299) {
            error(response.bodyAsText().ifBlank { "Não foi possível enviar a solicitação." })
        }
        loadCommercialAccount(userId) ?: error("Solicitação enviada, mas o status ainda não foi sincronizado.")
    }

    suspend fun loadAdminData(): Result<AdminResponse> = runCatching {
        // Painel administrativo usa as mesmas tabelas/RLS do Supabase.
        loadAdminDataDirect()
    }

    private suspend fun loadAdminDataDirect(): AdminResponse {
        val userId = session?.user?.id ?: error("Sessão administrativa ausente.")
        if (!isAdmin(userId)) error("Acesso administrativo negado.")

        return coroutineScope {
            val productsDeferred = async {
                runCatching {
                    getTable<JsonObject>(
                        "products",
                        mapOf("select" to "id", "limit" to "1000"),
                    ).size
                }.getOrDefault(0)
            }
            val videosDeferred = async {
                runCatching {
                    getTable<JsonObject>(
                        "social_videos",
                        mapOf("select" to "id", "is_active" to "eq.true", "limit" to "1000"),
                    ).size
                }.getOrDefault(0)
            }
            val usersDeferred = async {
                runCatching {
                    getTable<AdminUser>(
                        "profiles",
                        mapOf(
                            "select" to "id,display_name,avatar_url,created_at,is_banned,posting_paused,status",
                            "order" to "created_at.desc",
                            "limit" to "100",
                        ),
                    )
                }.getOrElse { emptyList() }
            }
            val moderationVideosDeferred = async {
                getTable<SocialVideo>("social_videos", mapOf("select" to "*", "order" to "created_at.desc", "limit" to "100"))
            }
            val bannersDeferred = async {
                runCatching {
                    getTable<AdminBanner>(
                        "banners",
                        mapOf(
                            "select" to "id,type,title,subtitle,media_url,link_url,is_active,sort_order",
                            "order" to "sort_order.asc",
                            "limit" to "100",
                        ),
                    )
                }.getOrElse { emptyList() }
            }
            val unreadDeferred = async {
                runCatching {
                    getTable<JsonObject>(
                        "notifications",
                        mapOf("select" to "id", "read_at" to "is.null", "limit" to "1000"),
                    ).size
                }.getOrDefault(0)
            }
            val livesDeferred = async {
                runCatching {
                    getTable<JsonObject>(
                        "lives",
                        mapOf("select" to "id", "is_live" to "eq.true", "limit" to "1000"),
                    ).size
                }.getOrDefault(0)
            }
            val plansDeferred = async {
                runCatching {
                    getTable<SubscriptionPlan>(
                        "subscription_plans",
                        mapOf(
                            "select" to "id,code,name,price_brl,slots,tier,duration_days,is_active,benefits",
                            "order" to "tier.asc",
                            "limit" to "100",
                        ),
                    )
                }.getOrElse { emptyList() }
            }
            val settingsDeferred = async {
                runCatching {
                    getTable<JsonObject>(
                        "site_settings",
                        mapOf(
                            "select" to "key,value",
                            "key" to "in.(premium_extra_slot_price,vip_extra_search_price,commercial_monthly_price,commercial_base_slots,commercial_extra_slot_price,commercial_qualified_view_price,commercial_min_campaign_budget,video_watch_reward_points,video_watch_daily_cap)",
                            "limit" to "100",
                        ),
                    )
                }.getOrElse { emptyList() }
            }
            val commercialAccountsDeferred = async {
                runCatching {
                    getTable<CommercialAccountApplication>(
                        "commercial_accounts",
                        mapOf(
                            "select" to "user_id,account_type,company_name,cnpj,website,segment,status,billing_status,billing_expires_at,billing_provider,review_note,approved_at,approved_by,created_at,updated_at",
                            "order" to "created_at.desc",
                            "limit" to "200",
                        ),
                    )
                }.getOrElse { emptyList() }
            }
            val commercialDocumentsDeferred = async {
                runCatching {
                    getTable<CommercialAccountDocument>(
                        "commercial_account_documents",
                        mapOf(
                            "select" to "id,user_id,kind,storage_path,file_name,content_type,size_bytes,created_at,updated_at",
                            "order" to "created_at.asc",
                            "limit" to "1000",
                        ),
                    )
                }.getOrElse { emptyList() }
            }

            val users = usersDeferred.await()
            val settings = settingsDeferred.await().associateBy {
                (it["key"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            }

            fun setting(
                key: String,
                label: String,
                description: String,
                defaultValue: Double,
                type: String = "currency",
            ): AdminMonetizationSetting {
                val value = settings[key]?.get("value").doubleFrom() ?: defaultValue
                return AdminMonetizationSetting(
                    key = key,
                    label = label,
                    description = description,
                    value = value,
                    valueType = type,
                )
            }

            AdminResponse(
                moderationVideos = moderationVideosDeferred.await(),
                ok = true,
                stats = AdminStats(
                    products = productsDeferred.await(),
                    videos = videosDeferred.await(),
                    users = users.size,
                    unreadNotifications = unreadDeferred.await(),
                    activeLives = livesDeferred.await(),
                ),
                users = users,
                banners = bannersDeferred.await(),
                plans = plansDeferred.await(),
                commercialAccounts = commercialAccountsDeferred.await()
                    .sortedWith(
                        compareBy<CommercialAccountApplication> {
                            when (it.status.lowercase()) {
                                "pending" -> 0
                                "approved" -> 1
                                "rejected" -> 2
                                else -> 3
                            }
                        }.thenByDescending { it.createdAt.orEmpty() },
                    ),
                commercialDocuments = commercialDocumentsDeferred.await(),
                monetization = listOf(
                    setting("premium_extra_slot_price", "Slot extra VIP", "Preço unitário de um slot adicional de produto.", 4.90),
                    setting("vip_extra_search_price", "Busca extra da IA VIP", "Preço de cada busca adicional da IA.", 3.00),
                    setting("commercial_monthly_price", "Conta comercial mensal", "Mensalidade da conta comercial.", 19.90),
                    setting("commercial_base_slots", "Slots incluídos", "Quantidade de anúncios simultâneos incluídos.", 3.0, "integer"),
                    setting("commercial_extra_slot_price", "Slot extra comercial", "Preço mensal por slot adicional.", 4.90),
                    setting("commercial_qualified_view_price", "Visualização qualificada", "Valor cobrado por visualização qualificada.", 0.02),
                    setting("commercial_min_campaign_budget", "Orçamento mínimo", "Valor mínimo para iniciar uma campanha.", 10.00),
                    setting("video_watch_reward_points", "Moedas por vídeo", "Moedas creditadas por visualização recompensada.", 1.0, "integer"),
                    setting("video_watch_daily_cap", "Limite diário de recompensas", "Máximo diário de vídeos recompensados por usuário.", 20.0, "integer"),
                ),
            )
        }
    }

    suspend fun adminAction(request: AdminActionRequest): Result<Boolean> = runCatching {
        if (!adminActionDirect(request)) {
            error("Ação administrativa rejeitada pelo Supabase.")
        }
        true
    }

    private suspend fun adminActionDirect(request: AdminActionRequest): Boolean {
        val userId = session?.user?.id ?: return false
        if (!isAdmin(userId)) return false

        return when (request.action) {
            "deactivate_video" -> {
                val id = request.id ?: return false
                socialRpc<Boolean>("admin_deactivate_video", JsonObject(mapOf("_video_id" to JsonPrimitive(id))))
            }
            "create_banner" -> {
                val mediaUrl = request.mediaUrl ?: return false
                val payload = linkedMapOf<String, JsonElement>(
                    "type" to JsonPrimitive(request.type ?: "image"),
                    "media_url" to JsonPrimitive(mediaUrl),
                    "is_active" to JsonPrimitive(request.isActive ?: true),
                    "sort_order" to JsonPrimitive(request.sortOrder ?: 0),
                )
                request.title?.takeIf { it.isNotBlank() }?.let { payload["title"] = JsonPrimitive(it) }
                request.subtitle?.takeIf { it.isNotBlank() }?.let { payload["subtitle"] = JsonPrimitive(it) }
                request.linkUrl?.takeIf { it.isNotBlank() }?.let { payload["link_url"] = JsonPrimitive(it) }
                postTable("banners", JsonObject(payload))
            }
            "update_banner" -> {
                val id = request.id ?: return false
                val payload = linkedMapOf<String, JsonElement>()
                request.isActive?.let { payload["is_active"] = JsonPrimitive(it) }
                request.type?.let { payload["type"] = JsonPrimitive(it) }
                request.title?.let { payload["title"] = JsonPrimitive(it) }
                request.subtitle?.let { payload["subtitle"] = JsonPrimitive(it) }
                request.mediaUrl?.let { payload["media_url"] = JsonPrimitive(it) }
                request.linkUrl?.let { payload["link_url"] = JsonPrimitive(it) }
                request.sortOrder?.let { payload["sort_order"] = JsonPrimitive(it) }
                payload.isNotEmpty() && patchTable(
                    "banners",
                    JsonObject(payload),
                    mapOf("id" to "eq.$id"),
                )
            }
            "delete_banner" -> {
                val id = request.id ?: return false
                deleteTable("banners", mapOf("id" to "eq.$id"))
            }
            "update_plan_pricing" -> {
                val id = request.id ?: return false
                val payload = linkedMapOf<String, JsonElement>()
                request.priceBrl?.let { payload["price_brl"] = JsonPrimitive(it) }
                request.slots?.let { payload["slots"] = JsonPrimitive(it) }
                request.durationDays?.let { payload["duration_days"] = JsonPrimitive(it) }
                request.isActive?.let { payload["is_active"] = JsonPrimitive(it) }
                payload.isNotEmpty() && patchTable(
                    "subscription_plans",
                    JsonObject(payload),
                    mapOf("id" to "eq.$id"),
                )
            }
            "update_monetization_setting" -> {
                val key = request.key ?: return false
                val value = request.numericValue ?: return false
                postTable(
                    "site_settings",
                    JsonObject(
                        mapOf(
                            "key" to JsonPrimitive(key),
                            "value" to JsonPrimitive(value),
                        ),
                    ),
                    onConflict = "key",
                )
            }
            "approve_commercial_account" -> {
                val targetUserId = request.userId ?: return false
                val pendingRequest = runCatching {
                    getTable<JsonObject>(
                        "commercial_accounts",
                        mapOf(
                            "select" to "user_id,status",
                            "user_id" to "eq.$targetUserId",
                            "status" to "eq.pending",
                            "limit" to "1",
                        ),
                    ).isNotEmpty()
                }.getOrDefault(false)
                if (!pendingRequest) return false

                val requiredDocuments = runCatching {
                    getTable<CommercialAccountDocument>(
                        "commercial_account_documents",
                        mapOf(
                            "select" to "id,user_id,kind,storage_path,file_name,content_type,size_bytes,created_at,updated_at",
                            "user_id" to "eq.$targetUserId",
                            "kind" to "in.(responsible_id,activity_proof)",
                            "limit" to "10",
                        ),
                    )
                }.getOrElse { emptyList() }
                val kinds = requiredDocuments.map { it.kind }.toSet()
                if (!kinds.containsAll(setOf("responsible_id", "activity_proof"))) return false

                val saved = patchTable(
                    "commercial_accounts",
                    JsonObject(
                        mapOf(
                            "status" to JsonPrimitive("approved"),
                            "approved_at" to JsonPrimitive(Instant.now().toString()),
                            "approved_by" to JsonPrimitive(userId),
                            "review_note" to JsonPrimitive(request.reviewNote ?: ""),
                        ),
                    ),
                    mapOf(
                        "user_id" to "eq.$targetUserId",
                        "status" to "eq.pending",
                    ),
                )
                if (saved) {
                    runCatching {
                        postTable(
                            "notifications",
                            JsonObject(
                                mapOf(
                                    "user_id" to JsonPrimitive(targetUserId),
                                    "title" to JsonPrimitive("Conta comercial aprovada"),
                                    "body" to JsonPrimitive("Sua solicitação foi aprovada. Abra Conta comercial e finalize a assinatura pela Google Play."),
                                    "type" to JsonPrimitive("admin"),
                                    "link" to JsonPrimitive("/commercial-account"),
                                    "is_system_protected" to JsonPrimitive(true),
                                ),
                            ),
                        )
                    }
                }
                saved
            }
            "reject_commercial_account" -> {
                val targetUserId = request.userId ?: return false
                val pendingRequest = runCatching {
                    getTable<JsonObject>(
                        "commercial_accounts",
                        mapOf(
                            "select" to "user_id,status",
                            "user_id" to "eq.$targetUserId",
                            "status" to "eq.pending",
                            "limit" to "1",
                        ),
                    ).isNotEmpty()
                }.getOrDefault(false)
                if (!pendingRequest) return false

                val note = request.reviewNote ?: "Solicitação não aprovada. Revise os dados e envie novamente."
                val saved = patchTable(
                    "commercial_accounts",
                    JsonObject(
                        mapOf(
                            "status" to JsonPrimitive("rejected"),
                            "approved_at" to JsonNull,
                            "approved_by" to JsonNull,
                            "review_note" to JsonPrimitive(note),
                        ),
                    ),
                    mapOf(
                        "user_id" to "eq.$targetUserId",
                        "status" to "eq.pending",
                    ),
                )
                if (saved) {
                    runCatching {
                        postTable(
                            "notifications",
                            JsonObject(
                                mapOf(
                                    "user_id" to JsonPrimitive(targetUserId),
                                    "title" to JsonPrimitive("Solicitação comercial revisada"),
                                    "body" to JsonPrimitive(note),
                                    "type" to JsonPrimitive("admin"),
                                    "link" to JsonPrimitive("/commercial-account"),
                                    "is_system_protected" to JsonPrimitive(true),
                                ),
                            ),
                        )
                    }
                }
                saved
            }
            else -> false
        }
    }

    suspend fun isAdmin(userId: String): Boolean = adminAccess(userId) == true

    suspend fun adminAccess(userId: String): Boolean? {
        if (!configured || session?.user?.id != userId) return null
        return try {
            getTable<UserRole>("user_roles", mapOf(
                "select" to "user_id,role", "user_id" to "eq.$userId",
                "role" to "eq.admin", "limit" to "1",
            )).isNotEmpty()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Mesma autoridade usada pelo site para VIP: inclui plano ativo, expiração
     * e os papéis admin/editor. O Android não inventa regras locais.
     */
    suspend fun confirmedTier(userId: String): Int {
        require(userId.isNotBlank() && configured)
        return socialRpc<Int>("effective_tier", JsonObject(mapOf("_user_id" to JsonPrimitive(userId)))).coerceAtLeast(0)
    }

    suspend fun loadEffectiveTier(userId: String): Int = try {
        confirmedTier(userId)
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
    } catch (_: Exception) { 0 }

    suspend fun loadNotifications(userId: String): List<NotificationItem> {
        if (!configured || userId.isBlank()) return emptyList()
        runCatching { socialRpc<JsonElement>("refresh_smart_notifications", JsonObject(emptyMap())) }
        return socialRpc<List<NotificationItem>>("active_notifications_get", JsonObject(emptyMap()))
            .filter { com.afilishop.app.notifications.notificationDestination(it.link) != null }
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
        if (!configured || userId.isBlank() || token.isBlank()) return false
        return postTable("user_push_tokens", PushTokenPayload(userId, token, "android"), onConflict = "token")
    }

    suspend fun updateNotificationPreferences(userId: String, allowPromo: Boolean, allowPriceAlerts: Boolean): Boolean {
        if (!configured || userId.isBlank()) return false
        return upsertTable(
            "notification_preferences",
            NotificationPreferencesPayload(userId, allowPromo, allowPriceAlerts),
            onConflict = "user_id",
        ).also { saved ->
            if (saved) AccountSettingsRepository.invalidate(userId)
        }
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

    suspend fun clearNotifications(
        userId: String,
        notifications: List<NotificationItem>,
    ): Boolean {
        if (!configured || userId.isBlank()) return false

        val removable = notifications.filterNot { it.isSystemProtected }
        if (removable.isEmpty()) return true

        val personalIds = removable
            .filterNot { it.isBroadcast }
            .map { it.id }
            .filter { it.isNotBlank() }
            .distinct()

        val broadcast = removable
            .filter { it.isBroadcast && it.id.isNotBlank() }
            .distinctBy { it.id }

        val personalOk = personalIds.isEmpty() || deleteTable(
            "notifications",
            mapOf(
                "user_id" to "eq.$userId",
                "id" to "in.(${personalIds.joinToString(",")})",
                "is_system_protected" to "eq.false",
            ),
        )

        val now = Instant.now().toString()
        val broadcastOk = broadcast.isEmpty() || upsertTable(
            "notification_user_states",
            broadcast.map { item ->
                NotificationUserStatePayload(
                    notificationId = item.id,
                    userId = userId,
                    readAt = item.readAt ?: now,
                    dismissedAt = now,
                )
            },
            onConflict = "notification_id,user_id",
        )

        return personalOk && broadcastOk
    }

    suspend fun deletePushToken(userId: String, token: String): Boolean {
        if (!configured || userId.isBlank() || token.isBlank()) return false
        return deleteTable(
            "user_push_tokens",
            mapOf("user_id" to "eq.$userId", "token" to "eq.$token"),
        )
    }

    data class VideoPublicationCheck(val allowed: Boolean, val reason: String, val indexReceipt: String? = null)

    /** Safety check before upload/publish. Three frames catch violations outside the opening. */
    suspend fun checkVideoBeforePublish(
        text: String,
        videoUrl: String?,
        thumbnailUrl: String?,
        localVideoUri: Uri? = null,
        publicationId: String? = null,
    ): VideoPublicationCheck {
        val token = session?.accessToken ?: return VideoPublicationCheck(true, "")
        return runCatching {
            val captureStart = android.os.SystemClock.elapsedRealtime()
            val images = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                captureFrameDataUrls(videoUrl, thumbnailUrl, localVideoUri)
            }
            if (BuildConfig.DEBUG) {
                val elapsed = android.os.SystemClock.elapsedRealtime() - captureStart
                android.util.Log.d("AfiliVideoTiming", "frames=${images.size} captureMs=$elapsed")
            }
            val payload = JsonObject(buildMap {
                put("text", JsonPrimitive(text.take(5000)))
                put("images", JsonArray(images.map(::JsonPrimitive)))
                publicationId?.let { put("publicationId", JsonPrimitive(it)) }
            })
            val checkStart = android.os.SystemClock.elapsedRealtime()
            val response = try {
                client.post("${BuildConfig.API_BASE_URL.trimEnd('/')}/api/mobile/video-check") {
                    bearerAuth(token)
                    header("Content-Type", "application/json")
                    setBody(payload)
                    timeout { requestTimeoutMillis = 45_000 }
                }
            } finally {
                if (BuildConfig.DEBUG) {
                    val elapsed = android.os.SystemClock.elapsedRealtime() - checkStart
                    android.util.Log.d("AfiliVideoTiming", "videoCheckMs=$elapsed")
                }
            }
            if (response.status.value !in 200..299) return@runCatching VideoPublicationCheck(true, "")
            val body = Json.parseToJsonElement(response.bodyAsText()) as JsonObject
            val allowed = (body["allowed"] as? JsonPrimitive)?.booleanOrNull ?: true
            val reason = (body["reason"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            val message = (body["message"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            val checked = (body["checked"] as? JsonPrimitive)?.booleanOrNull == true
            val receipt = (body["indexReceipt"] as? JsonPrimitive)?.contentOrNull
                ?.takeIf { allowed && checked && it.isNotBlank() && it.length <= 4096 }
            VideoPublicationCheck(allowed, reason.ifBlank { message }, receipt)
        }.getOrElse {
            if (it is CancellationException) throw it
            VideoPublicationCheck(true, "")
        }
    }

    private fun captureFrameDataUrls(videoUrl: String?, thumbnailUrl: String?, localVideoUri: Uri?): List<String> {
        val images = mutableListOf<String>()
        fun encode(frame: android.graphics.Bitmap) {
            try {
                bitmapToDataUrl(frame)?.let(images::add)
            } finally {
                frame.recycle()
            }
        }
        if (localVideoUri != null || !videoUrl.isNullOrBlank()) {
            val retriever = android.media.MediaMetadataRetriever()
            try {
                when {
                    localVideoUri?.scheme == "file" -> retriever.setDataSource(localVideoUri.path)
                    localVideoUri != null -> appContext.contentResolver.openFileDescriptor(localVideoUri, "r")
                        ?.use { pfd -> retriever.setDataSource(pfd.fileDescriptor) }
                        ?: retriever.setDataSource(appContext, localVideoUri)
                    else -> retriever.setDataSource(videoUrl, HashMap())
                }
                val durationMs = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 2_000L
                val timesMs = listOf(200L, durationMs / 2, (durationMs - 500L).coerceAtLeast(200L)).distinct()
                for (timeMs in timesMs) {
                    val timeUs = timeMs * 1_000L
                    val option = android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                    val sample = if (android.os.Build.VERSION.SDK_INT >= 27) {
                        runCatching { retriever.getScaledFrameAtTime(timeUs, option, 512, 512) }.getOrNull()
                    } else null
                    val frame = sample ?: runCatching { retriever.getFrameAtTime(timeUs, option) }.getOrNull()
                    frame?.let(::encode)
                }
            } catch (_: Exception) {
            } finally { runCatching { retriever.release() } }
        }
        if (images.isEmpty() && !thumbnailUrl.isNullOrBlank()) {
            runCatching { java.net.URL(thumbnailUrl).openStream().use { android.graphics.BitmapFactory.decodeStream(it) } }
                .getOrNull()?.let(::encode)
        }
        return images
    }

    private fun bitmapToDataUrl(src: android.graphics.Bitmap): String? {
        return runCatching {
            val scale = 512f / maxOf(src.width, src.height).coerceAtLeast(1)
            val scaled = if (scale < 1f) android.graphics.Bitmap.createScaledBitmap(src, (src.width * scale).toInt().coerceAtLeast(1), (src.height * scale).toInt().coerceAtLeast(1), true) else src
            val out = java.io.ByteArrayOutputStream()
            try {
                check(scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 70, out))
                "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            } finally {
                if (scaled !== src) scaled.recycle()
            }
        }.getOrNull()
    }

    private fun mediaLength(uri: Uri): Long? {
        if (uri.scheme == "file") return uri.path?.let { java.io.File(it).length() }
        return appContext.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length.takeIf { size -> size >= 0 } }
    }

    suspend fun uploadObject(
        bucket: String,
        path: String,
        contentUri: Uri,
        contentType: String,
        onProgress: (Int) -> Unit = {},
    ): String? {
        if (!configured || bucket.isBlank() || path.isBlank()) return null

        // Photo bundles and approved moderation bundles keep every asset on the
        // same Storage origin. Legacy standalone videos still use the R2 bridge.
        if (bucket == "videos" && contentType.lowercase().startsWith("video/") && !usesSupabaseVideoPath(path)) {
            return uploadVideoToR2(path, contentUri, contentType, onProgress)
        }

        val resolvedContentType = runCatching { ContentType.parse(contentType) }
            .getOrDefault(ContentType.Application.OctetStream)
        val objectLength = runCatching {
            mediaLength(contentUri)?.takeIf { it >= 0 }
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

    private suspend fun uploadVideoToR2(
        path: String,
        contentUri: Uri,
        contentType: String,
        onProgress: (Int) -> Unit,
    ): String? {
        val activeSession = synchronizeSession() ?: return null
        val objectLength = runCatching {
            mediaLength(contentUri)?.takeIf { it > 0 }
        }.getOrNull() ?: return null

        onProgress(0)
        videoUploadNotifications.showStarted()

        val presign = client.post("$R2_BRIDGE_BASE_URL/r2-upload-url") {
            bearerAuth(activeSession.accessToken)
            header("Content-Type", "application/json")
            timeout {
                requestTimeoutMillis = 30_000
                socketTimeoutMillis = 30_000
            }
            setBody(
                R2UploadUrlRequest(
                    fileName = path.substringAfterLast('/'),
                    contentType = contentType.lowercase(),
                    sizeBytes = objectLength,
                    path = path,
                ),
            )
        }
        if (presign.status.value !in 200..299) {
            videoUploadNotifications.showFailed()
            return null
        }

        val target = runCatching { presign.body<R2UploadUrlResponse>() }.getOrNull()
        if (target == null || target.uploadUrl.isBlank() || target.playbackUrl.isBlank()) {
            videoUploadNotifications.showFailed()
            return null
        }

        val resolvedContentType = runCatching { ContentType.parse(contentType) }
            .getOrDefault(ContentType.Application.OctetStream)

        val upload = runCatching {
            client.put(target.uploadUrl) {
                timeout {
                    requestTimeoutMillis = 10 * 60_000
                    socketTimeoutMillis = 10 * 60_000
                }
                setBody(
                    object : OutgoingContent.ReadChannelContent() {
                        override val contentType: ContentType = resolvedContentType
                        override val contentLength: Long = objectLength

                        override fun readFrom(): ByteReadChannel {
                            val stream = appContext.contentResolver.openInputStream(contentUri)
                                ?: error("Não foi possível abrir o vídeo selecionado.")
                            return UploadProgressInputStream(stream, objectLength) { progress ->
                                onProgress(progress)
                                videoUploadNotifications.showProgress(progress)
                            }.toByteReadChannel()
                        }
                    },
                )
            }
        }.getOrElse {
            videoUploadNotifications.showFailed()
            return null
        }

        return if (upload.status.value in 200..299) {
            onProgress(100)
            videoUploadNotifications.showCompleted()
            target.playbackUrl
        } else {
            videoUploadNotifications.showFailed()
            null
        }
    }

    fun cancelVideoUploadNotification() {
        videoUploadNotifications.cancel()
    }

    suspend fun deleteStorageObject(bucket: String, path: String): Boolean {
        if (!configured || bucket.isBlank() || path.isBlank()) return false

        if (bucket == "profile-covers") {
            val activeSession = session ?: return false
            val ownerId = activeSession.user?.id ?: return false
            return deleteProfileCoverObject(client, supabaseUrl, anonKey, activeSession.accessToken, ownerId, path)
        }

        val extension = path.substringAfterLast('.', "").lowercase()
        val isR2Video = bucket == "videos" &&
            "/posts/" in path &&
            !usesSupabaseVideoPath(path) &&
            extension in setOf("mp4", "m4v", "mov", "webm", "mkv", "3gp", "3g2", "ts", "mts", "m2ts")
        if (isR2Video) {
            return deleteR2Video(path)
        }

        return runCatching {
            val response = client.delete("$supabaseUrl/storage/v1/object/$bucket/$path") {
                header("apikey", anonKey)
                session?.accessToken?.let { bearerAuth(it) }
            }
            response.status.value in 200..299 || response.status == HttpStatusCode.NotFound
        }.getOrDefault(false)
    }

    private suspend fun deleteR2Video(path: String): Boolean {
        val activeSession = synchronizeSession() ?: return false
        return runCatching {
            val response = client.post("$R2_BRIDGE_BASE_URL/r2-delete") {
                bearerAuth(activeSession.accessToken)
                header("Content-Type", "application/json")
                setBody(R2DeleteRequest(path))
            }
            response.status.value in 200..299 || response.status == HttpStatusCode.NotFound
        }.getOrDefault(false)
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
        require((session ?: restoreSession())?.user?.id == senderId) { "Sua sessão expirou. Entre novamente." }
        return socialRpc<SocialModerationReceipt>("submit_social_text", socialTextSubmission("message", conversationId, content))
            .requireAccepted().accepted
    }

    override suspend fun listLiveRooms(): List<LiveRoom> {
        if (!configured) return emptyList()
        val rooms = getTable<LiveRoom>("lives", mapOf("select" to "*", "is_live" to "eq.true", "started_at" to "gte.${java.time.Instant.now().minusSeconds(14400)}", "order" to "started_at.desc", "limit" to "40"))
        val profiles = livePeople(rooms.mapNotNull { it.hostId })
        return rooms.map { room -> room.copy(host = profiles[room.hostId]?.let {
            Profile(it.id, displayName = it.displayName, avatarUrl = it.avatarUrl, isAdmin = it.isAdmin)
        }) }
    }

    override suspend fun listLiveGifts(): List<LiveGift> {
        if (!configured) return emptyList()
        return getTable("live_gifts", mapOf("select" to "id,name,emoji,image_url,video_url,cost_points,is_active", "is_active" to "eq.true", "order" to "sort_order.asc", "limit" to "60"))
    }

    override suspend fun liveGiftBalance(userId: String): Int? = loadPoints(userId)?.balance

    private suspend fun liveAction(request: LiveActionRequest, requestId: String? = null, expectedPrice: Int? = null): Result<LiveActionResponse> = runCatching {
        val active = session ?: restoreSession()
        require(active?.accessToken != null) { "Entre para usar as lives." }
        val response = requestWithSessionRefresh(active.accessToken, { token ->
            client.post("${BuildConfig.API_BASE_URL.trimEnd('/')}/api/mobile/lives") {
                token?.let { bearerAuth(it) }
                header("Content-Type", "application/json")
                requestId?.let { header("Idempotency-Key", it) }
                expectedPrice?.let { header("X-Gift-Price", it.toString()) }
                setBody(request)
            }
        }, ::refreshAfterUnauthorized)
        val body = runCatching { response.body<LiveActionResponse>() }.getOrNull()
        if (response.status.value !in 200..299 || body?.ok != true) error(liveActionError(body?.error ?: if (request.action == "send-gift") "gift_unconfirmed" else null))
        body
    }.onFailure { if (it is CancellationException) throw it }

    override suspend fun startLive(title: String, coverUrl: String?): Result<LiveActionResponse> = liveAction(LiveActionRequest("start", title = title.trim().take(120).ifBlank { "Live" }, coverUrl = coverUrl))
    override suspend fun joinLive(liveId: String): Result<LiveActionResponse> = liveAction(LiveActionRequest("join", liveId = liveId))
    override suspend fun leaveLive(liveId: String): Result<Boolean> = liveAction(LiveActionRequest("leave", liveId = liveId)).map { true }
    override suspend fun endLive(liveId: String): Result<Boolean> = liveAction(LiveActionRequest("end", liveId = liveId)).map { true }
    override suspend fun sendLiveGiftOnce(liveId: String, giftId: String, quantity: Int, requestId: String, expectedPrice: Int): Result<String?> =
        liveAction(LiveActionRequest("send-gift", liveId = liveId, giftId = giftId, quantity = quantity), requestId, expectedPrice)
            .map { if (it.replayed) null else it.sendId }

    override suspend fun recentLiveGifts(liveId: String, since: String): List<LiveGiftSend> =
        getTable<LiveGiftSend>("live_gift_sends", mapOf(
            "select" to "id,live_id,sender_id,gift_id,quantity", "live_id" to "eq.$liveId",
            "created_at" to "gte.$since", "order" to "created_at.desc", "limit" to "24"
        )).reversed()

    override suspend fun sendLiveGift(liveId: String, giftId: String, quantity: Int): Result<Boolean> = liveAction(LiveActionRequest("send-gift", liveId = liveId, giftId = giftId, quantity = quantity)).map { true }

    override suspend fun liveRoom(liveId: String): LiveRoom? = getTable<LiveRoom>("lives", mapOf("select" to "*", "id" to "eq.$liveId", "limit" to "1")).firstOrNull()

    override suspend fun livePeople(ids: List<String>): Map<String, LivePerson> {
        if (ids.isEmpty()) return emptyMap()
        return getTable<LivePerson>("profiles_public", mapOf("select" to "id,display_name,avatar_url", "id" to "in.(${ids.distinct().take(60).joinToString(",")})")).associateBy { it.id }
    }

    override suspend fun liveEntrancePerson(userId: String): LivePerson? = getTable<LivePerson>("profiles", mapOf("select" to "id,display_name,avatar_url,is_admin,welcome_type,welcome_video_url", "id" to "eq.$userId", "limit" to "1")).firstOrNull()

    override suspend fun liveEligibility(userId: String): LiveEligibility {
        val permission = getTable<LivePermissionRow>("profiles", mapOf("select" to "live_permission", "id" to "eq.$userId", "limit" to "1")).firstOrNull()
        val followers = authenticatedTableResponse("user_follows", mapOf("select" to "id", "following_id" to "eq.$userId", "limit" to "500")).body<JsonArray>().size
        return LiveEligibility(followers, permission?.allowed == true)
    }

    override suspend fun liveChatHistory(liveId: String): List<LiveChatRow> = getTable<LiveChatRow>("live_chat_messages", mapOf("select" to "id,live_id,user_id,message,created_at", "live_id" to "eq.$liveId", "order" to "created_at.desc", "limit" to "30")).reversed()

    override suspend fun sendLiveChat(row: LiveChatRow): LiveChatRow {
        require(row.userId == session?.user?.id && row.message.isNotBlank() && row.message.length <= 300)
        // Stable client UUID makes a retry after a lost HTTP response idempotent.
        val response = requestWithSessionRefresh(session?.accessToken, { token ->
            client.post("$supabaseUrl/rest/v1/live_chat_messages") {
                header("apikey", anonKey)
                token?.let { bearerAuth(it) }
                header("Content-Type", "application/json")
                header("Prefer", "return=representation")
                setBody(JsonObject(mapOf("id" to JsonPrimitive(row.id), "live_id" to JsonPrimitive(row.liveId), "user_id" to JsonPrimitive(row.userId), "message" to JsonPrimitive(row.message))))
            }
        }, ::refreshAfterUnauthorized)
        if (response.status.value == 409) {
            return getTable<LiveChatRow>("live_chat_messages", mapOf("select" to "*", "id" to "eq.${row.id}", "user_id" to "eq.${row.userId}", "live_id" to "eq.${row.liveId}", "limit" to "1")).single()
        }
        if (response.status.value !in 200..299) {
            val body = response.bodyAsText()
            val reason = runCatching { wireJson.parseToJsonElement(body).jsonObject["message"]?.jsonPrimitive?.contentOrNull }.getOrNull()
            liveChatRejection(reason)?.let { throw it }
            throw BackendFailure.http(response.status.value, "live_chat_messages", body)
        }
        return response.body<List<LiveChatRow>>().single()
    }

    override suspend fun likeLive(liveId: String, delta: Int): Long = socialRpc("increment_live_likes", JsonObject(mapOf("_live_id" to JsonPrimitive(liveId), "_delta" to JsonPrimitive(delta.coerceIn(1, 50)))))

    override fun observeLive(liveId: String, entrance: LiveEntrance): Flow<LiveUpdate> = observeNativeLive(realtimeClientHolder.value, liveId, entrance) {
        val active = sessionStore.read() ?: session ?: throw CancellationException("Live session ended")
        if (active.user?.id != entrance.userId) throw CancellationException("Live account changed")
        val expiresAt = runCatching {
            val payload = java.util.Base64.getUrlDecoder().decode(active.accessToken.split('.')[1]).toString(Charsets.UTF_8)
            wireJson.parseToJsonElement(payload).jsonObject["exp"]?.jsonPrimitive?.content?.toLongOrNull()
        }.getOrNull()
        if (expiresAt == null || expiresAt <= System.currentTimeMillis() / 1_000 + 60) refreshAfterUnauthorized(active.accessToken).getOrThrow().accessToken
        else active.accessToken
    }

    override suspend fun broadcastLiveFollow(liveId: String, entrance: LiveEntrance) {
        realtimeClientHolder.value.channel("live-bc-$liveId").broadcast(event = "follow", message = entrance)
    }

    override suspend fun resolveLiveMedia(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val uri = Uri.parse(url)
        if (uri.scheme != "https") return null
        val marker = Regex("/storage/v1/object/(?:public|sign)/gifts/(.+)").find(uri.path.orEmpty()) ?: return url
        if (uri.host != Uri.parse(supabaseUrl).host) return url
        val path = marker.groupValues[1].split('/').joinToString("/") { Uri.encode(it) }
        val response = requestWithSessionRefresh(session?.accessToken, { token ->
            client.post("$supabaseUrl/storage/v1/object/sign/gifts/$path") {
                header("apikey", anonKey); token?.let { bearerAuth(it) }
                header("Content-Type", "application/json"); setBody(mapOf("expiresIn" to 3600))
            }
        }, ::refreshAfterUnauthorized)
        if (response.status.value !in 200..299) return url
        val signed = response.body<JsonObject>()["signedURL"]?.jsonPrimitive?.contentOrNull ?: return url
        return if (signed.startsWith("https://")) signed else "$supabaseUrl/storage/v1$signed"
    }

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

    suspend fun activateCommercialPlayBilling(sku: String, purchaseToken: String): Result<String> = runCatching {
        val token = session?.accessToken ?: error("Faça login para ativar a conta comercial.")
        val response = client.post("${BuildConfig.API_BASE_URL.trimEnd('/')}/api/mobile/commercial/billing/activate") {
            header("Authorization", "Bearer $token")
            header("Content-Type", "application/json")
            setBody(Json.encodeToString(PlayBillingActivationRequest(sku, purchaseToken)))
        }
        if (response.status.value !in 200..299) {
            error(response.bodyAsText().ifBlank { "Falha ao validar a assinatura comercial." })
        }
        response.bodyAsText()
    }

    internal suspend fun loadMobileAccountSnapshot(): MobileAccountSnapshot? {
        val active = synchronizeSession() ?: return null
        val userId = active.user?.id ?: return null
        recordAppActivity()

        return coroutineScope {
            val profile = async { loadProfile(userId) }
            val subscription = async { loadSubscription(userId) }
            val admin = async { isAdmin(userId) }
            val tier = async { loadEffectiveTier(userId) }
            val conversations = async { listConversations(userId) }
            val notificationPreferences = async {
                loadNotificationPreferences(userId) ?: NotificationPreferences()
            }
            val notifications = async { loadNotifications(userId) }
            val favoriteIds = async { loadFavoriteIds(userId).toList() }
            val likedVideoIds = async { loadLikedVideoIdsSnapshot(userId).orEmpty().toList() }
            val savedVideoIds = async { loadSavedVideoIdsSnapshot(userId).orEmpty().toList() }
            val points = async { loadPoints(userId) }
            val pointTransactions = async { loadPointTransactions(userId) }

            MobileAccountSnapshot(
                ok = true,
                userId = userId,
                profile = profile.await(),
                subscription = subscription.await(),
                isAdmin = admin.await(),
                effectiveTier = tier.await(),
                conversations = conversations.await(),
                notificationPreferences = notificationPreferences.await(),
                notifications = notifications.await(),
                favoriteIds = favoriteIds.await(),
                likedVideoIds = likedVideoIds.await(),
                savedVideoIds = savedVideoIds.await(),
                points = points.await(),
                pointTransactions = pointTransactions.await(),
            )
        }
    }

    suspend fun loadSubscription(userId: String): UserSubscription? {
        if (!configured || userId.isBlank()) return null
        return runCatching { getTable<UserSubscription>("user_subscriptions", mapOf("select" to "tier,status,plan_id,expires_at,slots_total,slots_used", "user_id" to "eq.$userId", "limit" to "1")).firstOrNull() }.getOrNull()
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

    private suspend inline fun <reified T> postSocialEvent(table: String, payload: T): Boolean = videoEventResult {
        val response = client.post("$supabaseUrl/rest/v1/$table") {
            header("apikey", anonKey)
            session?.accessToken
                ?.takeIf(String::isNotBlank)
                ?.let { bearerAuth(it) }
            header("Content-Type", "application/json")
            header("Prefer", "return=minimal")
            setBody(wireJson.encodeToString(payload))
        }
        response.status.value in 200..299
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
            premiumExtraSlotPriceBrl = site["premium_extra_slot_price"].doubleFrom()
                ?.coerceIn(0.01, 10000.0) ?: 4.90,
            vipExtraSearchPriceBrl = site["vip_extra_search_price"].doubleFrom()
                ?.coerceIn(0.01, 10000.0) ?: 3.00,
            commercialMonthlyPriceBrl = site["commercial_monthly_price"].doubleFrom()
                ?.coerceIn(0.0, 100000.0) ?: 19.90,
            commercialBaseSlots = site["commercial_base_slots"].intFrom()
                ?.coerceIn(1, 1000) ?: 3,
            commercialExtraSlotPriceBrl = site["commercial_extra_slot_price"].doubleFrom()
                ?.coerceIn(0.01, 10000.0) ?: 4.90,
            commercialQualifiedViewPriceBrl = site["commercial_qualified_view_price"].doubleFrom()
                ?.coerceIn(0.001, 100.0) ?: 0.02,
            commercialMinCampaignBudgetBrl = site["commercial_min_campaign_budget"].doubleFrom()
                ?.coerceIn(1.0, 1000000.0) ?: 10.00,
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
        banners = emptyList(),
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

    private fun JsonElement?.doubleFrom(vararg keys: String): Double? {
        val value = this ?: return null
        if (value is JsonPrimitive) {
            return value.doubleOrNull ?: value.contentOrNull
                ?.replace(',', '.')
                ?.toDoubleOrNull()
        }
        val objectValue = value as? JsonObject ?: return null
        return keys.firstNotNullOfOrNull { key -> objectValue[key]?.doubleFrom() }
    }

    private fun JsonElement.asString(): String? =
        (this as? JsonPrimitive)?.contentOrNull

    suspend fun signOut() {
        val currentSession = session
        val userId = currentSession?.user?.id
        val pushToken = PushTokenStore.current(appContext) ?: PushTokenStore.pending(appContext)
        if (!userId.isNullOrBlank() && !pushToken.isNullOrBlank()) {
            runCatching { deletePushToken(userId, pushToken) }
        }

        // Revoke the current refresh session at Supabase before removing the
        // local encrypted copy. Network failure must never trap the user in a
        // signed-in UI, so local cleanup still happens unconditionally.
        currentSession?.accessToken?.takeIf(String::isNotBlank)?.let { token ->
            runCatching {
                client.post("$supabaseUrl/auth/v1/logout?scope=local") {
                    header("apikey", anonKey)
                    bearerAuth(token)
                }
            }
        }

        session = null
        sessionStore.clear()
        PushTokenStore.clear(appContext)
        try {
            androidx.credentials.CredentialManager.create(appContext)
                .clearCredentialState(androidx.credentials.ClearCredentialStateRequest())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Local sign-out also works on devices without a credentials provider.
        }
        oauthPreferences.edit().remove(PENDING_GOOGLE_STATE).apply()
    }

    fun close() {
        if (clientDelegate.isInitialized()) client.close()
        if (realtimeClientHolder.isInitialized()) runCatching { realtimeClientHolder.value.realtime.disconnect() }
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

    /**
     * Storefront reads are public and must not inherit a persisted user token.
     * A stale/expired session must never be able to blank products, categories
     * or banners. This restores the original native app behavior: the public
     * catalogue is fetched with the project public key only.
     */
    private suspend inline fun <reified T> getPublicTable(
        table: String,
        params: Map<String, String>,
    ): List<T> {
        val response = client.get("$supabaseUrl/rest/v1/$table") {
            // Public storefront reads stay independent from stale user sessions
            // but use the anon JWT as bearer, matching the last known-good build.
            header("apikey", anonKey)
            if (anonKey.startsWith("eyJ")) bearerAuth(anonKey)
            params.forEach { (key, value) -> url.parameters.append(key, value) }
        }
        requireBackendSuccess(response, table)
        return response.body()
    }

    private suspend inline fun <reified T> getAllPublicTable(
        table: String,
        baseParams: Map<String, String>,
        pageSize: Int = 200,
    ): List<T> {
        val safePageSize = pageSize.coerceIn(1, 1_000)
        val params = baseParams - "limit" - "offset"
        val items = mutableListOf<T>()
        var offset = 0
        while (true) {
            val page = getPublicTable<T>(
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
        val response = authenticatedTableResponse(table, params)
        return response.body()
    }

    private suspend fun authenticatedTableResponse(table: String, params: Map<String, String>, exactCount: Boolean = false): HttpResponse {
        suspend fun request(token: String?): HttpResponse = client.get("$supabaseUrl/rest/v1/$table") {
            header("apikey", anonKey)
            if (exactCount) header("Prefer", "count=exact")
            if (!token.isNullOrBlank()) bearerAuth(token)
            else if (anonKey.startsWith("eyJ")) bearerAuth(anonKey)
            params.forEach { (key, value) -> url.parameters.append(key, value) }
        }
        val token = session?.accessToken?.takeIf(String::isNotBlank)
        val response = requestWithSessionRefresh(token, ::request, ::refreshAfterUnauthorized)
        requireBackendSuccess(response, table)
        return response
    }

    private suspend fun requireBackendSuccess(response: HttpResponse, resource: String) {
        if (response.status.value !in 200..299) {
            throw BackendFailure.http(response.status.value, resource, response.bodyAsText())
        }
    }
    private companion object {
        const val CONTENT_SNAPSHOT_ASSET = "afilishop_bootstrap.json"
        const val PENDING_GOOGLE_STATE = "pending_google_oauth_state"
        const val R2_BRIDGE_BASE_URL = "https://yizrvkcocqvpjjtuqqms.supabase.co/functions/v1"
    }
}
