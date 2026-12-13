package com.afilishop.app.ui

import com.afilishop.app.model.socialInteractionAllowed
import com.afilishop.app.model.resolvePublicationCategory

import com.afilishop.app.BuildConfig
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.afilishop.app.data.AfiliShopRepository
import com.afilishop.app.data.MediaUploadDraft
import com.afilishop.app.data.MediaPublicationReceipt
import com.afilishop.app.data.RefreshPolicy
import com.afilishop.app.data.backendFailureMessage
import com.afilishop.app.model.AuthSession
import com.afilishop.app.model.AgeAccessStatus
import com.afilishop.app.model.AgeBand
import com.afilishop.app.model.loadedAgeCheckState
import com.afilishop.app.model.AgeCheckState
import com.afilishop.app.model.AgeAssuranceRow
import com.afilishop.app.model.PlayAgeSignalSubmission
import com.afilishop.app.model.Profile
import com.afilishop.app.model.FavoriteTogglePayload
import com.afilishop.app.model.PointBalance
import com.afilishop.app.model.PointTransaction
import com.afilishop.app.model.PricePoint
import com.afilishop.app.model.ProductComment
import com.afilishop.app.model.ProductOffer
import com.afilishop.app.model.NotificationPreferences
import com.afilishop.app.model.ProfileUpdatePayload
import com.afilishop.app.model.SocialVideoInsert
import com.afilishop.app.model.Store
import com.afilishop.app.model.SubscriptionPlan
import com.afilishop.app.model.PlanFeature
import com.afilishop.app.model.VideoComment
import com.afilishop.app.model.VideoCountsRow
import com.afilishop.app.model.AdminActionRequest
import com.afilishop.app.model.AdminResponse
import com.afilishop.app.model.AuthUser
import com.afilishop.app.model.ChatMessage
import com.afilishop.app.model.Conversation
import com.afilishop.app.model.CreatorVideoQualityAnalytics
import com.afilishop.app.model.CreatorBusinessAnalytics
import com.afilishop.app.model.CreatorAudienceAnalytics
import com.afilishop.app.model.CommercialAccountApplication
import com.afilishop.app.model.CommercialAccountDocument
import com.afilishop.app.model.NotificationItem
import com.afilishop.app.model.UserSubscription
import com.afilishop.app.model.HomePayload
import com.afilishop.app.model.Product
import com.afilishop.app.model.SocialVideo
import com.afilishop.app.model.PhotoAlbum
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

data class AfiliShopUiState(
    val isLoading: Boolean = true,
    val isSearching: Boolean = false,
    val isSyncing: Boolean = false,
    val usingOfflineData: Boolean = false,
    val lastSyncedAt: String? = null,
    val home: HomePayload = HomePayload(),
    val videos: List<SocialVideo> = emptyList(),
    val selectedProduct: Product? = null,
    val query: String = "",
    val user: AuthUser? = null,
    val isSessionRestoring: Boolean = true,
    val ageAccessStatus: AgeAccessStatus = AgeAccessStatus.AGE_UNVERIFIED,
    val ageBand: AgeBand = AgeBand.UNKNOWN,
    val progressiveAgeEnabled: Boolean = false,
    val adultFeaturesAllowed: Boolean = false,
    val ageReadAllowed: Boolean = false,
    val ageCheckState: AgeCheckState = AgeCheckState.CHECKING,
    val hasDeclaredBirthDate: Boolean = false,
    val isAgeChecking: Boolean = false,
    val ageAccessCheckFailed: Boolean = false,
    val ageGateMessage: String? = null,
    val profile: Profile? = null,
    val socialProfile: Profile? = null,
    val profileVideos: List<SocialVideo> = emptyList(),
    val profileProducts: List<Product> = emptyList(),
    val creatorQualityAnalytics: List<CreatorVideoQualityAnalytics> = emptyList(),
    val isCreatorQualityAnalyticsLoading: Boolean = false,
    val creatorBusinessAnalytics: CreatorBusinessAnalytics? = null,
    val isCreatorBusinessAnalyticsLoading: Boolean = false,
    val creatorAudienceAnalytics: CreatorAudienceAnalytics? = null,
    val isCreatorAudienceAnalyticsLoading: Boolean = false,
    val isProfileLoading: Boolean = false,
    val isProfileCoverSaving: Boolean = false,
    val profileCoverMessage: String? = null,
    val publicProfileId: String? = null,
    val isFollowingPublicProfile: Boolean = false,
    val favoriteIds: Set<String> = emptySet(),
    val likedVideoIds: Set<String> = emptySet(),
    val savedVideoIds: Set<String> = emptySet(),
    val savedVideos: List<SocialVideo> = emptyList(),
    val isSavedVideosLoading: Boolean = false,
    val savedVideosError: String? = null,
    val pendingVideoLikeIds: Set<String> = emptySet(),
    val pendingVideoSaveIds: Set<String> = emptySet(),
    val videoCountOverrides: Map<String, VideoCountsRow> = emptyMap(),
    val videoRepostCounts: Map<String, Int> = emptyMap(),
    val videoActionMessage: String? = null,
    val points: PointBalance? = null,
    val pointTransactions: List<PointTransaction> = emptyList(),
    val store: Store? = null,
    val storeProducts: List<Product> = emptyList(),
    val productOffers: List<ProductOffer> = emptyList(),
    val priceHistory: List<PricePoint> = emptyList(),
    val plans: List<SubscriptionPlan> = emptyList(),
    val planFeatures: List<PlanFeature> = emptyList(),
    val productComments: List<ProductComment> = emptyList(),
    val videoComments: List<VideoComment> = emptyList(),
    val commentsForVideoId: String? = null,
    val pendingCommentIds: Set<String> = emptySet(),
    val isCommentsLoading: Boolean = false,
    val isCommentSending: Boolean = false,
    val error: String? = null,
    val authMessage: String? = null,
    val notifications: List<NotificationItem> = emptyList(),
    val notificationPreferences: NotificationPreferences = NotificationPreferences(),
    val conversations: List<Conversation> = emptyList(),
    val messages: List<ChatMessage> = emptyList(),
    val subscription: UserSubscription? = null,
    val uploadUrl: String? = null,
    val uploadedVideoUrl: String? = null,
    val uploadedVideoPath: String? = null,
    val uploadedImageUrl: String? = null,
    val uploadedImagePath: String? = null,
    val isUploading: Boolean = false,
    val uploadProgress: Int = 0,
    val billingMessage: String? = null,
    val commercialAccount: CommercialAccountApplication? = null,
    val commercialDocuments: List<CommercialAccountDocument> = emptyList(),
    val isCommercialAccountLoading: Boolean = false,
    val isCommercialDocumentUploading: Boolean = false,
    val commercialAccountMessage: String? = null,
    val commercialDocumentOpenUrl: String? = null,
    val commercialDocumentOpenContentType: String? = null,
    val isAdmin: Boolean = false,
    val adminAccessOwner: String? = null,
    val adminCheckFailed: Boolean = false,
    val effectiveTier: Int = 0,
    val adminData: AdminResponse? = null,
    val adminBannerMediaUrl: String? = null,
    val adminBannerMediaType: String = "image",
    val isAdminBannerUploading: Boolean = false,
    val isAdminBannerSaving: Boolean = false,
    val adminBannerMessage: String? = null,
    val isAdminPricingSaving: Boolean = false,
    val adminPricingMessage: String? = null,
    val accountMessage: String? = null,
    val publishMessage: String? = null,
    val mediaPublication: MediaPublicationReceipt? = null,
    val moderationMessage: String? = null,
)

class AfiliShopViewModel(
    private val repository: AfiliShopRepository,
    private val autoStart: Boolean = true,
) : ViewModel() {
    // Only retain the current organic clip during a short tab switch.
    private var returnClip: Triple<String, Long, SocialVideo>? = null

    internal fun saveReturnClip(viewer: String?, clip: SocialVideo?) {
        returnClip = if (viewer != null && viewer == _uiState.value.user?.id &&
            clip != null && clip.isActive && clip.promotionCampaignId.isNullOrBlank())
            Triple(viewer, SystemClock.elapsedRealtime(), clip) else null
    }

    internal fun recentClip(viewer: String?): SocialVideo? = returnClip?.takeIf {
        it.first == viewer && SystemClock.elapsedRealtime() - it.second in 0L..30_000L
    }?.third

    // Main-thread ownership transfer. No listener or Activity surface while parked.
    private var parked: Triple<String, SocialVideo, androidx.media3.exoplayer.ExoPlayer>? = null
    private var expiry: Job? = null
    private var disposed = false

    private fun releaseParked() {
        expiry?.cancel()
        expiry = null
        parked?.third?.release()
        parked = null
    }

    internal fun parkFeedPlayer(viewer: String?, clip: SocialVideo, player: androidx.media3.exoplayer.ExoPlayer) {
        releaseParked()
        if (disposed || viewer == null || viewer != _uiState.value.user?.id ||
            player.playerError != null || !clip.promotionCampaignId.isNullOrBlank()) {
            player.release()
            return
        }
        player.pause()
        player.clearVideoSurface()
        parked = Triple(viewer, clip, player)
        expiry = viewModelScope.launch {
            delay(10_000L)
            if (parked?.third === player) releaseParked()
        }
    }

    internal fun takeFeedPlayer(viewer: String?, clip: SocialVideo): androidx.media3.exoplayer.ExoPlayer? {
        val saved = parked ?: return null
        if (saved.first != viewer || saved.second.id != clip.id ||
            saved.second.videoUrl != clip.videoUrl ||
            saved.third.playerError != null) return null
        expiry?.cancel()
        expiry = null
        parked = null
        return saved.third
    }

    private val siteSyncMutex = Mutex()
    private val homeRefreshPolicy = RefreshPolicy(60_000L, SystemClock::elapsedRealtime)
    private val accountRefreshPolicy = RefreshPolicy(45_000L, SystemClock::elapsedRealtime)
    private val productRequests = LatestRequest()
    private var searchJob: Job? = null
    private var selectedProductJob: Job? = null
    private var selectedProductRequestVersion = 0L
    private var productFilterActive = false
    private var mediaUploadJob: Job? = null
    private var mediaStatusJob: Job? = null
    private var activeModerationDraft: MediaUploadDraft? = null
    private data class PendingVideoIndex(val owner: String, val url: String, val publicationId: String, val receipt: String)
    private var pendingVideoIndex: PendingVideoIndex? = null
    private val submittedMediaDrafts = mutableSetOf<String>()
    private val attemptedPhotoPublications = mutableSetOf<String>()
    private var socialProfileLoadJob: Job? = null
    private var profileCoverRevision = 0L
    private val videoInteractions = VideoInteractionTracker()
    // Only passive screen-entry refreshes are throttled; confirmed writes
    // still refresh counts directly via refreshVideoCounts.
    private val passiveVideoCountRequests = linkedMapOf<Pair<String?, String>, Long>()
    private val videoRepostMutex = Mutex()
    private var activeUploadTarget: Pair<String, String>? = null
    private val _uiState = MutableStateFlow(AfiliShopUiState())
    val uiState: StateFlow<AfiliShopUiState> = _uiState.asStateFlow()
    val liveController by lazy { LiveSessionController(repository, viewModelScope, { _uiState.value.user?.id }, ::ensureAdultFeatures) }

    private val _startupReady = MutableStateFlow(false)
    val startupReady: StateFlow<Boolean> = _startupReady.asStateFlow()

    private val _startupProgress = MutableStateFlow(10)
    val startupProgress: StateFlow<Int> = _startupProgress.asStateFlow()

    private val _startupError = MutableStateFlow<String?>(null)
    val startupError: StateFlow<String?> = _startupError.asStateFlow()

    private var homeRefreshJob: Job? = null
    private var homeBannerRefreshJob: Job? = null
    private var homeBannersLoadedSeparately = false
    private val homeBannerRefreshPolicy = RefreshPolicy(60_000L, SystemClock::elapsedRealtime)
    private var homeRefreshGeneration = 0
    private var ageRefreshJob: Job? = null
    private var ageRefreshOwner: String? = null
    private var explicitAgeJob: Job? = null
    private var accountLoadJob: Job? = null
    private var accountLoadUserId: String? = null
    private var startupRequested = false
    private var publicStartupRequested = false

    init {
        if (autoStart) start()
    }

    /**
     * Idempotente: a MainActivity pode iniciar o fluxo antes da primeira composição.
     * Dados liberam a tela; callbacks visuais e restauração de sessão não bloqueiam a Home.
     */
    fun preloadPublicContent() {
        if (publicStartupRequested) return
        publicStartupRequested = true
        startInitialLoad()
    }

    fun start() {
        if (startupRequested) return
        startupRequested = true
        restoreSession(startupRestore = true)
        preloadPublicContent()
    }

    private fun hasUsableStartupHome(home: HomePayload): Boolean =
        home.products.isNotEmpty() || home.premiumProducts.isNotEmpty()

    private fun advanceStartupProgress(target: Int) {
        if (target > _startupProgress.value) {
            _startupProgress.value = target.coerceIn(0, 100)
        }
    }

    // Passive sync failures are diagnostics, not failed user actions. Keep
    // cached content and never surface raw backend bodies or account data.
    private fun logPassiveRefreshFailure(source: String, failure: Throwable? = null) {
        val backend = failure as? com.afilishop.app.data.BackendFailure
        android.util.Log.w("AfiliShopSync", "$source: ${backend?.kind?.name ?: failure?.javaClass?.simpleName ?: "unavailable"}")
    }

    private fun startInitialLoad() {
        homeRefreshJob?.cancel()
        val generation = ++homeRefreshGeneration
        homeRefreshJob = viewModelScope.launch {
            _startupReady.value = false
            _startupError.value = null
            _startupProgress.value = 15
            _uiState.update { it.copy(isLoading = !hasUsableStartupHome(it.home), error = null) }

            try {
                val cachedVideosRequest = async {
                    runCatching { repository.loadCachedPublicVideos(_uiState.value.videos) }
                        .getOrElse { if (it is CancellationException) throw it; _uiState.value.videos }
                }
                val cachedHome = runCatching { repository.loadCachedPublicHome(_uiState.value.home) }
                    .getOrElse { if (it is CancellationException) throw it; _uiState.value.home }
                if (hasUsableStartupHome(cachedHome)) {
                    _uiState.update { current -> current.copy(home = if (homeBannersLoadedSeparately) cachedHome.copy(banners = current.home.banners) else cachedHome, isLoading = false) }
                    onStartupHomePresented(cachedHome)
                }
                advanceStartupProgress(35)
                val cachedVideos = cachedVideosRequest.await()
                if (cachedVideos.isNotEmpty()) _uiState.update { it.copy(videos = cachedVideos) }

                val (_, videos) = repository.loadHomeAndVideos { result ->
                    if (generation == homeRefreshGeneration) applyHomeRefresh(result, startup = true)
                }
                if (generation == homeRefreshGeneration) applyVideoRefresh(videos)
            } catch (timeout: kotlinx.coroutines.TimeoutCancellationException) {
                val message = "O catálogo demorou mais de 20 segundos para responder. Tente novamente."
                if (!_startupReady.value) failStartup(message)
                else {
                    logPassiveRefreshFailure("startup_catalog_timeout", timeout)
                    _uiState.update { it.copy(isLoading = false, usingOfflineData = true) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                val message = backendFailureMessage(error, "catálogo")
                if (!_startupReady.value) failStartup(message)
                else {
                    logPassiveRefreshFailure("startup_catalog", error)
                    _uiState.update { it.copy(isLoading = false, usingOfflineData = true) }
                }
            }
        }
    }

    private fun applyHomeRefresh(result: com.afilishop.app.data.HomeLoadResult, startup: Boolean = false, manual: Boolean = false) {
        if (!hasUsableStartupHome(result.home)) {
            val message = result.errorMessage ?: "Ainda não há produtos disponíveis para mostrar."
            if (startup && !_startupReady.value) failStartup(message)
            else _uiState.update { current ->
                if (hasUsableStartupHome(current.home) && !manual) {
                    current.copy(isLoading = false, usingOfflineData = true)
                } else current.copy(isLoading = false, error = message)
            }
            return
        }
        if (result.errorMessage != null && !manual) logPassiveRefreshFailure("catalogue_partial")
        if (!result.usingOfflineData && result.errorMessage == null) homeRefreshPolicy.markSuccess()
        _uiState.update { current ->
            val refreshedHome = if (result.bannersAvailable && !homeBannersLoadedSeparately) result.home
                else result.home.copy(banners = current.home.banners)
            current.copy(
                home = if (productFilterActive) refreshedHome.copy(products = current.home.products) else refreshedHome,
                isLoading = false,
                usingOfflineData = result.usingOfflineData,
                error = if (manual && result.errorMessage != null) result.errorMessage else current.error,
                lastSyncedAt = if (!result.usingOfflineData) Instant.now().toString() else current.lastSyncedAt,
            )
        }
        onStartupHomePresented(result.home)
    }

    private fun applyVideoRefresh(result: com.afilishop.app.data.cache.PublicRefreshResult<List<SocialVideo>>, manual: Boolean = false) {
        if (result.failure != null && !manual) logPassiveRefreshFailure("video_prefetch", result.failure)
        _uiState.update { current ->
            current.copy(
                videos = if (result.failure == null || result.value.isNotEmpty()) result.value else current.videos,
                error = if (manual) result.failure?.let { backendFailureMessage(it, "vídeos") } ?: current.error else current.error,
            )
        }
    }

    private fun failStartup(message: String) {
        _startupError.value = message
        _startupProgress.value = _startupProgress.value.coerceAtLeast(70)
        _startupReady.value = false
        _uiState.update {
            it.copy(isLoading = false, isSyncing = false, error = message)
        }
    }

    // Compatibilidade com a Home atual; a UI não é mais condição para concluir o startup.
    fun onStartupHomePresented(home: HomePayload) {
        if (!_startupReady.value && hasUsableStartupHome(home)) {
            _startupError.value = null
            _startupProgress.value = 100
            _startupReady.value = true
        }
    }

    fun onStartupRouteChanged(route: String) = Unit
    fun onStartupSecondaryRoutePresented(route: String) = Unit

    fun retryStartup() {
        if (homeRefreshJob?.isActive == true) homeRefreshJob?.cancel()
        startInitialLoad()
    }

    fun restoreExternalSession(accessToken: String, refreshToken: String? = null) {
        viewModelScope.launch {
            val session = repository.restoreExternalSession(accessToken, refreshToken)
            if (session?.user != null) {
                _uiState.update {
                    it.copy(
                        user = session.user,
                        authMessage = "Link de recuperação validado.",
                        ageAccessStatus = AgeAccessStatus.AGE_UNVERIFIED,
                        ageBand = AgeBand.UNKNOWN,
                        progressiveAgeEnabled = false,
                        adultFeaturesAllowed = false,
                        ageReadAllowed = false,
                        hasDeclaredBirthDate = false,
                        ageCheckState = AgeCheckState.CHECKING,
                        isAgeChecking = true,
                        ageGateMessage = null,
                    )
                }
                loadAccountData(force = true)
            } else _uiState.update { it.copy(authMessage = "O link de recuperação expirou.") }
        }
    }

    fun googleOAuthUrl(): String? = repository.googleOAuthUrl()

    fun restoreGoogleSession(
        accessToken: String,
        refreshToken: String?,
        returnedState: String?,
        onSuccess: () -> Unit,
    ) {
        completeGoogleLogin(onSuccess) {
            repository.restoreGoogleSession(accessToken, refreshToken, returnedState)
        }
    }

    fun acceptGoogleCredential(token: String, nonce: String) {
        // AuthScreen observes the user transition and handles navigation once.
        completeGoogleLogin({}) { repository.exchangeGoogleIdToken(token, nonce) }
    }

    private fun completeGoogleLogin(onSuccess: () -> Unit, exchange: suspend () -> AuthSession?) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, authMessage = null) }
            val session = try {
                exchange()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            if (session?.user != null) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        user = session.user,
                        authMessage = "Login com Google realizado.",
                        ageAccessStatus = AgeAccessStatus.AGE_UNVERIFIED,
                        ageBand = AgeBand.UNKNOWN,
                        progressiveAgeEnabled = false,
                        adultFeaturesAllowed = false,
                        ageReadAllowed = false,
                        hasDeclaredBirthDate = false,
                        ageCheckState = AgeCheckState.CHECKING,
                        isAgeChecking = true,
                        ageGateMessage = null,
                    )
                }
                loadAccountData(force = true)
                onSuccess()
            } else {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        authMessage = "Não foi possível validar o login com Google. Tente novamente.",
                    )
                }
            }
        }
    }

    fun reportGoogleAuthError(returnedState: String?, message: String) {
        val callbackIsValid = repository.rejectGoogleOAuthCallback(returnedState)
        _uiState.update {
            it.copy(
                isLoading = false,
                authMessage = if (callbackIsValid) {
                    message
                } else {
                    "O retorno do Google não pôde ser validado. Inicie o login novamente."
                },
            )
        }
    }

    private suspend fun synchronizeAccountSession(): AuthSession? = try {
        repository.synchronizeSession()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        val message = backendFailureMessage(error, "sessão")
        logPassiveRefreshFailure("session_sync", error)
        _uiState.update { it.copy(authMessage = message) }
        null
    }

    fun restoreSession(startupRestore: Boolean = false) {
        viewModelScope.launch {
            if (startupRestore) {
                try {
                    // O splash não depende de uma chamada de rede para descobrir quem já
                    // estava logado. A sessão criptografada local libera o primeiro frame;
                    // a validação/renovação continua silenciosamente logo depois.
                    val storedSession = withContext(Dispatchers.IO) { repository.restoreSession() }
                    if (storedSession?.user != null) {
                        _uiState.update {
                            it.copy(
                                user = storedSession.user,
                                ageCheckState = AgeCheckState.CHECKING,
                                isAgeChecking = true,
                            )
                        }
                        // Start the authoritative access lookup as soon as the local session is restored.
                        refreshAgeAssurance()
                        viewModelScope.launch synchronize@{
                            val synchronizedSession = synchronizeAccountSession()
                            if (synchronizedSession?.user != null) {
                                if (_uiState.value.user?.id != synchronizedSession.user.id) return@synchronize
                                _uiState.update { it.copy(user = synchronizedSession.user) }
                                loadAccountData(force = true)
                                repository.warmPrivateScreenCaches()
                            }
                        }
                    }
                } finally {
                    // Só depois de consultar a sessão criptografada local a UI pode concluir
                    // que este aparelho realmente precisa mostrar a tela de login.
                    _uiState.update { it.copy(isSessionRestoring = false) }
                    // Login/sessão é independente do catálogo público e nunca bloqueia a primeira tela.
                    advanceStartupProgress(45)
                }
                return@launch
            }

            val synchronizedSession = synchronizeAccountSession()
            if (synchronizedSession?.user != null) {
                _uiState.update {
                    if (it.user?.id == synchronizedSession.user.id) it.copy(user = synchronizedSession.user)
                    else it.copy(
                        user = synchronizedSession.user,
                        ageAccessStatus = AgeAccessStatus.AGE_UNVERIFIED,
                        ageBand = AgeBand.UNKNOWN,
                        adultFeaturesAllowed = false,
                        ageReadAllowed = false,
                        hasDeclaredBirthDate = false,
                        ageCheckState = AgeCheckState.CHECKING,
                        isAgeChecking = true,
                        ageAccessCheckFailed = false,
                        isAdmin = false,
                        adminAccessOwner = null,
                    )
                }
                refreshAgeAssurance()
                loadAccountData(force = true)
                viewModelScope.launch { repository.warmPrivateScreenCaches() }
            }
        }
    }

    /** Refresh just the Home banners; never clear the catalogue or interrupt a search. */
    fun refreshHomeBanners(forceRefresh: Boolean = false): Job? {
        if (homeBannerRefreshJob?.isActive == true) return homeBannerRefreshJob
        if (!homeBannerRefreshPolicy.shouldRefresh(true, forceRefresh)) return null
        homeBannerRefreshJob = viewModelScope.launch {
            try {
                val result = repository.loadHomeBanners(forceRefresh = true)
                if (result.failure == null) {
                    homeBannersLoadedSeparately = true
                    homeBannerRefreshPolicy.markSuccess()
                    _uiState.update { current -> current.copy(home = current.home.copy(banners = result.value)) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Keep the currently displayed banner when the network/cache is unavailable.
            }
        }
        return homeBannerRefreshJob
    }

    fun refresh(
        showLoading: Boolean = true,
        startupRefresh: Boolean = false,
        forceRefresh: Boolean = false,
        manualRefresh: Boolean = false,
        preserveProductFilter: Boolean = false,
    ) {
        if (forceRefresh) refreshHomeBanners(forceRefresh = true)
        val restoreCatalogue = !preserveProductFilter && productFilterActive
        if (!preserveProductFilter) {
            searchJob?.cancel()
            productRequests.begin()
            productFilterActive = false
            _uiState.update { it.copy(query = "", isSearching = false) }
        }
        if (homeRefreshJob?.isActive == true) {
            if (!forceRefresh && !restoreCatalogue) return
            homeRefreshJob?.cancel()
        }
        if (!restoreCatalogue && !homeRefreshPolicy.shouldRefresh(hasUsableStartupHome(_uiState.value.home), forceRefresh)) return
        val generation = ++homeRefreshGeneration
        homeRefreshJob = viewModelScope.launch {
            _uiState.update {
                it.copy(isLoading = showLoading && !hasUsableStartupHome(it.home),
                    isSyncing = manualRefresh, error = null)
            }
            try {
                val cachedHome = runCatching { repository.loadCachedPublicHome(_uiState.value.home) }
                    .getOrElse { if (it is CancellationException) throw it; _uiState.value.home }
                if (hasUsableStartupHome(cachedHome) && !productFilterActive) {
                    _uiState.update { current -> current.copy(home = if (homeBannersLoadedSeparately) cachedHome.copy(banners = current.home.banners) else cachedHome, isLoading = false) }
                }
                val (_, videos) = repository.loadHomeAndVideos(forceRefresh) { result ->
                    if (generation == homeRefreshGeneration) applyHomeRefresh(result, startupRefresh, manualRefresh)
                }
                if (generation == homeRefreshGeneration) applyVideoRefresh(videos, manualRefresh)
            } catch (timeout: kotlinx.coroutines.TimeoutCancellationException) {
                val message = "O catálogo demorou mais de 20 segundos para responder. Tente novamente."
                if (!manualRefresh) logPassiveRefreshFailure("catalogue_timeout", timeout)
                _uiState.update { it.copy(error = if (manualRefresh || !hasUsableStartupHome(it.home)) message else it.error, usingOfflineData = true) }
                if (startupRefresh && !_startupReady.value) failStartup(message)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                val message = backendFailureMessage(error, "catálogo")
                if (!manualRefresh) logPassiveRefreshFailure("catalogue_refresh", error)
                _uiState.update { it.copy(error = if (manualRefresh || !hasUsableStartupHome(it.home)) message else it.error, usingOfflineData = true) }
                if (startupRefresh && !_startupReady.value) failStartup(message)
            } finally {
                if (generation == homeRefreshGeneration) {
                    _uiState.update { it.copy(isLoading = false, isSyncing = false) }
                }
            }
        }
    }

    /**
     * Atualiza silenciosamente o app a partir do mesmo backend do site.
     * Mantém o conteúdo atual se a rede cair e impede sincronizações sobrepostas.
     */
    fun syncWithSite() {
        viewModelScope.launch { repository.recordAppActivity() }
        viewModelScope.launch {
            if (!siteSyncMutex.tryLock()) return@launch

            try {
                val synchronizedSession = synchronizeAccountSession()
                if (synchronizedSession?.user != null) {
                    _uiState.update { it.copy(user = synchronizedSession.user) }
                }

                refresh(showLoading = false, preserveProductFilter = true)
                if (_uiState.value.user != null) loadAccountData(force = false)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                logPassiveRefreshFailure("site_sync", error)
            } finally {
                siteSyncMutex.unlock()
            }
        }
    }

    fun filterCategory(categoryId: String) {
        searchJob?.cancel()
        val request = productRequests.begin()
        productFilterActive = categoryId.isNotBlank()
        _uiState.update { it.copy(query = "", isSearching = false) }
        searchJob = viewModelScope.launch {
            try {
                val products = repository.loadProductsByCategory(categoryId)
                ensureActive()
                if (productRequests.isCurrent(request)) {
                    _uiState.update { it.copy(home = it.home.copy(products = products)) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (productRequests.isCurrent(request)) _uiState.update {
                    it.copy(error = backendFailureMessage(error, "categoria"))
                }
            }
        }
    }

    fun clearCategoryFilter() {
        searchJob?.cancel()
        productRequests.begin()
        productFilterActive = false
        _uiState.update { it.copy(query = "", isSearching = false) }
        refresh(forceRefresh = true)
    }

    fun search(query: String) {
        searchJob?.cancel()
        val request = productRequests.begin()
        productFilterActive = query.isNotBlank()
        _uiState.update { it.copy(query = query, isSearching = query.isNotBlank()) }
        searchJob = viewModelScope.launch {
            try {
                delay(250)
                val results = repository.searchProducts(query)
                if (query.isNotBlank() && _uiState.value.user != null) {
                    launch { repository.recordSearchInterest(query) }
                }
                ensureActive()
                if (productRequests.isCurrent(request)) {
                    _uiState.update { it.copy(home = it.home.copy(products = results)) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (productRequests.isCurrent(request)) _uiState.update {
                    it.copy(error = backendFailureMessage(error, "pesquisa"))
                }
            } finally {
                if (productRequests.isCurrent(request)) _uiState.update { it.copy(isSearching = false) }
            }
        }
    }

    fun selectProduct(id: String) {
        val requestVersion = ++selectedProductRequestVersion
        selectedProductJob?.cancel()
        val current = _uiState.value
        val cachedProduct = sequenceOf(
            current.selectedProduct?.takeIf { it.id == id },
            current.home.products.firstOrNull { it.id == id },
            current.home.premiumProducts.firstOrNull { it.id == id },
            current.profileProducts.firstOrNull { it.id == id },
            current.storeProducts.firstOrNull { it.id == id },
        ).filterNotNull().firstOrNull()

        _uiState.update {
            it.copy(
                selectedProduct = cachedProduct,
                isLoading = cachedProduct == null && it.isLoading,
            )
        }

        selectedProductJob = viewModelScope.launch {
            val product = repository.getProduct(id)
            if (requestVersion != selectedProductRequestVersion) return@launch
            if (product != null) {
                _uiState.update { it.copy(selectedProduct = product, isLoading = false) }
            } else if (cachedProduct == null) {
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    fun clearSelectedProduct() {
        selectedProductRequestVersion++
        selectedProductJob?.cancel()
        selectedProductJob = null
        _uiState.update { it.copy(selectedProduct = null) }
    }

    fun signIn(email: String, password: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, authMessage = null) }
            repository.signIn(email, password).onSuccess { session ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        user = session.user,
                        authMessage = "Login realizado",
                        ageAccessStatus = AgeAccessStatus.AGE_UNVERIFIED,
                        ageBand = AgeBand.UNKNOWN,
                        progressiveAgeEnabled = false,
                        adultFeaturesAllowed = false,
                        ageReadAllowed = false,
                        hasDeclaredBirthDate = false,
                        ageCheckState = AgeCheckState.CHECKING,
                        isAgeChecking = true,
                    )
                }
                loadAccountData(force = true)
                onSuccess()
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        authMessage = when {
                            error.message?.contains("credential", ignoreCase = true) == true ||
                                error.message?.contains("password", ignoreCase = true) == true ->
                                "E-mail ou senha incorretos."
                            else -> backendFailureMessage(error, "login")
                        },
                    )
                }
            }
        }
    }

    fun signUp(
        email: String,
        password: String,
        name: String,
        birthDate: String,
        onSuccess: () -> Unit,
    ) {
        val parsedBirthDate = runCatching { LocalDate.parse(birthDate.trim()) }.getOrNull()
        val today = LocalDate.now()
        if (
            parsedBirthDate == null ||
            parsedBirthDate.isAfter(today) ||
            parsedBirthDate.isBefore(today.minusYears(125))
        ) {
            _uiState.update { it.copy(authMessage = "Informe uma data de nascimento válida.") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, authMessage = null) }
            repository.signUp(email, password, name).onSuccess { session ->
                if (session?.user != null) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            user = session.user,
                            authMessage = "Conta criada e login realizado.",
                            ageAccessStatus = AgeAccessStatus.AGE_UNVERIFIED,
                            ageBand = AgeBand.UNKNOWN,
                            progressiveAgeEnabled = false,
                            adultFeaturesAllowed = false,
                            ageReadAllowed = false,
                            hasDeclaredBirthDate = false,
                            ageCheckState = AgeCheckState.CHECKING,
                            isAgeChecking = true,
                        )
                    }
                    repository.setDeclaredBirthDate(parsedBirthDate.toString())
                    loadAccountData(force = true)
                    onSuccess()
                } else {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            authMessage = "Conta criada. Confirme seu e-mail e entre no AfiliShop. A confirmação de idade será concluída no primeiro acesso.",
                        )
                    }
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        authMessage = when {
                            error.message?.contains("already", ignoreCase = true) == true ||
                                error.message?.contains("registered", ignoreCase = true) == true ->
                                "Já existe uma conta com este e-mail."
                            else -> backendFailureMessage(error, "cadastro")
                        },
                    )
                }
            }
        }
    }

    fun loadFavorites() {
        val userId = _uiState.value.user?.id ?: return
        viewModelScope.launch {
            try {
                val ids = repository.loadFavoriteIds(userId)
                _uiState.update { if (it.user?.id == userId) it.copy(favoriteIds = ids) else it }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update { it.copy(error = backendFailureMessage(error, "favoritos")) }
            }
        }
    }

    suspend fun loadFavoriteProducts(): List<Product> = repository.loadFavoriteProducts()

    fun toggleFavorite(productId: String) {
        if (!ensureSocialFeatures("salvar favoritos")) return
        val userId = _uiState.value.user?.id ?: return
        viewModelScope.launch {
            repository.toggleFavorite(userId, productId).onSuccess { added ->
                _uiState.update { state -> state.copy(favoriteIds = if (added) state.favoriteIds + productId else state.favoriteIds - productId) }
            }
        }
    }

    fun loadCreatorQualityAnalytics() {
        if (!ensureSocialFeatures("usar as ferramentas de criador")) return
        if (_uiState.value.user == null || _uiState.value.isCreatorQualityAnalyticsLoading) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCreatorQualityAnalyticsLoading = true) }
            val rows = repository.loadCreatorVideoQualityAnalytics()
            _uiState.update {
                it.copy(
                    creatorQualityAnalytics = rows,
                    isCreatorQualityAnalyticsLoading = false,
                )
            }
        }
    }

    fun loadCreatorBusinessAnalytics(days: Int = 30) {
        if (!ensureSocialFeatures("usar as ferramentas de criador")) return
        if (_uiState.value.user == null || _uiState.value.isCreatorBusinessAnalyticsLoading) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCreatorBusinessAnalyticsLoading = true) }
            val analytics = repository.loadCreatorBusinessAnalytics(days)
            _uiState.update {
                it.copy(
                    creatorBusinessAnalytics = analytics,
                    isCreatorBusinessAnalyticsLoading = false,
                )
            }
        }
    }

    fun loadCreatorAudienceAnalytics(days: Int = 30) {
        if (!ensureSocialFeatures("usar as ferramentas de criador")) return
        if (_uiState.value.user == null || _uiState.value.isCreatorAudienceAnalyticsLoading) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCreatorAudienceAnalyticsLoading = true) }
            val analytics = repository.loadCreatorAudienceAnalytics(days)
            _uiState.update {
                it.copy(
                    creatorAudienceAnalytics = analytics,
                    isCreatorAudienceAnalyticsLoading = false,
                )
            }
        }
    }

    fun loadPoints() {
        val userId = _uiState.value.user?.id ?: return
        viewModelScope.launch {
            try {
                val (points, transactions) = coroutineScope {
                    val pointsRequest = async { repository.loadPoints(userId) }
                    val transactionsRequest = async { repository.loadPointTransactions(userId) }
                    pointsRequest.await() to transactionsRequest.await()
                }
                _uiState.update { if (it.user?.id == userId) it.copy(points = points, pointTransactions = transactions) else it }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update { it.copy(error = backendFailureMessage(error, "carteira")) }
            }
        }
    }

    fun loadStore(slug: String) {
        viewModelScope.launch {
            val store = repository.loadStore(slug)
            _uiState.update { it.copy(store = store, storeProducts = store?.let { repository.loadStoreProducts(it.id) } ?: emptyList()) }
        }
    }

    fun loadProductExtras(productId: String) {
        viewModelScope.launch {
            val extras = coroutineScope {
                val offersRequest = async { repository.loadProductOffers(productId) }
                val historyRequest = async { repository.loadPriceHistory(productId) }
                val commentsRequest = async { repository.listProductComments(productId) }
                Triple(
                    offersRequest.await(),
                    historyRequest.await(),
                    commentsRequest.await(),
                )
            }
            _uiState.update {
                it.copy(
                    productOffers = extras.first,
                    priceHistory = extras.second,
                    productComments = extras.third,
                )
            }
        }
    }

    fun recordProductClick(productId: String, sourceVideoId: String? = null) {
        val userId = _uiState.value.user?.id
        viewModelScope.launch {
            repository.recordProductClick(userId, productId)
            sourceVideoId?.takeIf { it.isNotBlank() }?.let {
                repository.recordVideoRecommendationAction(it, "product_open")
            }
        }
    }

    fun recordVideoRecommendationSignal(videoId: String, eventType: String) {
        if (_uiState.value.user == null || videoId.isBlank()) return
        if (eventType !in setOf("product_open", "profile_open")) return
        viewModelScope.launch {
            repository.recordVideoRecommendationAction(videoId, eventType)
        }
    }

    fun addProductComment(productId: String, content: String) {
        if (!ensureSocialFeatures("comentar")) return
        val userId = _uiState.value.user?.id ?: return
        viewModelScope.launch {
            try {
                if (repository.addProductComment(userId, productId, content)) loadProductExtras(productId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update { it.copy(error = backendFailureMessage(error, "comentário")) }
            }
        }
    }

    fun toggleVideoLike(
        videoId: String,
        displayedVideo: SocialVideo? = null,
        onConfirmed: ((Boolean) -> Unit)? = null,
    ) {
        if (!ensureSocialFeatures("curtir vídeos")) return
        val current = _uiState.value
        val userId = current.user?.id ?: return
        if (videoId.isBlank() || videoId in current.pendingVideoLikeIds) return

        val wasLiked = videoId in current.likedVideoIds
        val shouldLike = !wasLiked
        val write = videoInteractions.begin(videoId, userId, membership = true)
        _uiState.update { state ->
            state.copy(
                likedVideoIds = if (shouldLike) state.likedVideoIds + videoId else state.likedVideoIds - videoId,
                pendingVideoLikeIds = state.pendingVideoLikeIds + videoId,
                videoActionMessage = null,
            ).withAdjustedVideoCounts(
                videoId = videoId,
                likesDelta = if (shouldLike) 1 else -1,
                displayedVideo = displayedVideo,
            )
        }

        viewModelScope.launch {
            val result = repository.setVideoLike(userId, videoId, shouldLike)
            if (!videoInteractions.finish(write, _uiState.value.user?.id)) return@launch
            result
                .onSuccess { confirmedLiked ->
                    onConfirmed?.invoke(confirmedLiked)
                    _uiState.update { state ->
                        val corrected = state.copy(
                            likedVideoIds = if (confirmedLiked) {
                                state.likedVideoIds + videoId
                            } else {
                                state.likedVideoIds - videoId
                            },
                            pendingVideoLikeIds = state.pendingVideoLikeIds - videoId,
                        )
                        if (confirmedLiked == shouldLike) {
                            corrected
                        } else {
                            corrected.withAdjustedVideoCounts(
                                videoId = videoId,
                                likesDelta = if (confirmedLiked) 1 else -1,
                            )
                        }
                    }
                }
                .onFailure { error ->
                    _uiState.update { state ->
                        state.copy(
                            likedVideoIds = if (wasLiked) state.likedVideoIds + videoId else state.likedVideoIds - videoId,
                            pendingVideoLikeIds = state.pendingVideoLikeIds - videoId,
                            videoActionMessage = if (error is com.afilishop.app.data.VideoMembershipException) error.message else backendFailureMessage(error, "curtida"),
                        ).withAdjustedVideoCounts(
                            videoId = videoId,
                            likesDelta = if (shouldLike) -1 else 1,
                        )
                    }
                }
            refreshVideoCounts(videoId)
            if (videoInteractions.isCurrent(write.session, _uiState.value.user?.id)) loadVideoInteractions()
        }
    }

    fun toggleVideoSave(
        videoId: String,
        displayedVideo: SocialVideo? = null,
        onConfirmed: ((Boolean) -> Unit)? = null,
    ) {
        if (!ensureSocialFeatures("salvar vídeos")) return
        val current = _uiState.value
        val userId = current.user?.id ?: return
        if (videoId.isBlank() || videoId in current.pendingVideoSaveIds) return

        val wasSaved = videoId in current.savedVideoIds
        val shouldSave = !wasSaved
        // Retain the item even when this is the only list containing the video.
        val originalVideo = current.savedVideos.firstOrNull { it.id == videoId }
            ?: displayedVideo
            ?: current.videos.firstOrNull { it.id == videoId }
            ?: current.profileVideos.firstOrNull { it.id == videoId }
        val write = videoInteractions.begin(videoId, userId, membership = true)
        _uiState.update { state ->
            state.copy(
                savedVideoIds = if (shouldSave) state.savedVideoIds + videoId else state.savedVideoIds - videoId,
                pendingVideoSaveIds = state.pendingVideoSaveIds + videoId,
                videoActionMessage = null,
            ).withAdjustedVideoCounts(
                videoId = videoId,
                savesDelta = if (shouldSave) 1 else -1,
                displayedVideo = originalVideo,
            ).withSavedVideoMembership(videoId, shouldSave, originalVideo)
        }

        viewModelScope.launch {
            val result = repository.setVideoSave(userId, videoId, shouldSave)
            if (!videoInteractions.finish(write, _uiState.value.user?.id)) return@launch
            result
                .onSuccess { confirmedSaved ->
                    onConfirmed?.invoke(confirmedSaved)
                    _uiState.update { state ->
                        val corrected = state.copy(
                            savedVideoIds = if (confirmedSaved) {
                                state.savedVideoIds + videoId
                            } else {
                                state.savedVideoIds - videoId
                            },
                            pendingVideoSaveIds = state.pendingVideoSaveIds - videoId,
                        ).withSavedVideoMembership(videoId, confirmedSaved, originalVideo)
                        if (confirmedSaved == shouldSave) {
                            corrected
                        } else {
                            corrected.withAdjustedVideoCounts(
                                videoId = videoId,
                                savesDelta = if (confirmedSaved) 1 else -1,
                            )
                        }
                    }
                }
                .onFailure { error ->
                    _uiState.update { state ->
                        state.copy(
                            savedVideoIds = if (wasSaved) state.savedVideoIds + videoId else state.savedVideoIds - videoId,
                            pendingVideoSaveIds = state.pendingVideoSaveIds - videoId,
                            videoActionMessage = "Não foi possível salvar o vídeo agora. Tente novamente.",
                        ).withAdjustedVideoCounts(
                            videoId = videoId,
                            savesDelta = if (shouldSave) -1 else 1,
                        ).withSavedVideoMembership(videoId, wasSaved, originalVideo)
                    }
                }
            refreshVideoCounts(videoId)
            if (videoInteractions.isCurrent(write.session, _uiState.value.user?.id)) loadVideoInteractions()
        }
    }

    fun loadVideoInteractions() {
        val userId = _uiState.value.user?.id ?: return
        val snapshot = videoInteractions.snapshot(userId)
        _uiState.update { it.copy(isSavedVideosLoading = true) }
        viewModelScope.launch {
            val snapshots = coroutineScope {
                val liked = async { repository.loadLikedVideoIdsSnapshot(userId) }
                val saved = async { repository.loadSavedVideoIdsSnapshot(userId) }
                val savedVideos = async { repository.loadSavedVideosSnapshot(userId) }
                Triple(liked.await(), saved.await(), savedVideos.await())
            }
            _uiState.update { state ->
                if (!videoInteractions.isCurrent(snapshot.session, state.user?.id)) {
                    state
                } else if (!videoInteractions.canApply(snapshot, state.user?.id)) {
                    state.copy(isSavedVideosLoading = false)
                } else {
                    state.copy(
                        likedVideoIds = snapshots.first ?: state.likedVideoIds,
                        savedVideoIds = snapshots.second ?: state.savedVideoIds,
                        savedVideos = snapshots.third ?: state.savedVideos,
                        savedVideosError = if (snapshots.second == null || snapshots.third == null) {
                            "Não foi possível atualizar os vídeos salvos. Tente novamente."
                        } else null,
                        isSavedVideosLoading = false,
                    )
                }
            }
        }
    }

    fun loadSavedVideos() {
        val userId = _uiState.value.user?.id ?: return
        val snapshot = videoInteractions.snapshot(userId)
        val hasCachedSavedContent = _uiState.value.savedVideos.isNotEmpty() ||
            _uiState.value.savedVideoIds.isNotEmpty()
        _uiState.update { it.copy(isSavedVideosLoading = !hasCachedSavedContent) }
        viewModelScope.launch {
            val (ids, videos) = coroutineScope {
                val idsRequest = async { repository.loadSavedVideoIdsSnapshot(userId) }
                val videosRequest = async { repository.loadSavedVideosSnapshot(userId) }
                idsRequest.await() to videosRequest.await()
            }
            _uiState.update { state ->
                if (!videoInteractions.isCurrent(snapshot.session, state.user?.id)) {
                    state
                } else if (!videoInteractions.canApply(snapshot, state.user?.id)) {
                    state.copy(isSavedVideosLoading = false)
                } else {
                    state.copy(
                        savedVideoIds = ids ?: state.savedVideoIds,
                        savedVideos = videos ?: state.savedVideos,
                        savedVideosError = if (ids == null || videos == null) {
                            "Não foi possível atualizar os vídeos salvos. Tente novamente."
                        } else null,
                        isSavedVideosLoading = false,
                    )
                }
            }
        }
    }

    fun refreshVideoInteractionCounts(videoId: String) {
        if (videoId.isBlank()) return
        val viewer = _uiState.value.user?.id
        val key = viewer to videoId
        val now = SystemClock.elapsedRealtime()
        val previous = passiveVideoCountRequests[key]
        if (previous != null && now - previous < 15_000L) return
        passiveVideoCountRequests.remove(key)
        passiveVideoCountRequests[key] = now
        while (passiveVideoCountRequests.size > 256) {
            passiveVideoCountRequests.remove(passiveVideoCountRequests.keys.first())
        }
        viewModelScope.launch {
            if (_uiState.value.user?.id == viewer) refreshVideoCounts(videoId)
        }
    }

    /** Traz do banco os números reais do vídeo para o app nunca voltar a zero. */
    private suspend fun refreshVideoCounts(videoId: String) {
        val snapshot = videoInteractions.counts(videoId, _uiState.value.user?.id)
        if (!videoInteractions.canApply(snapshot, _uiState.value.user?.id)) return
        val counts = repository.loadVideoCounts(videoId) ?: return
        _uiState.update { state ->
            if (videoInteractions.canApply(snapshot, state.user?.id)) state.withVideoCounts(counts)
            else state
        }
    }

    private val pendingDirectVideoShares = mutableSetOf<Triple<String, String, String>>()

    /** A confirmed send belongs to the ViewModel, not the disappearing share sheet. */
    fun sendVideoToFriends(
        context: android.content.Context,
        viewerId: String,
        video: SocialVideo,
        recipientIds: List<String>,
        message: String,
        onShared: () -> Unit,
    ): Boolean {
        if (_uiState.value.user?.id != viewerId || !ensureSocialFeatures("compartilhar vídeos")) return false
        val recipients = recipientIds.distinct().filter { it.isNotBlank() && it != viewerId }.take(5)
        if (recipients.isEmpty() || message.isBlank()) return false
        val accepted = recipients.filter { pendingDirectVideoShares.add(Triple(viewerId, video.id, it)) }
        if (accepted.isEmpty()) return false
        val appContext = context.applicationContext
        viewModelScope.launch {
            var sent = 0
            var community: com.afilishop.app.data.CommunityRepository? = null
            try {
                val client = com.afilishop.app.data.CommunityRepository(appContext)
                community = client
                for (id in accepted) {
                    if (_uiState.value.user?.id != viewerId) break
                    try {
                        check(feedFollowingStatus(viewerId, id))
                        check(_uiState.value.user?.id == viewerId)
                        val conversationId = client.startConversation(id).getOrThrow()
                        val conversation = client.loadConversation(conversationId, reportFailure = true)
                            ?: error("Conversa indisponível")
                        check(conversation.otherUserId(viewerId) == id)
                        val messages = client.loadMessages(conversationId, reportFailure = true)
                        check(com.afilishop.app.data.conversationAccess(viewerId, conversation.status,
                            conversation.requestedBy, messages.any { it.senderId == viewerId },
                            false, conversation.moderationLocked).canSend)
                        check(_uiState.value.user?.id == viewerId)
                        client.sendMessage(conversationId, message).getOrThrow()
                        sent++
                        if (_uiState.value.user?.id == viewerId) onShared()
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (_: Exception) { /* Report only confirmed sends. No automatic duplicate retries. */ }
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { /* Report the failed batch below. */ }
            finally {
                community?.close()
                accepted.forEach { pendingDirectVideoShares.remove(Triple(viewerId, video.id, it)) }
            }
            if (_uiState.value.user?.id == viewerId) {
                val feedback = when {
                    sent == accepted.size && sent == 1 -> "Vídeo enviado."
                    sent == accepted.size -> "Vídeo enviado para $sent pessoas."
                    sent == 0 -> "Não foi possível confirmar o envio. Confira a conversa antes de tentar novamente."
                    else -> "$sent de ${accepted.size} envios confirmados. Confira as conversas restantes."
                }
                _uiState.update { if (it.user?.id == viewerId) it.copy(videoActionMessage = feedback) else it }
            }
        }
        return true
    }

    fun recordVideoShare(videoId: String, displayedVideo: SocialVideo? = null) {
        if (_uiState.value.user != null && !ensureSocialFeatures("interagir com vídeos")) return
        // Compartilhar continua disponível sem login, mas a tabela de métricas
        // aceita somente eventos autenticados. Evita exibir um falso erro após o chooser.
        if (videoId.isBlank() || _uiState.value.user == null) return
        val write = videoInteractions.begin(videoId, _uiState.value.user?.id, membership = false)
        _uiState.update { state ->
            state.copy(videoActionMessage = null)
                .withAdjustedVideoCounts(videoId = videoId, sharesDelta = 1, displayedVideo = displayedVideo)
        }
        viewModelScope.launch {
            val recorded = repository.recordVideoShare(videoId)
            if (!videoInteractions.finish(write, _uiState.value.user?.id)) return@launch
            if (!recorded) {
                _uiState.update { state ->
                    state.copy(videoActionMessage = "Não foi possível registrar o compartilhamento.")
                        .withAdjustedVideoCounts(videoId = videoId, sharesDelta = -1)
                }
            }
            refreshVideoCounts(videoId)
        }
    }

    fun beginVideoView(videoId: String, impressionId: String, viewerId: String? = _uiState.value.user?.id) {
        if (viewerId == null || viewerId != _uiState.value.user?.id || videoId.isBlank() || impressionId.isBlank()) return
        viewModelScope.launch {
            if (_uiState.value.user?.id == viewerId) repository.beginVideoView(videoId, impressionId, viewerId)
        }
    }

    fun recordVideoView(videoId: String, impressionId: String, watchedMs: Long, viewerId: String? = _uiState.value.user?.id) {
        if (viewerId == null || viewerId != _uiState.value.user?.id ||
            videoId.isBlank() || impressionId.isBlank() || watchedMs < 3_000L) return
        val write = videoInteractions.begin(videoId, viewerId, membership = false)
        viewModelScope.launch {
            if (_uiState.value.user?.id != viewerId) return@launch
            val receipt = repository.recordVideoView(videoId, impressionId, watchedMs, viewerId)
            if (!videoInteractions.finish(write, _uiState.value.user?.id)) return@launch
            // Only display a server count. A retry/cooldown never adds a local +1.
            receipt?.viewsCount?.let { total ->
                _uiState.update { state -> state.withVideoCounts(VideoCountsRow(
                    id = videoId, viewsCount = total, likesCount = null, commentsCount = null,
                    savesCount = null, sharesCount = null,
                )) }
            }
            refreshVideoCounts(videoId)
        }
    }

    private data class EngagementReport(
        val viewerId: String, val videoId: String, val impressionId: String,
        val watchTimeMs: Long, val durationMs: Long, val completed: Boolean,
        val replayCount: Int, val quickSkip: Boolean,
    )
    // Main-thread confined. Keep only the newest cumulative report per impression.
    private val pendingEngagement = linkedMapOf<Pair<String, String>, EngagementReport>()
    private var engagementWorker: Job? = null

    fun recordVideoEngagement(
        videoId: String,
        impressionId: String,
        watchTimeMs: Long,
        videoDurationMs: Long,
        completed: Boolean,
        replayCount: Int,
        quickSkip: Boolean,
        viewerId: String? = _uiState.value.user?.id,
    ) {
        if (viewerId == null || viewerId != _uiState.value.user?.id ||
            videoId.isBlank() || impressionId.isBlank() ||
            videoDurationMs !in 1_000L..3_600_000L) return
        val key = viewerId to impressionId
        val old = pendingEngagement[key]
        if (old != null && old.watchTimeMs > watchTimeMs) return
        pendingEngagement[key] = EngagementReport(viewerId, videoId, impressionId,
            watchTimeMs, videoDurationMs, completed, replayCount, quickSkip)
        while (pendingEngagement.size > 32) pendingEngagement.remove(pendingEngagement.keys.first())
        if (engagementWorker?.isActive == true) return
        engagementWorker = viewModelScope.launch {
            while (pendingEngagement.isNotEmpty()) {
                val nextKey = pendingEngagement.keys.first()
                var sent = false
                var last: EngagementReport? = null
                for (attempt in 0..2) {
                    val report = pendingEngagement[nextKey] ?: break
                    if (report.viewerId != _uiState.value.user?.id) break
                    last = report
                    sent = repository.recordVideoEngagement(
                        videoId = report.videoId,
                        impressionId = report.impressionId,
                        watchTimeMs = report.watchTimeMs,
                        videoDurationMs = report.durationMs,
                        completed = report.completed,
                        replayCount = report.replayCount,
                        quickSkip = report.quickSkip,
                        expectedViewerId = report.viewerId,
                    )
                    if (sent) break
                    if (attempt < 2) delay(if (attempt == 0) 1_000L else 3_000L)
                }
                // Do not discard a newer report queued while a request was in flight.
                if (pendingEngagement[nextKey] === last || last == null) pendingEngagement.remove(nextKey)
                if (!sent && last != null) android.util.Log.w("AfiliShopEngagement", "Report not acknowledged after bounded retries")
            }
        }
    }

    fun markVideoNotInterested(videoId: String) {
        if (!ensureSocialFeatures("personalizar o feed")) return
        if (videoId.isBlank()) return
        viewModelScope.launch {
            val ok = repository.setVideoNotInterested(videoId)
            _uiState.update {
                it.copy(
                    videoActionMessage = if (ok) {
                        "Vamos mostrar menos conteúdos parecidos."
                    } else {
                        "Não conseguimos atualizar sua preferência agora."
                    },
                )
            }
        }
    }

    suspend fun watchVideoCounts(videoId: String) = coroutineScope {
        launch {
            repository.observeVideoCounts(videoId)
                .retryWhen { _, attempt ->
                    val reconnectDelay = when (attempt) {
                        0L -> 2_000L
                        1L -> 5_000L
                        2L -> 10_000L
                        else -> 30_000L
                    }
                    delay(reconnectDelay)
                    true
                }
                .collect { counts ->
                    val snapshot = videoInteractions.counts(videoId, _uiState.value.user?.id)
                    _uiState.update { state ->
                        if (videoInteractions.canApply(snapshot, state.user?.id)) state.withVideoCounts(counts) else state
                    }
                }
        }
        // Realtime is the primary path for the existing counters. Reposts
        // use an exact table count, initially and during slow reconciliation.
        refreshVideoRepostCount(videoId)
        while (true) {
            delay(60_000)
            refreshVideoCounts(videoId)
            refreshVideoRepostCount(videoId)
        }
    }

    private suspend fun refreshVideoRepostCount(videoId: String) {
        val viewer = _uiState.value.user?.id ?: return
        videoRepostMutex.withLock {
            if (_uiState.value.user?.id == viewer) updateVideoRepostCountLocked(viewer, videoId)
        }
    }

    private suspend fun updateVideoRepostCountLocked(viewerId: String, videoId: String) {
        val count = try {
            repository.loadVideoRepostCount(viewerId, videoId)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        _uiState.update { state ->
            if (state.user?.id != viewerId) state
            else state.copy(videoRepostCounts = if (count == null) state.videoRepostCounts - videoId
                else state.videoRepostCounts + (videoId to count))
        }
    }

    suspend fun isVideoReposted(viewerId: String, videoId: String): Boolean {
        check(_uiState.value.user?.id == viewerId)
        val result = repository.isVideoReposted(viewerId, videoId)
        check(_uiState.value.user?.id == viewerId)
        return result
    }

    suspend fun setVideoRepost(viewerId: String, videoId: String, enabled: Boolean): Boolean {
        check(_uiState.value.user?.id == viewerId)
        check(ensureSocialFeatures("republicar vídeos"))
        return videoRepostMutex.withLock {
            check(_uiState.value.user?.id == viewerId)
            val confirmed = repository.setVideoRepost(viewerId, videoId, enabled)
            check(_uiState.value.user?.id == viewerId)
            updateVideoRepostCountLocked(viewerId, videoId)
            confirmed
        }
    }

    suspend fun loadProfileReposts(userId: String): List<SocialVideo> = repository.loadProfileReposts(userId)

    suspend fun ownSharePublications(viewerId: String): List<SocialVideo> {
        check(_uiState.value.user?.id == viewerId)
        val videos = repository.ownSharePublications(viewerId)
        check(_uiState.value.user?.id == viewerId)
        return videos
    }

    suspend fun socialUsers(id: String, followers: Boolean, query: String, offset: Int) =
        repository.socialUsers(id, followers, query, offset)

    suspend fun feedFollowingStatus(viewerId: String, creatorId: String): Boolean {
        check(_uiState.value.user?.id == viewerId && viewerId != creatorId)
        val following = repository.confirmedFollowing(viewerId, creatorId)
        check(_uiState.value.user?.id == viewerId)
        return following
    }

    suspend fun followCreatorFromFeed(viewerId: String, creatorId: String): Boolean {
        if (_uiState.value.user?.id != viewerId || viewerId == creatorId) return false
        if (!ensureSocialFeatures("seguir perfis")) return false
        return try {
            val confirmed = setSocialFollowing(creatorId, true)
            if (!confirmed) _uiState.update {
                if (it.user?.id == viewerId) it.copy(videoActionMessage = "Não foi possível seguir este perfil. Tente novamente.") else it
            }
            confirmed && _uiState.value.user?.id == viewerId
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            _uiState.update {
                if (it.user?.id == viewerId) it.copy(videoActionMessage = "Não foi possível seguir este perfil. Tente novamente.") else it
            }
            false
        }
    }

    suspend fun setSocialFollowing(id: String, following: Boolean): Boolean {
        if (!ensureSocialFeatures("seguir perfis")) return _uiState.value.isFollowingPublicProfile
        val viewer = _uiState.value.user?.id ?: error("Entre para seguir este perfil.")
        val result = repository.setFollow(viewer, id, following)
        _uiState.update { state ->
            if (state.user?.id == viewer && state.publicProfileId == id) state.copy(isFollowingPublicProfile = result) else state
        }
        // Reconcile totals from the server: a repeated request on another device
        // must not increment the local count a second time.
        try {
            val ownProfile = repository.loadProfile(viewer)
            val targetProfile = if (_uiState.value.publicProfileId == id) repository.loadProfile(id) else null
            _uiState.update { state ->
                if (state.user?.id != viewer) state else state.copy(
                    profile = ownProfile ?: state.profile,
                    socialProfile = if (state.publicProfileId == id) targetProfile ?: state.socialProfile else state.socialProfile,
                )
            }
        } catch (cancelled: CancellationException) { throw cancelled
        } catch (_: Exception) { /* The follow already succeeded; reconciliation retries on refresh. */ }
        return result
    }

    fun editVideoComment(videoId: String, id: String, content: String, onDone: () -> Unit) {
        if (!ensureSocialFeatures("editar comentários")) return
        val user = _uiState.value.user?.id ?: return
        if (_uiState.value.isCommentSending || content.isBlank()) return
        _uiState.update { it.copy(isCommentSending = true) }
        viewModelScope.launch {
            try {
                if (repository.editVideoComment(id, content) && _uiState.value.user?.id == user) {
                    _uiState.update { it.copy(videoComments = it.videoComments.map { row ->
                        if (row.id == id) row.copy(content = content.trim(), editedAt = Instant.now().toString()) else row
                    }) }
                    onDone()
                }
            } catch (cancelled: CancellationException) { throw cancelled
            } catch (error: Exception) { _uiState.update { it.copy(videoActionMessage = backendFailureMessage(error, "comentário")) }
            } finally { if (_uiState.value.user?.id == user) _uiState.update { it.copy(isCommentSending = false) } }
        }
    }

    fun toggleVideoCommentLike(id: String) = updateVideoCommentVote(id, false)

    fun toggleVideoCommentDislike(id: String) = updateVideoCommentVote(id, true)

    private fun updateVideoCommentVote(id: String, dislike: Boolean) {
        if (!ensureSocialFeatures("reagir a comentários")) return
        val user = _uiState.value.user?.id ?: return
        val original = _uiState.value.videoComments.firstOrNull { it.id == id } ?: return
        if (id in _uiState.value.pendingCommentIds || (dislike && !original.extrasAvailable)) return
        val vote = if (dislike) {
            if (original.disliked) "none" else "dislike"
        } else if (original.liked) "none" else "like"
        _uiState.update { it.copy(pendingCommentIds = it.pendingCommentIds + id, videoActionMessage = null) }
        viewModelScope.launch {
            try {
                val result = if (original.extrasAvailable) repository.setVideoCommentVote(id, vote) else {
                    val legacy = repository.setVideoCommentLike(id, vote == "like")
                    com.afilishop.app.model.VideoCommentVote(legacy.id, legacy.liked, false, legacy.likesCount)
                }
                if (_uiState.value.user?.id == user) _uiState.update { it.copy(videoComments = it.videoComments.map { row ->
                    if (row.id == id) row.copy(liked = result.liked, disliked = result.disliked && !result.liked,
                        likesCount = result.likesCount.coerceAtLeast(0)) else row
                }) }
            } catch (cancelled: CancellationException) { throw cancelled
            } catch (error: Exception) {
                if (_uiState.value.user?.id == user) _uiState.update { it.copy(videoActionMessage = backendFailureMessage(error, "reação")) }
            } finally { if (_uiState.value.user?.id == user) _uiState.update { it.copy(pendingCommentIds = it.pendingCommentIds - id) } }
        }
    }

    fun toggleVideoCommentPin(id: String) = updateVideoCommentCreatorAction(id, true)

    fun toggleVideoCommentCreatorHeart(id: String) = updateVideoCommentCreatorAction(id, false)

    private fun updateVideoCommentCreatorAction(id: String, pin: Boolean) {
        if (!ensureSocialFeatures("moderar comentários")) return
        val user = _uiState.value.user?.id ?: return
        val original = _uiState.value.videoComments.firstOrNull { it.id == id } ?: return
        if (!original.extrasAvailable || (pin && original.parentId != null) ||
            _uiState.value.pendingCommentIds.isNotEmpty()) return
        _uiState.update { it.copy(pendingCommentIds = it.pendingCommentIds + id, videoActionMessage = null) }
        viewModelScope.launch {
            try {
                val confirmed = if (pin) repository.setVideoCommentPin(id, !original.pinned)
                    else repository.setVideoCommentCreatorHeart(id, !original.creatorHearted)
                if (_uiState.value.user?.id == user) _uiState.update { current ->
                    if (current.commentsForVideoId != original.videoId) current else current.copy(
                        videoComments = current.videoComments.map { row ->
                            when {
                                pin && row.id == id -> row.copy(pinned = confirmed)
                                pin && confirmed && row.videoId == original.videoId -> row.copy(pinned = false)
                                !pin && row.id == id -> row.copy(creatorHearted = confirmed)
                                else -> row
                            }
                        },
                    )
                }
            } catch (cancelled: CancellationException) { throw cancelled
            } catch (error: Exception) {
                if (_uiState.value.user?.id == user) _uiState.update { it.copy(videoActionMessage = backendFailureMessage(error, "comentário")) }
            } finally { if (_uiState.value.user?.id == user) _uiState.update { it.copy(pendingCommentIds = it.pendingCommentIds - id) } }
        }
    }

    fun loadVideoComments(videoId: String) {
        val viewerId = _uiState.value.user?.id
        _uiState.update { it.copy(commentsForVideoId = videoId, videoComments = if (it.commentsForVideoId == videoId) it.videoComments else emptyList()) }
        viewModelScope.launch {
            _uiState.update { it.copy(isCommentsLoading = true) }
            try {
                val comments = repository.listVideoComments(videoId)
                _uiState.update { state ->
                    if (state.commentsForVideoId == videoId && state.user?.id == viewerId) state.copy(videoComments = comments.map { row ->
                        if (row.id in state.pendingCommentIds) state.videoComments.firstOrNull { it.id == row.id } ?: row else row
                    }) else state
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update { it.copy(videoActionMessage = backendFailureMessage(error, "comentários")) }
            } finally {
                _uiState.update { it.copy(isCommentsLoading = false) }
            }
        }
    }

    fun addVideoComment(videoId: String, content: String, parentId: String? = null, onSuccess: () -> Unit = {}) {
        if (!ensureSocialFeatures("comentar")) return
        val userId = _uiState.value.user?.id ?: return
        if (content.isBlank() || _uiState.value.isCommentSending) return
        _uiState.update { it.copy(isCommentSending = true, videoActionMessage = null) }
        viewModelScope.launch {
            try {
                if (repository.addVideoComment(userId, videoId, content, parentId) && _uiState.value.user?.id == userId) {
                    onSuccess()
                    loadVideoComments(videoId)
                    refreshVideoCounts(videoId)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (_uiState.value.user?.id == userId) {
                    _uiState.update { it.copy(videoActionMessage = backendFailureMessage(error, "comentário")) }
                }
            } finally {
                _uiState.update { it.copy(isCommentSending = false) }
            }
        }
    }

    fun deleteVideoComment(videoId: String, commentId: String) {
        viewModelScope.launch {
            val ok = repository.deleteOwnVideoComment(commentId)
            _uiState.update {
                it.copy(
                    moderationMessage = if (ok) "Comentário excluído." else "Não foi possível excluir o comentário.",
                )
            }
            if (ok) {
                loadVideoComments(videoId)
                refreshVideoCounts(videoId)
            }
        }
    }

    fun reportVideoComment(commentId: String, creatorId: String, reason: String) {
        viewModelScope.launch {
            val ok = repository.reportVideoComment(commentId, creatorId, reason)
            _uiState.update {
                it.copy(
                    moderationMessage = if (ok) {
                        "Comentário enviado para a moderação da AfiliShop."
                    } else {
                        "Não foi possível denunciar o comentário."
                    },
                )
            }
        }
    }

    fun requestPasswordReset(email: String) {
        viewModelScope.launch {
            val ok = repository.requestPasswordReset(email)
            _uiState.update { it.copy(authMessage = if (ok) "Confira seu e-mail para redefinir a senha." else "Não foi possível enviar o e-mail de recuperação.") }
        }
    }

    fun updatePassword(password: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            val ok = repository.updatePassword(password)
            _uiState.update { it.copy(accountMessage = if (ok) "Senha atualizada." else "Não foi possível atualizar a senha.") }
            if (ok) onDone()
        }
    }

    suspend fun profileSocialState(userId: String) = repository.profileSocialState(userId)
    suspend fun setProfileHistory(viewerId: String, enabled: Boolean) = repository.setProfileHistory(viewerId, enabled)
    suspend fun profileVisitors(before: com.afilishop.app.model.ProfileVisitor? = null) = repository.profileVisitors(before)
    suspend fun setProfileLike(viewerId: String, userId: String, liked: Boolean) = repository.setProfileLike(viewerId, userId, liked)
    suspend fun recordIdentifiedProfileVisit(viewerId: String, userId: String) = repository.recordIdentifiedProfileVisit(viewerId, userId)

    fun loadPublicProfile(userId: String) {
        loadSocialProfile(userId)
    }

    fun loadSocialProfile(userId: String) {
        if (_uiState.value.user?.id == userId) viewModelScope.launch(Dispatchers.IO) {
            repository.flushProfileCoverCleanup(userId)
        }
        if (userId.isBlank()) return
        val current = _uiState.value
        val viewerId = current.user?.id
        if (viewerId != null && viewerId != userId) {
            viewModelScope.launch { repository.recordProfileVisit(userId, "profile") }
        }
        val coverRevision = profileCoverRevision
        val isSameProfile = current.publicProfileId == userId
        val cachedProfile = when {
            isSameProfile -> current.socialProfile
            viewerId == userId -> current.profile
            else -> current.videos.firstOrNull { it.userId == userId }?.profile
        }
        val cachedVideos = if (isSameProfile && current.profileVideos.isNotEmpty()) {
            current.profileVideos
        } else {
            current.videos.filter { it.userId == userId }
        }
        val cachedProducts = if (isSameProfile) current.profileProducts else emptyList()
        val cachedFollowing = isSameProfile && current.isFollowingPublicProfile
        val hasCachedProfileContent =
            cachedProfile != null || cachedVideos.isNotEmpty() || cachedProducts.isNotEmpty()

        socialProfileLoadJob?.cancel()
        _uiState.update {
            it.copy(
                isProfileLoading = !hasCachedProfileContent,
                publicProfileId = userId,
                socialProfile = cachedProfile,
                profileVideos = cachedVideos,
                profileProducts = cachedProducts,
                isFollowingPublicProfile = cachedFollowing,
            )
        }
        socialProfileLoadJob = viewModelScope.launch {
            try {
                coroutineScope {
                    launch {
                        val freshProfile = repository.loadProfile(userId)
                        if (freshProfile != null) {
                            _uiState.update {
                                val shownProfile = if (it.user?.id == userId && coverRevision != profileCoverRevision) {
                                    freshProfile.copy(coverUrl = it.profile?.coverUrl, coverAudioEnabled = it.profile?.coverAudioEnabled == true)
                                } else freshProfile
                                if (it.publicProfileId == userId) it.copy(
                                    socialProfile = shownProfile,
                                    profile = if (it.user?.id == userId) shownProfile else it.profile,
                                ) else it
                            }
                        }
                    }
                    launch {
                        val freshVideos = repository.loadProfileVideos(userId)
                        _uiState.update {
                            if (it.publicProfileId != userId) {
                                it
                            } else if (freshVideos.isNotEmpty() || cachedVideos.isEmpty()) {
                                it.copy(profileVideos = freshVideos)
                            } else {
                                it
                            }
                        }
                    }
                    launch {
                        val freshProducts = repository.loadProfileProducts(userId)
                        _uiState.update {
                            if (it.publicProfileId != userId) {
                                it
                            } else if (freshProducts.isNotEmpty() || cachedProducts.isEmpty()) {
                                it.copy(profileProducts = freshProducts)
                            } else {
                                it
                            }
                        }
                    }
                    launch {
                        val following = if (viewerId != null && viewerId != userId) {
                            repository.isFollowing(viewerId, userId)
                        } else {
                            false
                        }
                        _uiState.update {
                            if (it.publicProfileId == userId) {
                                it.copy(isFollowingPublicProfile = following)
                            } else {
                                it
                            }
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update {
                    if (it.publicProfileId == userId) it.copy(error = backendFailureMessage(error, "perfil")) else it
                }
            } finally {
                _uiState.update {
                    if (it.publicProfileId == userId) it.copy(isProfileLoading = false) else it
                }
            }
        }
    }

    fun toggleFollow(userId: String) {
        val viewerId = _uiState.value.user?.id ?: return
        viewModelScope.launch {
            try { setSocialFollowing(userId, !repository.isFollowing(viewerId, userId))
            } catch (cancelled: CancellationException) { throw cancelled
            } catch (_: Exception) {
                _uiState.update { if (it.user?.id == viewerId) it.copy(error = "Não foi possível atualizar este perfil.") else it }
            }
        }
    }

    fun updateProfile(
        displayName: String,
        bio: String,
        avatarUrl: String? = null,
        phone: String? = null,
    ) {
        val userId = _uiState.value.user?.id ?: return
        viewModelScope.launch {
            val ok = repository.updateProfile(
                userId,
                ProfileUpdatePayload(
                    displayName = displayName,
                    bio = bio,
                    avatarUrl = avatarUrl,
                    phone = phone,
                ),
            )
            val profile = try {
                repository.loadProfile(userId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update { it.copy(error = backendFailureMessage(error, "perfil")) }
                _uiState.value.profile
            }
            _uiState.update {
                it.copy(
                    profile = profile,
                    socialProfile = profile,
                    accountMessage = if (ok) "Perfil atualizado." else "Não foi possível atualizar o perfil.",
                )
            }
        }
    }

    fun consumeProfileCoverMessage(message: String) {
        _uiState.update { state ->
            if (state.profileCoverMessage == message) state.copy(profileCoverMessage = null) else state
        }
    }

    fun uploadProfileCover(uri: Uri) = changeProfileCover { userId ->
        repository.uploadProfileCover(userId, uri)
    }

    fun removeProfileCover() = changeProfileCover { userId ->
        repository.removeProfileCover(userId)
        null
    }

    suspend fun claimProfileCoverAudio(ownerId: String): Boolean = repository.claimProfileCoverAudio(ownerId)

    private fun changeProfileCover(action: suspend (String) -> com.afilishop.app.data.ProfileCoverState?) {
        val current = _uiState.value
        val userId = current.user?.id ?: return
        if (current.isProfileCoverSaving) return
        profileCoverRevision++
        _uiState.update { it.copy(isProfileCoverSaving = true, profileCoverMessage = null) }
        viewModelScope.launch {
            try {
                val cover = action(userId)
                _uiState.update {
                    if (it.user?.id != userId) it else it.copy(
                        profile = it.profile?.copy(coverUrl = cover?.url, coverAudioEnabled = cover?.audioEnabled == true),
                        socialProfile = if (it.publicProfileId == userId) it.socialProfile?.copy(coverUrl = cover?.url, coverAudioEnabled = cover?.audioEnabled == true) else it.socialProfile,
                        profileCoverMessage = if (cover == null) "Capa removida." else "Capa atualizada.",
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update {
                    if (it.user?.id != userId) it else it.copy(profileCoverMessage =
                        if (error is IllegalArgumentException) error.message
                        else "Não foi possível salvar a capa. Tente novamente.")
                }
            } finally {
                _uiState.update { if (it.user?.id == userId) it.copy(isProfileCoverSaving = false) else it }
            }
        }
    }

    fun uploadProfileAvatar(uri: Uri, contentType: String) {
        val userId = _uiState.value.user?.id ?: return
        val extension = when {
            contentType.contains("png", ignoreCase = true) -> "png"
            contentType.contains("webp", ignoreCase = true) -> "webp"
            contentType.contains("gif", ignoreCase = true) -> "gif"
            else -> "jpg"
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isUploading = true, accountMessage = null) }
            val url = runCatching {
                repository.uploadObject(
                    bucket = "avatars",
                    path = "$userId/profile-${Instant.now().toEpochMilli()}.$extension",
                    contentUri = uri,
                    contentType = contentType,
                )
            }.getOrNull()
            val ok = url != null && repository.updateProfile(
                userId,
                ProfileUpdatePayload(avatarUrl = url),
            )
            val profile = try {
                repository.loadProfile(userId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update { it.copy(error = backendFailureMessage(error, "foto de perfil")) }
                _uiState.value.profile
            }
            _uiState.update {
                it.copy(
                    isUploading = false,
                    profile = profile,
                    socialProfile = profile,
                    accountMessage = if (ok) "Foto de perfil atualizada." else "Não foi possível atualizar a foto.",
                )
            }
        }
    }

    fun uploadWelcomeVideo(uri: Uri, contentType: String) {
        val userId = _uiState.value.user?.id ?: return
        val extension = when {
            contentType.contains("webm", ignoreCase = true) -> "webm"
            contentType.contains("quicktime", ignoreCase = true) -> "mov"
            else -> "mp4"
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isUploading = true, accountMessage = null) }
            val url = runCatching {
                repository.uploadObject(
                    bucket = "avatars",
                    path = "$userId/welcome-${Instant.now().toEpochMilli()}.$extension",
                    contentUri = uri,
                    contentType = contentType,
                )
            }.getOrNull()
            val ok = url != null && repository.updateProfile(
                userId,
                ProfileUpdatePayload(welcomeType = "video", welcomeVideoUrl = url),
            )
            _uiState.update {
                it.copy(
                    isUploading = false,
                    accountMessage = if (ok) {
                        "Vídeo de entrada atualizado."
                    } else {
                        "Não foi possível atualizar o vídeo de entrada."
                    },
                )
            }
        }
    }

    fun reportVideo(videoId: String, creatorId: String, reason: String) {
        viewModelScope.launch {
            val ok = repository.reportVideo(videoId, creatorId, reason)
            _uiState.update {
                it.copy(
                    moderationMessage = if (ok) {
                        "Denúncia enviada para a moderação da AfiliShop."
                    } else {
                        "Não foi possível enviar a denúncia."
                    },
                )
            }
        }
    }

    fun blockCreator(creatorId: String) {
        viewModelScope.launch {
            val ok = repository.blockUser(creatorId)
            _uiState.update {
                if (ok) {
                    it.copy(
                        videos = it.videos.filterNot { video -> video.userId == creatorId },
                        profileVideos = it.profileVideos.filterNot { video -> video.userId == creatorId },
                        moderationMessage = "Conta bloqueada. O conteúdo foi removido do seu feed.",
                    )
                } else {
                    it.copy(moderationMessage = "Não foi possível bloquear esta conta.")
                }
            }
        }
    }

    fun deleteOwnVideo(videoId: String) {
        val owner = _uiState.value.user?.id ?: return
        viewModelScope.launch {
            val ok = try {
                repository.deleteOwnVideo(videoId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            _uiState.update {
                if (it.user?.id != owner) it
                else if (ok) it.copy(
                    videos = it.videos.filterNot { video -> video.id == videoId },
                    profileVideos = it.profileVideos.filterNot { video -> video.id == videoId },
                    savedVideos = it.savedVideos.filterNot { video -> video.id == videoId },
                    savedVideoIds = it.savedVideoIds - videoId,
                    likedVideoIds = it.likedVideoIds - videoId,
                    moderationMessage = "Vídeo excluído.",
                ) else it.copy(moderationMessage = "Não foi possível confirmar a exclusão do vídeo.")
            }
            // Storage cleanup is registered by the database trigger. Do not
            // delete shared files or evidence based on an outdated local row.
        }
    }

    fun loadAdminData() {
        if (!_uiState.value.isAdmin) return
        viewModelScope.launch {
            repository.loadAdminData()
                .onSuccess { response -> _uiState.update { it.copy(adminData = response) } }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(adminBannerMessage = backendFailureMessage(error, "painel administrativo"))
                    }
                }
        }
    }

    fun adminDeactivateVideo(videoId: String) {
        viewModelScope.launch {
            repository.adminAction(AdminActionRequest("deactivate_video", id = videoId))
                .onSuccess {
                    _uiState.update { it.copy(videos = it.videos.filterNot { row -> row.id == videoId },
                        profileVideos = it.profileVideos.filterNot { row -> row.id == videoId },
                        savedVideos = it.savedVideos.filterNot { row -> row.id == videoId }, adminBannerMessage = "Vídeo desativado.") }
                    loadAdminData()
                }
                .onFailure { error -> _uiState.update { it.copy(adminBannerMessage = backendFailureMessage(error, "moderação do vídeo")) } }
        }
    }

    suspend fun moderateUser(id: String, action: String, reason: String): Boolean =
        repository.adminModerateUser(id, action, reason).also { if (it) loadAdminData() }

    suspend fun adminUserHistory(id: String) = repository.adminUserHistory(id)

    suspend fun adminConfirmedVideoLabels(videoId: String, sourceUrl: String): Set<String> {
        check(_uiState.value.isAdmin) { "Administrator required" }
        return repository.adminConfirmedVideoLabels(videoId, sourceUrl)
    }

    private fun requireAdminVideoReviewer() {
        val current = _uiState.value
        check(current.isAdmin && current.user != null && current.adminAccessOwner == current.user?.id) {
            "Administrator required"
        }
    }

    suspend fun adminGetVideoReviewDraft(videoId: String, sourceUrl: String): com.afilishop.app.data.AdminVideoReviewDraft? {
        requireAdminVideoReviewer()
        return repository.adminGetVideoReviewDraft(videoId, sourceUrl).also { requireAdminVideoReviewer() }
    }

    suspend fun viewerVideoWarnings(videoId: String, sourceUrl: String): Set<String> =
        repository.viewerVideoWarnings(videoId, sourceUrl)

    suspend fun adminVideoAiCandidates(videoId: String): List<com.afilishop.app.data.AdminVideoAiCandidate> {
        requireAdminVideoReviewer()
        return repository.adminVideoAiCandidates(videoId).also { requireAdminVideoReviewer() }
    }

    suspend fun adminSaveVideoReviewDraft(videoId: String, sourceUrl: String,
        labels: Set<String>, hold: Boolean, note: String): String {
        requireAdminVideoReviewer()
        val reviewId = repository.adminSaveVideoReviewDraft(videoId, sourceUrl, labels, hold, note)
        requireAdminVideoReviewer()
        if (hold) {
            _uiState.update { it.copy(videos = it.videos.filterNot { row -> row.id == videoId },
                profileVideos = it.profileVideos.filterNot { row -> row.id == videoId },
                savedVideos = it.savedVideos.filterNot { row -> row.id == videoId },
                adminBannerMessage = "Vídeo desativado para revisão.") }
            loadAdminData()
        }
        return reviewId
    }

    suspend fun socialSafetyViolations() = repository.socialSafetyViolations()

    suspend fun reviewSocialSafety(id: String, decision: String, note: String): Boolean =
        repository.reviewSocialSafety(id, decision, note).also { if (it) loadAdminData() }

    fun uploadAdminBannerMedia(uri: Uri, contentType: String) {
        val current = _uiState.value
        val userId = current.user?.id
        if (!current.isAdmin || userId.isNullOrBlank()) {
            _uiState.update { it.copy(adminBannerMessage = "Acesso restrito à conta administradora.") }
            return
        }
        val normalizedType = contentType.lowercase()
        val mediaType = if (normalizedType.startsWith("video/")) "video" else "image"
        val extension = when (normalizedType) {
            "video/mp4" -> "mp4"
            "video/webm" -> "webm"
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            else -> "jpg"
        }
        val path = "$userId/${System.currentTimeMillis()}-${UUID.randomUUID()}.$extension"
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAdminBannerUploading = true,
                    adminBannerMessage = "Enviando mídia do banner…",
                )
            }
            val url = runCatching {
                repository.uploadObject("banners", path, uri, normalizedType)
            }.getOrNull()
            _uiState.update {
                it.copy(
                    adminBannerMediaUrl = url ?: it.adminBannerMediaUrl,
                    adminBannerMediaType = if (url != null) mediaType else it.adminBannerMediaType,
                    isAdminBannerUploading = false,
                    adminBannerMessage = if (url != null) {
                        "Mídia pronta para publicar."
                    } else {
                        "Não foi possível enviar a mídia do banner."
                    },
                )
            }
        }
    }

    fun adminCreateBanner(
        title: String,
        subtitle: String,
        linkUrl: String,
        sortOrder: Int,
        isActive: Boolean,
    ) {
        val current = _uiState.value
        if (!current.isAdmin) return
        val mediaUrl = current.adminBannerMediaUrl.orEmpty()
        if (mediaUrl.isBlank()) {
            _uiState.update { it.copy(adminBannerMessage = "Selecione uma imagem ou um vídeo para o banner.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isAdminBannerSaving = true, adminBannerMessage = "Publicando banner…") }
            repository.adminAction(
                AdminActionRequest(
                    action = "create_banner",
                    type = current.adminBannerMediaType,
                    title = title,
                    subtitle = subtitle,
                    mediaUrl = mediaUrl,
                    linkUrl = linkUrl,
                    isActive = isActive,
                    sortOrder = sortOrder,
                ),
            ).onSuccess {
                _uiState.update {
                    it.copy(
                        adminBannerMediaUrl = null,
                        adminBannerMediaType = "image",
                        isAdminBannerSaving = false,
                        adminBannerMessage = "Banner publicado na Home.",
                    )
                }
                loadAdminData()
                refresh()
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isAdminBannerSaving = false,
                        adminBannerMessage = backendFailureMessage(error, "banner"),
                    )
                }
            }
        }
    }

    fun adminSetBannerActive(bannerId: String, isActive: Boolean) {
        if (!_uiState.value.isAdmin) return
        viewModelScope.launch {
            repository.adminAction(
                AdminActionRequest("update_banner", id = bannerId, isActive = isActive),
            ).onSuccess {
                _uiState.update {
                    it.copy(adminBannerMessage = if (isActive) "Banner ativado." else "Banner pausado.")
                }
                loadAdminData()
                refresh()
            }.onFailure { error ->
                _uiState.update {
                    it.copy(adminBannerMessage = backendFailureMessage(error, "banner"))
                }
            }
        }
    }

    fun adminDeleteBanner(bannerId: String) {
        if (!_uiState.value.isAdmin) return
        viewModelScope.launch {
            repository.adminAction(AdminActionRequest("delete_banner", id = bannerId))
                .onSuccess {
                    _uiState.update { it.copy(adminBannerMessage = "Banner removido.") }
                    loadAdminData()
                    refresh()
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(adminBannerMessage = backendFailureMessage(error, "banner"))
                    }
                }
        }
    }

    fun adminUpdatePlanPricing(
        planId: String,
        priceBrl: Double,
        slots: Int,
        durationDays: Int,
        isActive: Boolean,
    ) {
        if (!_uiState.value.isAdmin || planId.isBlank()) return
        if (priceBrl < 0.0 || slots < 0 || durationDays < 1) {
            _uiState.update { it.copy(adminPricingMessage = "Revise os valores do plano antes de salvar.") }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(isAdminPricingSaving = true, adminPricingMessage = "Salvando plano…")
            }
            repository.adminAction(
                AdminActionRequest(
                    action = "update_plan_pricing",
                    id = planId,
                    priceBrl = priceBrl,
                    slots = slots,
                    durationDays = durationDays,
                    isActive = isActive,
                ),
            ).onSuccess {
                _uiState.update {
                    it.copy(isAdminPricingSaving = false, adminPricingMessage = "Plano atualizado.")
                }
                loadAdminData()
                loadPlans()
                refresh()
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isAdminPricingSaving = false,
                        adminPricingMessage = backendFailureMessage(error, "plano"),
                    )
                }
            }
        }
    }

    fun adminUpdateMonetizationSetting(key: String, value: Double) {
        if (!_uiState.value.isAdmin || key.isBlank()) return
        if (!value.isFinite() || value < 0.0) {
            _uiState.update { it.copy(adminPricingMessage = "Informe um valor válido.") }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(isAdminPricingSaving = true, adminPricingMessage = "Salvando preço…")
            }
            repository.adminAction(
                AdminActionRequest(
                    action = "update_monetization_setting",
                    key = key,
                    numericValue = value,
                ),
            ).onSuccess {
                _uiState.update {
                    it.copy(isAdminPricingSaving = false, adminPricingMessage = "Valor atualizado.")
                }
                loadAdminData()
                refresh()
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isAdminPricingSaving = false,
                        adminPricingMessage = backendFailureMessage(error, "preço"),
                    )
                }
            }
        }
    }

    fun clearAdminPricingMessage() {
        _uiState.update { it.copy(adminPricingMessage = null) }
    }

    fun clearAdminBannerMessage() {
        _uiState.update { it.copy(adminBannerMessage = null) }
    }

    fun loadAccountData(force: Boolean = false) {
        val userId = _uiState.value.user?.id ?: return
        // Access decisions must not wait for the home catalogue or account extras.
        if (_uiState.value.ageCheckState == AgeCheckState.CHECKING ||
            _uiState.value.ageAccessCheckFailed) refreshAgeAssurance()
        if (accountLoadUserId != userId) accountRefreshPolicy.invalidate()
        val hasAccountData = _uiState.value.profile?.id == userId
        if (!accountRefreshPolicy.shouldRefresh(hasAccountData, force)) return
        if (accountLoadJob?.isActive == true && accountLoadUserId == userId) return
        accountLoadJob?.cancel()
        accountLoadUserId = userId
        val snapshot = videoInteractions.snapshot(userId)
        accountLoadJob = viewModelScope.launch {
            startupReady.first { it }
            if (_uiState.value.user?.id != userId) return@launch
            _uiState.update { it.copy(isSavedVideosLoading = it.savedVideos.isEmpty()) }

            try {
                val bridgedAccount = withTimeoutOrNull(8_000L) {
                    repository.loadMobileAccountSnapshot()
                }
                val account = if (bridgedAccount != null && bridgedAccount.userId == userId) {
                    publishAdminAccess(userId, bridgedAccount.isAdmin)
                    val savedVideos = withTimeoutOrNull(8_000L) { repository.loadSavedVideosSnapshot(userId) }
                    AccountSnapshot(
                        notifications = bridgedAccount.notifications,
                        notificationPreferences = bridgedAccount.notificationPreferences,
                        conversations = bridgedAccount.conversations,
                        subscription = bridgedAccount.subscription,
                        isAdmin = bridgedAccount.isAdmin,
                        effectiveTier = bridgedAccount.effectiveTier,
                        profile = bridgedAccount.profile,
                        favoriteIds = bridgedAccount.favoriteIds.toSet(),
                        likedVideoIds = bridgedAccount.likedVideoIds.toSet(),
                        savedVideoIds = bridgedAccount.savedVideoIds.toSet(),
                        savedVideos = savedVideos,
                        points = bridgedAccount.points,
                        pointTransactions = bridgedAccount.pointTransactions,
                    )
                } else {
                    coroutineScope {
                        val notifications = async { repository.loadNotifications(userId) }
                        val notificationPreferences = async {
                            repository.loadNotificationPreferences(userId) ?: NotificationPreferences()
                        }
                        val conversations = async { repository.listConversations(userId) }
                        val subscription = async { repository.loadSubscription(userId) }
                        val isAdmin = async { repository.adminAccess(userId).also { publishAdminAccess(userId, it) } }
                        val effectiveTier = async { repository.loadEffectiveTier(userId) }
                        val profile = async { repository.loadProfile(userId) }
                        val favoriteIds = async { repository.loadFavoriteIds(userId) }
                        val likedVideoIds = async { repository.loadLikedVideoIdsSnapshot(userId) }
                        val savedVideoIds = async { repository.loadSavedVideoIdsSnapshot(userId) }
                        val savedVideos = async { repository.loadSavedVideosSnapshot(userId) }
                        val points = async { repository.loadPoints(userId) }
                        val pointTransactions = async { repository.loadPointTransactions(userId) }
                        AccountSnapshot(
                            notifications = notifications.await(),
                            notificationPreferences = notificationPreferences.await(),
                            conversations = conversations.await(),
                            subscription = subscription.await(),
                            isAdmin = isAdmin.await() == true,
                            effectiveTier = effectiveTier.await(),
                            profile = profile.await(),
                            favoriteIds = favoriteIds.await(),
                            likedVideoIds = likedVideoIds.await(),
                            savedVideoIds = savedVideoIds.await(),
                            savedVideos = savedVideos.await(),
                            points = points.await(),
                            pointTransactions = pointTransactions.await(),
                        )
                    }
                }
                _uiState.update { state ->
                    if (!videoInteractions.isCurrent(snapshot.session, state.user?.id)) {
                        state
                    } else {
                        val interactionsAreCurrent = videoInteractions.canApply(snapshot, state.user?.id)
                        state.copy(
                            likedVideoIds = if (interactionsAreCurrent) {
                                account.likedVideoIds ?: state.likedVideoIds
                            } else {
                                state.likedVideoIds
                            },
                            savedVideoIds = if (interactionsAreCurrent) {
                                account.savedVideoIds ?: state.savedVideoIds
                            } else {
                                state.savedVideoIds
                            },
                            savedVideos = if (interactionsAreCurrent) {
                                account.savedVideos ?: state.savedVideos
                            } else {
                                state.savedVideos
                            },
                            isSavedVideosLoading = false,
                            notifications = account.notifications,
                            notificationPreferences = account.notificationPreferences,
                            conversations = account.conversations,
                            subscription = account.subscription,
                            isAdmin = account.isAdmin,
                            effectiveTier = account.effectiveTier,
                            profile = account.profile,
                            favoriteIds = account.favoriteIds,
                            points = account.points,
                            pointTransactions = account.pointTransactions,
                        )
                    }
                }
                if (_uiState.value.user?.id == userId) accountRefreshPolicy.markSuccess()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                // Account extras load automatically at startup and on resume.
                // A denied optional read must not show a global retry snackbar.
                logPassiveRefreshFailure("account_snapshot", error)
            } finally {
                _uiState.update { state ->
                    if (state.user?.id == userId) state.copy(isSavedVideosLoading = false) else state
                }
            }
        }
    }

    private var activeDiditReviewId: String? = null

    private fun ensureAdultFeatures(action: String): Boolean {
        val state = _uiState.value
        if (!ensureSocialFeatures(action)) return false
        if (state.adultFeaturesAllowed || (!state.progressiveAgeEnabled && BuildConfig.INTERNAL_ADMIN_PREVIEW && state.isAdmin)) return true
        _uiState.update { it.copy(error = "Este recurso está disponível apenas para pessoas com 18 anos ou mais.") }
        return false
    }

    fun requestAdultFeature(action: String): Boolean = ensureAdultFeatures(action)

    fun submitAgeAppeal(explanation: String) {
        val userId = _uiState.value.user?.id ?: return
        viewModelScope.launch {
            repository.appealAgeDecision(explanation).onSuccess {
                if (_uiState.value.user?.id == userId) _uiState.update { it.copy(ageGateMessage = "Solicitação enviada. Nossa equipe analisará o caso.") }
            }.onFailure {
                if (_uiState.value.user?.id == userId) _uiState.update { it.copy(ageGateMessage = "Não foi possível enviar a solicitação. Tente novamente.") }
            }
        }
    }

    private fun ensureSocialFeatures(action: String): Boolean {
        val state = _uiState.value
        if (state.user == null || state.ageAccessCheckFailed) return false
        if (state.progressiveAgeEnabled && (!state.hasDeclaredBirthDate || state.ageAccessStatus == AgeAccessStatus.BANNED_UNDERAGE)) return false
        if (socialInteractionAllowed(state.ageAccessStatus.socialFeaturesAllowed, state.isAdmin && state.adminAccessOwner == state.user.id, BuildConfig.INTERNAL_ADMIN_PREVIEW)) return true
        val message = when (state.ageCheckState) {
            AgeCheckState.RESTRICTED_UNDER_13 ->
                "Esta conta está na faixa de idade abaixo de 13 anos e não pode usar os recursos sociais do AfiliShop."
            AgeCheckState.RESTRICTED_13_17,
            AgeCheckState.RESTRICTED_UNDER_18 ->
                "Os recursos sociais do AfiliShop estão disponíveis apenas para pessoas com 18 anos ou mais."
            AgeCheckState.NEEDS_BIRTH_DATE ->
                "Informe sua data de nascimento para $action."
            AgeCheckState.VERIFICATION_REQUIRED ->
                "Conclua a verificação de identidade da sua conta para $action."
            AgeCheckState.NEEDS_PLAY_VERIFICATION,
            AgeCheckState.CHECKING ->
                "Confirme sua idade para $action."
            AgeCheckState.VERIFIED_18_PLUS,
            AgeCheckState.NORMAL_ACCESS -> null
        }
        _uiState.update {
            it.copy(
                ageGateMessage = message,
                videoActionMessage = message,
                publishMessage = if (action == "publicar conteúdo") message else it.publishMessage,
            )
        }
        return false
    }

    // Query the publishing entitlement directly, not the default zero in the account snapshot.
    suspend fun confirmedPublishingTier(userId: String): Int? {
        if (_uiState.value.user?.id != userId) return null
        return try {
            val tier = withTimeoutOrNull(12_000L) { repository.confirmedTier(userId) }
            tier?.takeIf { _uiState.value.user?.id == userId }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { null }
    }

    fun requestAgeVerification(action: String = "usar este recurso"): Boolean =
        ensureSocialFeatures(action)

    fun refreshAgeAssurance() {
        val userId = _uiState.value.user?.id ?: return
        if (explicitAgeJob?.isActive == true) return
        if (ageRefreshOwner == userId && ageRefreshJob?.isActive == true) return
        ageRefreshJob?.cancel()
        ageRefreshOwner = userId
        ageRefreshJob = viewModelScope.launch {
            _uiState.update { if (it.user?.id == userId) it.copy(isAgeChecking = true) else it }
            try {
                val assurance = withTimeoutOrNull(12_000L) { repository.loadAgeAssurance(userId) }
                if (_uiState.value.user?.id != userId) return@launch
                val failed = assurance == null || assurance.loadError
                _uiState.update { current ->
                    if (current.user?.id != userId) current else if (failed) {
                        // Fail closed: a timeout cannot grant access or prompt for a new birth date.
                        current.copy(
                            ageAccessStatus = AgeAccessStatus.AGE_UNVERIFIED,
                            adultFeaturesAllowed = false,
                            ageReadAllowed = false,
                            ageCheckState = AgeCheckState.CHECKING,
                            isAgeChecking = false,
                            ageAccessCheckFailed = true,
                            ageGateMessage = "Não foi possível confirmar seu acesso. Verifique a conexão e tente novamente.",
                        )
                    } else {
                        val verified = requireNotNull(assurance)
                        current.copy(
                            ageAccessStatus = verified.accessStatus,
                            ageBand = verified.ageBand,
                            progressiveAgeEnabled = verified.progressiveEnabled,
                            adultFeaturesAllowed = verified.adultFeaturesAllowed,
                            ageReadAllowed = verified.readAllowed == true,
                            hasDeclaredBirthDate = !verified.declaredBirthDate.isNullOrBlank(),
                            ageCheckState = loadedAgeCheckState(verified),
                            ageAccessCheckFailed = false,
                            isAgeChecking = false,
                            ageGateMessage = if (verified.contractVersion == 1 && !verified.progressiveEnabled) {
                                "O fluxo de idade está aguardando ativação pelo administrador. Não é necessário enviar documento."
                            } else null,
                        )
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _uiState.update { current ->
                    if (current.user?.id != userId) current else current.copy(
                        ageAccessStatus = AgeAccessStatus.AGE_UNVERIFIED,
                        ageReadAllowed = false, adultFeaturesAllowed = false,
                        ageCheckState = AgeCheckState.CHECKING, isAgeChecking = false,
                        ageAccessCheckFailed = true,
                        ageGateMessage = "Não foi possível confirmar seu acesso. Tente novamente.",
                    )
                }
            }
        }
    }

    fun submitDeclaredBirthDate(
        birthDate: String,
        onResult: (Boolean) -> Unit = {},
    ) {
        val userId = _uiState.value.user?.id
        if (userId.isNullOrBlank()) {
            onResult(false)
            return
        }

        val parsed = runCatching { LocalDate.parse(birthDate.trim()) }.getOrNull()
        val today = LocalDate.now()
        if (
            parsed == null ||
            parsed.isAfter(today) ||
            parsed.isBefore(today.minusYears(125))
        ) {
            _uiState.update {
                it.copy(ageGateMessage = "Informe uma data de nascimento válida.")
            }
            onResult(false)
            return
        }

        ageRefreshJob?.cancel()
        explicitAgeJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAgeChecking = true,
                    ageCheckState = AgeCheckState.CHECKING,
                    ageGateMessage = null,
                )
            }
            repository.setDeclaredBirthDate(parsed.toString())
                .onSuccess { assurance ->
                    if (_uiState.value.user?.id != userId) return@onSuccess
                    _uiState.update {
                        it.copy(
                            isAgeChecking = false,
                            ageAccessStatus = assurance?.accessStatus ?: AgeAccessStatus.AGE_UNVERIFIED,
                            ageBand = assurance?.ageBand ?: AgeBand.UNKNOWN,
                            progressiveAgeEnabled = assurance?.progressiveEnabled == true,
                            adultFeaturesAllowed = assurance?.adultFeaturesAllowed == true,
                            ageReadAllowed = assurance?.readAllowed == true,
                            hasDeclaredBirthDate = !assurance?.declaredBirthDate.isNullOrBlank(),
                            ageCheckState = AgeCheckState.from(assurance),
                            ageGateMessage = when (AgeCheckState.from(assurance)) {
                                AgeCheckState.CHECKING -> if (assurance?.contractVersion == 1 && assurance.progressiveEnabled == false)
                                    "O fluxo de idade está aguardando ativação pelo administrador. Não é necessário enviar documento."
                                    else "Não foi possível confirmar o acesso. Tente novamente."
                                AgeCheckState.RESTRICTED_UNDER_13 ->
                                    "O Afilishop exige pelo menos 13 anos. Esta conta não pode usar o aplicativo. Se houver um erro, solicite uma revisão."
                                AgeCheckState.RESTRICTED_13_17,
                                AgeCheckState.RESTRICTED_UNDER_18 ->
                                    "Os recursos sociais estão disponíveis apenas para pessoas com 18 anos ou mais."
                                AgeCheckState.NEEDS_PLAY_VERIFICATION ->
                                    "Data registrada. Agora conclua a verificação segura de identidade."
                                else -> null
                            },
                        )
                    }
                    onResult(assurance != null)
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isAgeChecking = false,
                            ageCheckState = if (it.hasDeclaredBirthDate) it.ageCheckState else AgeCheckState.NEEDS_BIRTH_DATE,
                            ageGateMessage = if (
                                error.message?.contains("já foi confirmada", ignoreCase = true) == true ||
                                error.message?.contains("birth_date_locked", ignoreCase = true) == true
                            ) {
                                "A data de nascimento desta conta já foi confirmada e não pode ser alterada pelo aplicativo."
                            } else {
                                "Não foi possível salvar sua data de nascimento agora. Tente novamente."
                            },
                        )
                    }
                    onResult(false)
                }
        }
    }

    fun createDiditVerificationSession(
        onReady: (String) -> Unit = {},
    ) {
        val userId = _uiState.value.user?.id
        if (userId.isNullOrBlank()) {
            reportAgeVerificationError("Sua sessão expirou. Entre novamente.")
            return
        }
        // Only the server-authorized review screen can open the paid workflow.
        if (!_uiState.value.progressiveAgeEnabled ||
            _uiState.value.ageCheckState != AgeCheckState.VERIFICATION_REQUIRED) return

        ageRefreshJob?.cancel()
        explicitAgeJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAgeChecking = true,
                    ageCheckState = AgeCheckState.CHECKING,
                    ageGateMessage = "Preparando a verificação segura de identidade…",
                )
            }

            repository.createDiditVerificationSession()
                .onSuccess { response ->
                    // The account may have changed while the network request was in flight.
                    // Never open a Didit session created for a previous account.
                    if (_uiState.value.user?.id != userId) return@onSuccess

                    if (response.alreadyVerified || response.status == "verified_18_plus") {
                        val assurance = repository.loadAgeAssurance(userId)
                        _uiState.update {
                            it.copy(
                                isAgeChecking = false,
                                ageAccessStatus = assurance?.accessStatus
                                    ?: AgeAccessStatus.AGE_UNVERIFIED,
                                ageBand = assurance?.ageBand ?: it.ageBand,
                                progressiveAgeEnabled = assurance?.progressiveEnabled == true,
                                adultFeaturesAllowed = assurance?.adultFeaturesAllowed == true,
                                ageReadAllowed = assurance?.readAllowed == true,
                                hasDeclaredBirthDate =
                                    !assurance?.declaredBirthDate.isNullOrBlank() ||
                                        it.hasDeclaredBirthDate,
                                ageCheckState = if (assurance != null) {
                                    AgeCheckState.from(assurance)
                                } else {
                                    AgeCheckState.CHECKING
                                },
                                ageGateMessage = "Idade confirmada. Recursos sociais liberados.",
                            )
                        }
                        return@onSuccess
                    }

                    activeDiditReviewId = response.reviewId
                    val token = response.sessionToken
                    if (token.isNullOrBlank()) {
                        reportAgeVerificationError(
                            "Não foi possível iniciar a verificação de identidade agora.",
                        )
                        return@onSuccess
                    }

                    _uiState.update {
                        it.copy(
                            isAgeChecking = true,
                            ageCheckState = AgeCheckState.CHECKING,
                            ageGateMessage = "Abrindo a verificação segura…",
                        )
                    }
                    onReady(token)
                }
                .onFailure {
                    if (_uiState.value.user?.id != userId) return@onFailure
                    _uiState.update {
                        it.copy(
                            isAgeChecking = false,
                            ageCheckState = if (it.progressiveAgeEnabled && it.hasDeclaredBirthDate) {
                                AgeCheckState.VERIFICATION_REQUIRED
                            } else if (it.hasDeclaredBirthDate) {
                                AgeCheckState.NEEDS_PLAY_VERIFICATION
                            } else {
                                AgeCheckState.NEEDS_BIRTH_DATE
                            },
                            ageGateMessage =
                                "Não foi possível iniciar a verificação de identidade agora. Tente novamente.",
                        )
                    }
                }
        }
    }

    fun onDiditVerificationCompleted() {
        val userId = _uiState.value.user?.id ?: return

        ageRefreshJob?.cancel()
        explicitAgeJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAgeChecking = true,
                    ageCheckState = AgeCheckState.CHECKING,
                    ageGateMessage = "Confirmando o resultado da verificação…",
                )
            }

            var assurance: AgeAssuranceRow? = null
            for (attempt in 0 until 7) {
                assurance = repository.loadAgeAssurance(userId)
                val diditReachedBackend =
                    assurance?.verificationProvider?.startsWith("didit:", ignoreCase = true) == true
                val finalAccess =
                    assurance?.accessStatus == AgeAccessStatus.VERIFIED_18_PLUS ||
                        assurance?.accessStatus == AgeAccessStatus.RESTRICTED_UNDER_18

                if (_uiState.value.user?.id != userId) return@launch
                if (assurance?.progressiveEnabled == true) {
                    // An old didit: provider string cannot complete the current review.
                    if (assurance.reviewId != activeDiditReviewId || assurance.accessStatus.socialFeaturesAllowed || assurance.accessStatus == AgeAccessStatus.BANNED_UNDERAGE) break
                } else if (diditReachedBackend || finalAccess) break
                if (attempt < 6) delay(1_000L)
            }

            if (_uiState.value.user?.id != userId) return@launch
            val nextState = AgeCheckState.from(assurance)
            val nextMessage = when (nextState) {
                AgeCheckState.NORMAL_ACCESS,
                AgeCheckState.VERIFIED_18_PLUS ->
                    "Identidade e idade confirmadas. Recursos sociais liberados."
                AgeCheckState.RESTRICTED_UNDER_13 ->
                    "O Afilishop exige pelo menos 13 anos. Esta conta não pode usar o aplicativo. Se houver um erro, solicite uma revisão."
                AgeCheckState.RESTRICTED_13_17,
                AgeCheckState.RESTRICTED_UNDER_18 ->
                    "Os recursos sociais do AfiliShop estão disponíveis apenas para pessoas com 18 anos ou mais."
                AgeCheckState.VERIFICATION_REQUIRED ->
                    "A verificação de identidade está em análise ou precisa de revisão."
                AgeCheckState.NEEDS_BIRTH_DATE ->
                    "Informe sua data de nascimento para continuar."
                AgeCheckState.NEEDS_PLAY_VERIFICATION,
                AgeCheckState.CHECKING ->
                    "A verificação foi enviada. Aguarde a confirmação segura e tente novamente em instantes."
            }

            _uiState.update {
                it.copy(
                    isAgeChecking = false,
                    ageAccessStatus =
                        assurance?.accessStatus ?: AgeAccessStatus.AGE_UNVERIFIED,
                    ageBand = assurance?.ageBand ?: it.ageBand,
                    progressiveAgeEnabled = assurance?.progressiveEnabled == true,
                    adultFeaturesAllowed = assurance?.adultFeaturesAllowed == true,
                    ageReadAllowed = assurance?.readAllowed == true,
                    hasDeclaredBirthDate =
                        !assurance?.declaredBirthDate.isNullOrBlank() ||
                            it.hasDeclaredBirthDate,
                    ageCheckState = nextState,
                    ageGateMessage = nextMessage,
                )
            }
        }
    }

    fun onDiditVerificationCancelled() {
        if (_uiState.value.progressiveAgeEnabled) activeDiditReviewId?.let { review ->
            viewModelScope.launch { repository.cancelProgressiveAgeAttempt(review) }
        }
        _uiState.update {
            it.copy(
                isAgeChecking = false,
                ageCheckState = if (it.progressiveAgeEnabled && it.hasDeclaredBirthDate) {
                    AgeCheckState.VERIFICATION_REQUIRED
                } else if (it.hasDeclaredBirthDate) {
                    AgeCheckState.NEEDS_PLAY_VERIFICATION
                } else {
                    AgeCheckState.NEEDS_BIRTH_DATE
                },
                ageGateMessage =
                    "Verificação cancelada. Você pode tentar novamente quando quiser.",
            )
        }
    }

    fun submitPlayAgeSignal(
        signal: PlayAgeSignalSubmission,
        onResult: (Boolean) -> Unit = {},
    ) {
        val userId = _uiState.value.user?.id
        if (userId.isNullOrBlank()) {
            onResult(false)
            return
        }
        ageRefreshJob?.cancel()
        explicitAgeJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAgeChecking = true,
                    ageCheckState = AgeCheckState.CHECKING,
                    ageGateMessage = null,
                )
            }
            repository.submitPlayAgeSignal(signal)
                .onSuccess { response ->
                    val assurance = repository.loadAgeAssurance(userId)
                        ?: AgeAssuranceRow(
                            userId = userId,
                            declaredBirthDate = if (_uiState.value.hasDeclaredBirthDate) "set" else null,
                            status = response.status,
                            ageBandWire = response.ageBand,
                        )
                    val nextState = AgeCheckState.from(assurance)
                    _uiState.update {
                        it.copy(
                            isAgeChecking = false,
                            ageAccessStatus = assurance.accessStatus,
                            ageBand = assurance.ageBand,
                            progressiveAgeEnabled = assurance?.progressiveEnabled == true,
                            adultFeaturesAllowed = assurance?.adultFeaturesAllowed == true,
                            ageReadAllowed = assurance?.readAllowed == true,
                            hasDeclaredBirthDate = !assurance.declaredBirthDate.isNullOrBlank(),
                            ageCheckState = nextState,
                            ageGateMessage = when (nextState) {
                                AgeCheckState.NORMAL_ACCESS,
                AgeCheckState.VERIFIED_18_PLUS ->
                                    "Idade confirmada. Recursos sociais liberados."
                                AgeCheckState.RESTRICTED_UNDER_13 ->
                                    "O Afilishop exige pelo menos 13 anos. Esta conta não pode usar o aplicativo. Se houver um erro, solicite uma revisão."
                                AgeCheckState.RESTRICTED_13_17,
                                AgeCheckState.RESTRICTED_UNDER_18 ->
                                    "Os recursos sociais do AfiliShop estão disponíveis apenas para pessoas com 18 anos ou mais."
                                AgeCheckState.VERIFICATION_REQUIRED ->
                                    "Conclua a verificação de identidade da sua conta e tente novamente."
                                AgeCheckState.NEEDS_BIRTH_DATE ->
                                    "Informe sua data de nascimento para continuar."
                                AgeCheckState.NEEDS_PLAY_VERIFICATION ->
                                    response.message ?: "Conclua a verificação de identidade para continuar."
                                AgeCheckState.CHECKING -> null
                            },
                        )
                    }
                    onResult(response.ok && assurance.accessStatus == AgeAccessStatus.VERIFIED_18_PLUS)
                }
                .onFailure {
                    _uiState.update {
                        it.copy(
                            isAgeChecking = false,
                            ageCheckState = if (it.progressiveAgeEnabled && it.hasDeclaredBirthDate) {
                                AgeCheckState.VERIFICATION_REQUIRED
                            } else if (it.hasDeclaredBirthDate) {
                                AgeCheckState.NEEDS_PLAY_VERIFICATION
                            } else {
                                AgeCheckState.NEEDS_BIRTH_DATE
                            },
                            ageGateMessage = "Não foi possível concluir a verificação de identidade agora.",
                        )
                    }
                    onResult(false)
                }
        }
    }

    fun reportAgeVerificationError(message: String? = null) {
        _uiState.update {
            it.copy(
                isAgeChecking = false,
                ageGateMessage = message?.takeIf(String::isNotBlank)
                    ?: "Não foi possível concluir a verificação de identidade agora.",
            )
        }
    }

    fun clearAgeGateMessage() {
        _uiState.update { it.copy(ageGateMessage = null) }
    }

    private fun publishAdminAccess(userId: String, allowed: Boolean?) {
        _uiState.update { state ->
            if (state.user?.id != userId) state else state.copy(
                adminAccessOwner = userId,
                isAdmin = allowed == true,
                adminCheckFailed = allowed == null,
            )
        }
    }

    fun refreshNotifications() {
        val userId = _uiState.value.user?.id ?: return
        viewModelScope.launch {
            val notifications = try {
                repository.loadNotifications(userId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                return@launch
            }
            _uiState.update { if (it.user?.id == userId) it.copy(notifications = notifications) else it }
        }
    }

    fun updateNotificationPreferences(allowPromo: Boolean, allowPriceAlerts: Boolean) {
        val userId = _uiState.value.user?.id ?: return
        viewModelScope.launch {
            if (repository.updateNotificationPreferences(userId, allowPromo, allowPriceAlerts)) {
                _uiState.update {
                    it.copy(
                        notificationPreferences = NotificationPreferences(
                            allowPromo = allowPromo,
                            allowPriceAlerts = allowPriceAlerts,
                        ),
                    )
                }
            }
        }
    }

    fun registerPushToken(token: String) {
        val userId = _uiState.value.user?.id ?: return
        viewModelScope.launch { repository.registerPushToken(userId, token) }
    }

    fun markNotificationRead(id: String) {
        val userId = _uiState.value.user?.id ?: return
        val notification = _uiState.value.notifications.firstOrNull { it.id == id } ?: return
        if (notification.isRead) return
        val now = Instant.now().toString()
        _uiState.update { it.copy(notifications = it.notifications.map { item ->
            if (item.id == id) item.copy(readAt = now) else item
        }) }
        viewModelScope.launch {
            val ok = runCatching { repository.markNotificationRead(userId, notification) }.getOrDefault(false)
            if (!ok && _uiState.value.user?.id == userId) {
                _uiState.update { it.copy(notifications = it.notifications.map { item ->
                    if (item.id == id && item.readAt == now) notification else item
                }, error = "Não foi possível confirmar a leitura. Tente novamente.") }
            }
        }
    }

    fun markAllNotificationsRead() {
        val userId = _uiState.value.user?.id ?: return
        val notifications = _uiState.value.notifications
        viewModelScope.launch {
            if (repository.markAllNotificationsRead(userId, notifications)) {
                val now = Instant.now().toString()
                _uiState.update { state ->
                    state.copy(notifications = state.notifications.map { it.copy(readAt = it.readAt ?: now) })
                }
            }
        }
    }

    fun deleteNotification(id: String) {
        val userId = _uiState.value.user?.id ?: return
        val notification = _uiState.value.notifications.firstOrNull { it.id == id } ?: return
        viewModelScope.launch {
            if (repository.deleteNotification(userId, notification)) {
                _uiState.update { state ->
                    state.copy(notifications = state.notifications.filterNot { it.id == id })
                }
            }
        }
    }

    fun clearNotifications(onResult: (Boolean) -> Unit = {}) {
        val userId = _uiState.value.user?.id ?: return
        val snapshot = _uiState.value.notifications
        val removable = snapshot.filterNot { it.isSystemProtected }

        if (removable.isEmpty()) {
            onResult(true)
            return
        }

        _uiState.update { state ->
            state.copy(
                notifications = state.notifications.filter { it.isSystemProtected },
            )
        }

        viewModelScope.launch {
            val cleared = runCatching {
                repository.clearNotifications(userId, snapshot)
            }.getOrDefault(false)

            if (_uiState.value.user?.id != userId) return@launch

            if (!cleared) {
                val refreshed = runCatching {
                    repository.loadNotifications(userId)
                }.getOrElse { snapshot }
                _uiState.update { state ->
                    state.copy(notifications = refreshed)
                }
            }

            onResult(cleared)
        }
    }

    fun loadConversation(conversationId: String) {
        viewModelScope.launch { _uiState.update { it.copy(messages = repository.listMessages(conversationId)) } }
    }

    fun sendMessage(conversationId: String, content: String) {
        if (!ensureSocialFeatures("enviar mensagens")) return
        val userId = _uiState.value.user?.id ?: return
        viewModelScope.launch {
            try {
                if (repository.sendMessage(conversationId, userId, content)) loadConversation(conversationId)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) {
                if (_uiState.value.user?.id == userId) _uiState.update { it.copy(error = backendFailureMessage(failure, "mensagem")) }
            }
        }
    }

    fun loadPlans() {
        viewModelScope.launch {
            val (plans, features) = coroutineScope {
                val plansRequest = async { repository.loadPlans() }
                val featuresRequest = async { repository.loadPlanFeatures() }
                plansRequest.await() to featuresRequest.await()
            }
            _uiState.update { it.copy(plans = plans, planFeatures = features) }
        }
    }

    fun activatePlayBilling(sku: String, purchaseToken: String, acknowledge: () -> Unit) {
        if (!ensureAdultFeatures("ativar recursos de monetização")) return
        viewModelScope.launch {
            _uiState.update { it.copy(billingMessage = "Validando sua compra com segurança…") }
            repository.activatePlayBilling(sku, purchaseToken).onSuccess {
                _uiState.update { it.copy(billingMessage = "Plano ativado com sucesso.") }
                loadAccountData(force = true)
                acknowledge()
            }.onFailure { _ -> _uiState.update { it.copy(billingMessage = "Não foi possível ativar o plano agora. Tente novamente.") } }
        }
    }

    fun loadCommercialAccount() {
        val userId = _uiState.value.user?.id ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isCommercialAccountLoading = true) }
            val (account, documents) = coroutineScope {
                val accountRequest = async { repository.loadCommercialAccount(userId) }
                val documentsRequest = async { repository.loadCommercialDocuments(userId) }
                accountRequest.await() to documentsRequest.await()
            }
            _uiState.update {
                it.copy(
                    commercialAccount = account,
                    commercialDocuments = documents,
                    isCommercialAccountLoading = false,
                )
            }
        }
    }

    fun uploadCommercialDocument(
        kind: String,
        uri: Uri,
        fileName: String,
        contentType: String,
        sizeBytes: Long,
    ) {
        if (!ensureAdultFeatures("usar recursos de conta comercial")) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isCommercialDocumentUploading = true,
                    commercialAccountMessage = "Enviando documento…",
                )
            }
            repository.uploadCommercialDocument(
                kind = kind,
                contentUri = uri,
                fileName = fileName,
                contentType = contentType,
                sizeBytes = sizeBytes,
            ).onSuccess {
                val userId = _uiState.value.user?.id
                val documents = userId?.let { repository.loadCommercialDocuments(it) }.orEmpty()
                _uiState.update {
                    it.copy(
                        commercialDocuments = documents,
                        isCommercialDocumentUploading = false,
                        commercialAccountMessage = "Documento enviado com segurança.",
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isCommercialDocumentUploading = false,
                        commercialAccountMessage = "Não foi possível enviar o documento agora. Tente novamente.",
                    )
                }
            }
        }
    }

    fun openCommercialDocument(document: CommercialAccountDocument) {
        viewModelScope.launch {
            _uiState.update { it.copy(commercialAccountMessage = "Abrindo documento…") }
            val signedUrl = repository.createCommercialDocumentSignedUrl(document.storagePath)
            _uiState.update {
                it.copy(
                    commercialDocumentOpenUrl = signedUrl,
                    commercialDocumentOpenContentType = if (signedUrl == null) null else document.contentType,
                    commercialAccountMessage = if (signedUrl == null) {
                        "Não foi possível abrir este documento."
                    } else {
                        null
                    },
                )
            }
        }
    }

    fun clearCommercialDocumentOpenRequest() {
        _uiState.update {
            it.copy(
                commercialDocumentOpenUrl = null,
                commercialDocumentOpenContentType = null,
            )
        }
    }

    fun submitCommercialAccount(
        accountType: String,
        companyName: String,
        cnpj: String?,
        website: String?,
        segment: String,
    ) {
        if (!ensureAdultFeatures("solicitar uma conta comercial")) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isCommercialAccountLoading = true,
                    commercialAccountMessage = "Enviando solicitação para análise…",
                )
            }
            repository.submitCommercialAccount(
                accountType = accountType,
                companyName = companyName,
                cnpj = cnpj,
                website = website,
                segment = segment,
            ).onSuccess { account ->
                val documents = repository.loadCommercialDocuments(account.userId)
                _uiState.update {
                    it.copy(
                        commercialAccount = account,
                        commercialDocuments = documents,
                        isCommercialAccountLoading = false,
                        commercialAccountMessage = "Solicitação enviada para o painel administrativo.",
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isCommercialAccountLoading = false,
                        commercialAccountMessage = "Não foi possível enviar a solicitação agora. Tente novamente.",
                    )
                }
            }
        }
    }

    fun activateCommercialPlayBilling(
        sku: String,
        purchaseToken: String,
        acknowledge: () -> Unit,
    ) {
        if (!ensureAdultFeatures("ativar recursos comerciais")) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isCommercialAccountLoading = true,
                    commercialAccountMessage = "Validando assinatura comercial com o Google Play…",
                )
            }
            repository.activateCommercialPlayBilling(sku, purchaseToken).onSuccess {
                acknowledge()
                val userId = _uiState.value.user?.id
                val account = userId?.let { repository.loadCommercialAccount(it) }
                _uiState.update {
                    it.copy(
                        commercialAccount = account ?: it.commercialAccount,
                        isCommercialAccountLoading = false,
                        commercialAccountMessage = "Conta comercial ativada com sucesso.",
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isCommercialAccountLoading = false,
                        commercialAccountMessage = "Não foi possível ativar a assinatura comercial agora. Tente novamente.",
                    )
                }
            }
        }
    }

    fun adminReviewCommercialAccount(
        userId: String,
        approve: Boolean,
        reviewNote: String? = null,
    ) {
        if (!_uiState.value.isAdmin || userId.isBlank()) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    commercialAccountMessage = if (approve) {
                        "Aprovando conta comercial…"
                    } else {
                        "Rejeitando solicitação…"
                    },
                )
            }
            repository.adminAction(
                AdminActionRequest(
                    action = if (approve) "approve_commercial_account" else "reject_commercial_account",
                    userId = userId,
                    reviewNote = reviewNote,
                ),
            ).onSuccess {
                _uiState.update {
                    it.copy(
                        commercialAccountMessage = if (approve) {
                            "Conta aprovada. O usuário agora deve concluir o pagamento pela Google Play."
                        } else {
                            "Solicitação rejeitada."
                        },
                    )
                }
                loadAdminData()
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        commercialAccountMessage = "Não foi possível revisar a solicitação agora. Tente novamente.",
                    )
                }
            }
        }
    }

    fun publishVideo(description: String, product: Product? = null, categoryId: String? = null, madeForKids: Boolean? = null): Boolean {
        if (!ensureSocialFeatures("publicar conteúdo")) return false
        val userId = _uiState.value.user?.id ?: return false
        val resolvedCategoryId = resolvePublicationCategory(
            description, _uiState.value.home.categories, product?.categoryId, categoryId, product != null,
        )
        if (product != null && resolvedCategoryId.isNullOrBlank()) {
            _uiState.update { it.copy(publishMessage = "Escolha uma categoria para o produto.") }
            return false
        }
        if (madeForKids == null) {
            _uiState.update { it.copy(publishMessage = "Informe se o conteúdo foi feito para crianças.") }
            return false
        }
        val videoUrl = _uiState.value.uploadedVideoUrl ?: return false
        val thumbnailUrl = _uiState.value.uploadedImageUrl
        val photoAlbum = PhotoAlbum.fromVideoUrl(videoUrl)
        if (photoAlbum == null && description.isBlank()) {
            _uiState.update { it.copy(publishMessage = "Escreva uma descrição para o vídeo antes de publicar.") }
            return false
        }
        val moderationDraft = activeModerationDraft
        val thematicIndex = pendingVideoIndex?.takeIf { it.owner == userId && it.url == videoUrl }
        viewModelScope.launch {
            val request = SocialVideoInsert(
                userId = userId,
                videoUrl = videoUrl,
                description = description.trim().ifBlank { null },
                categoryId = resolvedCategoryId,
                madeForKids = madeForKids,
                productId = product?.id,
                productExternalUrl = product?.affiliateUrl,
                productTitle = product?.title,
                productPrice = product?.price,
                productImage = product?.imageUrl,
                thumbnailUrl = thumbnailUrl,
            )
            if (moderationDraft != null) {
                submittedMediaDrafts += moderationDraft.id
                try {
                    val receipt = repository.submitModeratedMedia(moderationDraft, request)
                    _uiState.update { it.copy(mediaPublication = receipt, publishMessage = receipt.message) }
                    observeMediaPublication(receipt.id)
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) {
                    _uiState.update { it.copy(publishMessage = "Não foi possível criar a publicação.") }
                }
                return@launch
            }
            val ok = if (photoAlbum == null) repository.publishVideo(request,
                thematicIndex?.publicationId, thematicIndex?.receipt) else {
                attemptedPhotoPublications += photoAlbum.storageDirectory
                repository.publishPhotoAlbum(request)
            }
            _uiState.update {
                it.copy(
                    publishMessage = if (ok.getOrDefault(false)) "Publicação criada." else "Não foi possível criar a publicação.",
                    uploadedVideoUrl = if (ok.getOrDefault(false)) null else it.uploadedVideoUrl,
                    uploadedVideoPath = if (ok.getOrDefault(false)) null else it.uploadedVideoPath,
                    uploadedImageUrl = if (ok.getOrDefault(false)) null else it.uploadedImageUrl,
                    uploadedImagePath = if (ok.getOrDefault(false)) null else it.uploadedImagePath,
                    uploadUrl = if (ok.getOrDefault(false)) null else it.uploadUrl,
                )
            }
            if (ok.getOrDefault(false)) {
                if (pendingVideoIndex == thematicIndex) pendingVideoIndex = null
                if (photoAlbum == null && thematicIndex != null) {
                    launch {
                        repository.indexPublishedVideo(userId, thematicIndex.publicationId, thematicIndex.receipt)
                    }
                }
                refresh(showLoading = false, forceRefresh = true)
                loadSocialProfile(userId)
            }
        }
        return true
    }

    fun resumeMediaPublication() {
        if (mediaStatusJob?.isActive == true || activeModerationDraft != null || _uiState.value.isUploading) return
        repository.lastModeratedPublicationId()?.let(::observeMediaPublication)
    }

    private fun observeMediaPublication(id: String) {
        mediaStatusJob?.cancel()
        val owner = _uiState.value.user?.id ?: return
        val currentDraft = activeModerationDraft?.id == id
        mediaStatusJob = viewModelScope.launch {
            repeat(24) {
                if (_uiState.value.user?.id != owner) return@launch
                val receipt = try { repository.mediaPublicationStatus(id) }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { delay(2_500); return@repeat }
                val message = if (!currentDraft && receipt.status == "approved")
                    "Sua publicação anterior foi aprovada." else receipt.message
                _uiState.update { it.copy(mediaPublication = receipt, publishMessage = message) }
                if (receipt.status != "pending") {
                    if (receipt.status == "approved") {
                        if (currentDraft) {
                            activeModerationDraft = null
                            _uiState.update { it.copy(uploadedVideoUrl = null, uploadedVideoPath = null,
                                uploadedImageUrl = null, uploadedImagePath = null, uploadUrl = null) }
                        }
                        refresh(showLoading = false, forceRefresh = true)
                        loadSocialProfile(owner)
                    }
                    return@launch
                }
                delay(2_500)
            }
        }
    }

    private fun deleteTransientPublishFile(uri: Uri) {
        if (uri.scheme != "file") return
        val file = uri.path?.let(::File) ?: return
        if (file.name.startsWith("afilishop_publish_") &&
            file.extension.equals("mp4", ignoreCase = true)
        ) {
            runCatching { file.delete() }
        }
    }

    fun uploadMedia(bucket: String, path: String, uri: Uri, contentType: String, mediaType: String, moderationText: String = "") {
        val thematicVideo = mediaType == "video" && bucket == "videos"
        if (thematicVideo && moderationText.isBlank()) {
            _uiState.update { it.copy(isUploading = false, publishMessage = "Escreva uma descrição para o vídeo antes de publicar.") }
            return
        }
        mediaUploadJob?.cancel()
        activeUploadTarget = bucket to path
        if (thematicVideo) pendingVideoIndex = null
        val uploadOwner = _uiState.value.user?.id
        val publicationId = if (thematicVideo) UUID.randomUUID().toString() else null
        mediaUploadJob = viewModelScope.launch {
            val thisJob = coroutineContext[Job]
            _uiState.update {
                it.copy(
                    isUploading = true,
                    uploadProgress = 0,
                    uploadUrl = null,
                    publishMessage = null,
                )
            }
            try {
                mediaStatusJob?.cancel()
                var indexReceipt: String? = null
                if (thematicVideo && !mayUploadVideo(uri, moderationText, publicationId) { indexReceipt = it }) return@launch
                ensureActive()
                if (_uiState.value.user?.id != uploadOwner) return@launch
                activeModerationDraft = if (mediaType == "video" && bucket == "videos") repository.beginModeratedMedia(0) else null
                val draft = activeModerationDraft
                val uploadBucket = if (draft != null) "r2-private-staging" else bucket
                val uploadPath = draft?.let { "${it.directory}/video.mp4" } ?: path
                activeUploadTarget = uploadBucket to uploadPath
                _uiState.update { it.copy(mediaPublication = null) }
                val uploaded = if (draft != null) {
                    if (repository.uploadModeratedR2Asset(draft, uploadPath, uri, contentType) { progress ->
                            if (mediaUploadJob === thisJob) _uiState.update { it.copy(uploadProgress = progress.coerceIn(0, 100)) }
                        }) draft.videoUrl else null
                } else repository.uploadObject(uploadBucket, uploadPath, uri, contentType) { progress ->
                    if (mediaUploadJob === thisJob) {
                        _uiState.update { state ->
                            state.copy(uploadProgress = progress.coerceIn(0, 100))
                        }
                    }
                }
                val url = if (uploaded != null) draft?.videoUrl ?: uploaded else null
                if (mediaUploadJob === thisJob) {
                    if (thematicVideo && draft == null && url != null && uploadOwner != null &&
                        publicationId != null && _uiState.value.user?.id == uploadOwner) {
                        indexReceipt?.let { pendingVideoIndex = PendingVideoIndex(uploadOwner, url, publicationId, it) }
                    }
                    _uiState.update {
                        it.copy(
                            isUploading = false,
                            uploadProgress = if (url != null) 100 else 0,
                            uploadUrl = url,
                            uploadedVideoUrl = if (mediaType == "video" && url != null) url else it.uploadedVideoUrl,
                            uploadedVideoPath = if (mediaType == "video" && url != null) uploadPath else it.uploadedVideoPath,
                            uploadedImageUrl = if (mediaType == "image" && url != null) url else it.uploadedImageUrl,
                            uploadedImagePath = if (mediaType == "image" && url != null) path else it.uploadedImagePath,
                            publishMessage = if (url == null) "Não foi possível enviar esta mídia." else null,
                        )
                    }
                }
            } catch (cancelled: CancellationException) {
                repository.cancelVideoUploadNotification()
                if (mediaUploadJob === thisJob) {
                    _uiState.update {
                        it.copy(
                            isUploading = false,
                            uploadProgress = 0,
                            uploadUrl = null,
                            publishMessage = "Envio cancelado.",
                        )
                    }
                }
                throw cancelled
            } catch (_: Exception) {
                if (mediaUploadJob === thisJob) {
                    _uiState.update {
                        it.copy(
                            isUploading = false,
                            uploadProgress = 0,
                            uploadUrl = null,
                            publishMessage = "Não foi possível enviar esta mídia.",
                        )
                    }
                }
            } finally {
                deleteTransientPublishFile(uri)
                if (mediaUploadJob === thisJob) {
                    activeUploadTarget = null
                    mediaUploadJob = null
                }
            }
        }
    }

    // Never confuse private R2 drafts with files in the existing public Storage.
    private fun draftWasLegacy(bucket: String): Boolean = bucket != "r2-private-staging"

    suspend fun observeDeletedVideos() {
        repository.observeDeletedVideos().collect { id ->
            _uiState.update { state -> state.copy(
                videos = state.videos.filterNot { it.id == id },
                savedVideos = state.savedVideos.filterNot { it.id == id },
                profileVideos = state.profileVideos.filterNot { it.id == id },
            ) }
        }
    }

    private suspend fun mayUploadVideo(
        uri: Uri, description: String, publicationId: String? = null,
        onReceipt: (String) -> Unit = {},
    ): Boolean {
        val tier = try {
            repository.confirmedTier(_uiState.value.user?.id.orEmpty())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            _uiState.update { it.copy(isUploading = false, publishMessage = "Não foi possível confirmar seu plano agora. Tente novamente.") }
            return false
        }
        val message = if (tier < 2) {
            "Postar vídeos é exclusivo para assinantes VIP."
        } else {
            val verdict = repository.checkVideoBeforePublish(description, null, null, uri, publicationId)
            if (verdict.allowed) {
                verdict.indexReceipt?.let(onReceipt)
                return true
            }
            verdict.reason.ifBlank { "Este vídeo viola as diretrizes da comunidade." }
        }
        _uiState.update { it.copy(isUploading = false, publishMessage = message) }
        return false
    }

    fun uploadPhotoAlbum(frames: List<Uri>, fallbackVideo: Uri, moderationText: String = "") {
        val userId = _uiState.value.user?.id ?: return
        require(frames.size in 1..PhotoAlbum.MAX_PHOTOS)
        val orderedFrames = frames.toList()
        pendingVideoIndex = null
        mediaUploadJob?.cancel()
        activeUploadTarget = null
        mediaUploadJob = viewModelScope.launch {
            var uploadBucket = "videos"
            val attemptedPaths = mutableListOf<String>()
            var completed = false
            val thisJob = coroutineContext[Job]
            _uiState.update { it.copy(isUploading = true, uploadUrl = null, publishMessage = null) }
            try {
                mediaStatusJob?.cancel()
                if (!mayUploadVideo(fallbackVideo, moderationText)) return@launch
                activeModerationDraft = repository.beginModeratedMedia(orderedFrames.size)
                val draft = activeModerationDraft
                uploadBucket = if (draft != null) "r2-private-staging" else "videos"
                val directory = draft?.directory ?: PhotoAlbum.storageDirectory(userId, orderedFrames.size)
                val imagePaths = PhotoAlbum.imagePaths(directory, orderedFrames.size)
                _uiState.update { it.copy(mediaPublication = null) }
                val images = orderedFrames.mapIndexed { index, uri ->
                    ensureActive()
                    check(_uiState.value.user?.id == userId) { "Entre novamente para publicar." }
                    val path = imagePaths[index]
                    attemptedPaths += path
                    _uiState.update { it.copy(publishMessage = "Enviando foto ${index + 1} de ${orderedFrames.size}…") }
                    if (draft != null) {
                        check(repository.uploadModeratedR2Asset(draft, path, uri, "image/jpeg")) { "Não foi possível enviar uma das fotos." }
                        draft.thumbnailUrl ?: error("Capa não autorizada")
                    } else {
                        repository.uploadObject(uploadBucket, path, uri, "image/jpeg") ?: error("Não foi possível enviar uma das fotos.")
                    }
                }
                ensureActive()
                val path = "$directory/video.mp4"
                attemptedPaths += path
                _uiState.update { it.copy(publishMessage = "Finalizando envio das fotos…") }
                val uploaded = if (draft != null) {
                    check(repository.uploadModeratedR2Asset(draft, path, fallbackVideo, "video/mp4")) {
                        "Não foi possível concluir o envio."
                    }
                    draft.videoUrl
                } else repository.uploadObject(uploadBucket, path, fallbackVideo, "video/mp4")
                    ?: error("Não foi possível concluir o envio.")
                val videoUrl = draft?.videoUrl ?: uploaded
                ensureActive()
                check(_uiState.value.user?.id == userId) { "Entre novamente para publicar." }
                completed = true
                _uiState.update {
                    it.copy(isUploading = false, uploadUrl = videoUrl, uploadedVideoUrl = videoUrl,
                        uploadedVideoPath = path, uploadedImageUrl = draft?.thumbnailUrl ?: images.first(),
                        uploadedImagePath = "$directory/1.jpg", publishMessage = null)
                }
            } catch (cancelled: CancellationException) {
                if (mediaUploadJob === thisJob) _uiState.update { it.copy(isUploading = false, publishMessage = "Envio cancelado.") }
                throw cancelled
            } catch (_: Exception) {
                _uiState.update { it.copy(isUploading = false, publishMessage = "Não foi possível enviar as fotos. Tente novamente.") }
            } finally {
                if (!completed && draftWasLegacy(uploadBucket)) withContext(NonCancellable) {
                    withTimeoutOrNull(12_000L) { attemptedPaths.forEach { repository.deleteStorageObject(uploadBucket, it) } }
                }
                deleteTransientPublishFile(fallbackVideo)
                if (mediaUploadJob === thisJob) mediaUploadJob = null
            }
        }
    }

    fun cancelMediaUpload() {
        val target = activeUploadTarget
        mediaUploadJob?.cancel()
        mediaUploadJob = null
        activeUploadTarget = null
        repository.cancelVideoUploadNotification()
        _uiState.update {
            it.copy(
                isUploading = false,
                uploadProgress = 0,
                uploadUrl = null,
                publishMessage = "Envio cancelado.",
            )
        }
        target?.let { (bucket, path) ->
            if (draftWasLegacy(bucket)) viewModelScope.launch { repository.deleteStorageObject(bucket, path) }
        }
    }

    fun removeDraftVideo() {
        pendingVideoIndex = null
        mediaStatusJob?.cancel()
        activeModerationDraft?.let { draft ->
            activeModerationDraft = null
            _uiState.update { it.copy(uploadedVideoUrl = null, uploadedVideoPath = null, uploadUrl = null,
                uploadedImageUrl = null, uploadedImagePath = null, mediaPublication = null, publishMessage = "Vídeo removido da publicação.") }
            // Unsubmitted private R2 objects are purged by the server after 24 hours.
            // Do not call the Lovable Storage delete API for an R2 draft.
            return
        }
        val path = _uiState.value.uploadedVideoPath
        val album = _uiState.value.uploadedVideoUrl?.let { PhotoAlbum.fromVideoUrl(it) }
        _uiState.update {
            it.copy(
                uploadedVideoUrl = null,
                uploadedVideoPath = null,
                uploadUrl = null,
                publishMessage = "Vídeo removido da publicação.",
            )
        }
        path?.let {
            viewModelScope.launch {
                // A lost response may hide a successful insert. Keep that bundle
                // for an idempotent retry instead of deleting a published photo.
                if (album != null && album.storageDirectory in attemptedPhotoPublications) return@launch
                repository.deleteStorageObject("videos", it)
                if (album != null) (1..album.count).forEach { page ->
                    repository.deleteStorageObject("videos", "${it.substringBeforeLast('/')}/$page.jpg")
                }
            }
        }
    }

    fun removeDraftCover() {
        val path = _uiState.value.uploadedImagePath
        _uiState.update {
            it.copy(
                uploadedImageUrl = null,
                uploadedImagePath = null,
                publishMessage = "Capa removida.",
            )
        }
        path?.let {
            if (it.substringBeforeLast('/') !in attemptedPhotoPublications) {
                viewModelScope.launch { repository.deleteStorageObject("videos", it) }
            }
        }
    }

    fun signOut() {
        releaseParked()
        returnClip = null
        pendingVideoIndex = null
        engagementWorker?.cancel()
        pendingEngagement.clear()
        ageRefreshJob?.cancel()
        explicitAgeJob?.cancel()
        accountLoadJob?.cancel()
        ageRefreshOwner = null
        socialProfileLoadJob?.cancel()
        socialProfileLoadJob = null
        videoInteractions.reset()
        passiveVideoCountRequests.clear()
        viewModelScope.launch {
            liveController.close()
            liveController.reset()
            repository.signOut()
            _uiState.update {
                it.copy(
                    user = null,
                    ageAccessCheckFailed = false,
                    ageAccessStatus = AgeAccessStatus.AGE_UNVERIFIED,
                    ageBand = AgeBand.UNKNOWN,
                    progressiveAgeEnabled = false,
                    adultFeaturesAllowed = false,
                    ageReadAllowed = false,
                    ageCheckState = AgeCheckState.CHECKING,
                    hasDeclaredBirthDate = false,
                    isAgeChecking = false,
                    ageGateMessage = null,
                    profile = null,
                    socialProfile = null,
                    profileVideos = emptyList(),
                    profileProducts = emptyList(),
                    creatorQualityAnalytics = emptyList(),
                    creatorBusinessAnalytics = null,
                    isCreatorBusinessAnalyticsLoading = false,
                    creatorAudienceAnalytics = null,
                    isCreatorAudienceAnalyticsLoading = false,
                    isCreatorQualityAnalyticsLoading = false,
                    publicProfileId = null,
                    isFollowingPublicProfile = false,
                    favoriteIds = emptySet(),
                    likedVideoIds = emptySet(),
                    savedVideoIds = emptySet(),
                    savedVideos = emptyList(),
                    savedVideosError = null,
                    isSavedVideosLoading = false,
                    pendingVideoLikeIds = emptySet(),
                    pendingVideoSaveIds = emptySet(),
                    videoCountOverrides = emptyMap(),
                    videoRepostCounts = emptyMap(),
                    videoActionMessage = null,
                    points = null,
                    pointTransactions = emptyList(),
                    authMessage = null,
                    accountMessage = null,
                    publishMessage = null,
                    billingMessage = null,
                    adminData = null,
                    adminBannerMediaUrl = null,
                    adminBannerMediaType = "image",
                    isAdminBannerUploading = false,
                    isAdminBannerSaving = false,
                    adminBannerMessage = null,
                    adminAccessOwner = null,
                    adminCheckFailed = false,
                    isAdmin = false,
                    effectiveTier = 0,
                    notifications = emptyList(),
                    conversations = emptyList(),
                    messages = emptyList(),
                    subscription = null,
                    plans = emptyList(),
                    planFeatures = emptyList(),
                    uploadedVideoUrl = null,
                    uploadedVideoPath = null,
                    uploadedImageUrl = null,
                    uploadedImagePath = null,
                    uploadUrl = null,
                )
            }
        }
    }

    fun clearMessage() { _uiState.update { it.copy(authMessage = null, error = null) } }

    fun clearModerationMessage() {
        _uiState.update { it.copy(moderationMessage = null) }
    }

    fun clearVideoActionMessage() {
        _uiState.update { it.copy(videoActionMessage = null) }
    }

    override fun onCleared() {
        disposed = true
        releaseParked()
        repository.close()
        super.onCleared()
    }
}

private data class AccountSnapshot(
    val notifications: List<NotificationItem>,
    val notificationPreferences: NotificationPreferences,
    val conversations: List<Conversation>,
    val subscription: UserSubscription?,
    val isAdmin: Boolean,
    val effectiveTier: Int,
    val profile: Profile?,
    val favoriteIds: Set<String>,
    val likedVideoIds: Set<String>?,
    val savedVideoIds: Set<String>?,
    val savedVideos: List<SocialVideo>?,
    val points: PointBalance?,
    val pointTransactions: List<PointTransaction>,
)

internal fun AfiliShopUiState.withAdjustedVideoCounts(
    videoId: String,
    likesDelta: Int = 0,
    commentsDelta: Int = 0,
    savesDelta: Int = 0,
    sharesDelta: Int = 0,
    displayedVideo: SocialVideo? = null,
): AfiliShopUiState {
    val sourceVideo = displayedVideo?.takeIf { it.id == videoId }
        ?: savedVideos.firstOrNull { it.id == videoId }
        ?: videos.firstOrNull { it.id == videoId }
        ?: profileVideos.firstOrNull { it.id == videoId }
    val current = videoCountOverrides[videoId] ?: VideoCountsRow(
        id = videoId,
        likesCount = sourceVideo?.likesCount ?: 0,
        commentsCount = sourceVideo?.commentsCount ?: 0,
        savesCount = sourceVideo?.savesCount ?: 0,
        sharesCount = sourceVideo?.sharesCount ?: 0,
        viewsCount = sourceVideo?.viewsCount ?: 0,
    )
    return withVideoCounts(
        VideoCountsRow(
            id = videoId,
            likesCount = ((current.likesCount ?: 0) + likesDelta).coerceAtLeast(0),
            commentsCount = ((current.commentsCount ?: 0) + commentsDelta).coerceAtLeast(0),
            savesCount = ((current.savesCount ?: 0) + savesDelta).coerceAtLeast(0),
            sharesCount = ((current.sharesCount ?: 0) + sharesDelta).coerceAtLeast(0),
            viewsCount = current.viewsCount,
        ),
    )
}

internal fun AfiliShopUiState.withVideoCounts(counts: VideoCountsRow): AfiliShopUiState {
    // A view receipt contains only views_count. Keep the known like/save counts
    // for a video loaded by the feed repository outside these three lists.
    val previous = videoCountOverrides[counts.id]
    val merged = counts.copy(
        likesCount = counts.likesCount ?: previous?.likesCount,
        commentsCount = counts.commentsCount ?: previous?.commentsCount,
        savesCount = counts.savesCount ?: previous?.savesCount,
        sharesCount = counts.sharesCount ?: previous?.sharesCount,
        viewsCount = counts.viewsCount ?: previous?.viewsCount,
    )
    fun apply(video: SocialVideo): SocialVideo = if (video.id == counts.id) {
        video.copy(
            likesCount = merged.likesCount ?: video.likesCount,
            commentsCount = merged.commentsCount ?: video.commentsCount,
            savesCount = merged.savesCount ?: video.savesCount,
            sharesCount = merged.sharesCount ?: video.sharesCount,
            viewsCount = merged.viewsCount ?: video.viewsCount,
        )
    } else {
        video
    }
    return copy(
        videos = videos.map(::apply),
        profileVideos = profileVideos.map(::apply),
        savedVideos = savedVideos.map(::apply),
        videoCountOverrides = videoCountOverrides + (counts.id to merged),
    )
}

internal fun AfiliShopUiState.withSavedVideoMembership(
    videoId: String,
    saved: Boolean,
    retainedVideo: SocialVideo? = null,
): AfiliShopUiState {
    if (!saved) return copy(savedVideos = savedVideos.filterNot { it.id == videoId })
    if (savedVideos.any { it.id == videoId }) return this
    val video = retainedVideo?.takeIf { it.id == videoId }
        ?: videos.firstOrNull { it.id == videoId }
        ?: profileVideos.firstOrNull { it.id == videoId }
        ?: return this
    val updated = copy(savedVideos = listOf(video) + savedVideos)
    return videoCountOverrides[videoId]?.let(updated::withVideoCounts) ?: updated
}
