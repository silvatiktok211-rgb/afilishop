package com.afilishop.app.ui

import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.afilishop.app.data.AfiliShopRepository
import com.afilishop.app.data.RefreshPolicy
import com.afilishop.app.data.CommunityConversation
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
import com.afilishop.app.model.LiveActionResponse
import com.afilishop.app.model.LiveGift
import com.afilishop.app.model.LiveRoom
import com.afilishop.app.model.NotificationItem
import com.afilishop.app.model.UserSubscription
import com.afilishop.app.model.HomePayload
import com.afilishop.app.model.Product
import com.afilishop.app.model.SocialVideo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import java.time.Instant
import java.util.UUID

data class AfiliShopUiState(
    val isLoading: Boolean = true,
    val isSearching: Boolean = false,
    val isSyncing: Boolean = false,
    val lastSyncedAt: String? = null,
    val home: HomePayload = HomePayload(),
    val videos: List<SocialVideo> = emptyList(),
    val selectedProduct: Product? = null,
    val query: String = "",
    val user: AuthUser? = null,
    val profile: Profile? = null,
    val socialProfile: Profile? = null,
    val profileVideos: List<SocialVideo> = emptyList(),
    val profileProducts: List<Product> = emptyList(),
    val isProfileLoading: Boolean = false,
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
    val isCommentsLoading: Boolean = false,
    val error: String? = null,
    val authMessage: String? = null,
    val notifications: List<NotificationItem> = emptyList(),
    val notificationPreferences: NotificationPreferences = NotificationPreferences(),
    val conversations: List<Conversation> = emptyList(),
    val messages: List<ChatMessage> = emptyList(),
    val liveRooms: List<LiveRoom> = emptyList(),
    val liveGifts: List<LiveGift> = emptyList(),
    val activeLive: LiveActionResponse? = null,
    val liveMessage: String? = null,
    val subscription: UserSubscription? = null,
    val uploadUrl: String? = null,
    val uploadedVideoUrl: String? = null,
    val uploadedVideoPath: String? = null,
    val uploadedImageUrl: String? = null,
    val uploadedImagePath: String? = null,
    val isUploading: Boolean = false,
    val billingMessage: String? = null,
    val isAdmin: Boolean = false,
    val adminAccessChecking: Boolean = false,
    val adminAccessMessage: String? = null,
    val effectiveTier: Int = 0,
    val accountAccessUserId: String? = null,
    val restoringSession: Boolean = true,
    val adminData: AdminResponse? = null,
    val adminReviewSubmitting: Boolean = false,
    val adminReviewMessage: String? = null,
    val adminBannerMediaUrl: String? = null,
    val adminBannerMediaType: String = "image",
    val isAdminBannerUploading: Boolean = false,
    val isAdminBannerSaving: Boolean = false,
    val adminBannerMessage: String? = null,
    val accountMessage: String? = null,
    val publishMessage: String? = null,
    val moderationMessage: String? = null,
)

class AfiliShopViewModel(private val repository: AfiliShopRepository) : ViewModel() {
    private val siteSyncMutex = Mutex()
    private val homeRefreshMutex = Mutex()
    private var mediaUploadJob: Job? = null
    private var socialProfileLoadJob: Job? = null
    private var searchJob: Job? = null
    private var accountLoadJob: Job? = null
    private var refreshJob: Job? = null
    private var communityCache: Pair<String, List<CommunityConversation>>? = null

    fun cachedCommunityConversations(userId: String): List<CommunityConversation>? =
        communityCache?.takeIf { it.first == userId && _uiState.value.user?.id == userId }?.second

    fun cacheCommunityConversations(userId: String, conversations: List<CommunityConversation>) {
        if (_uiState.value.user?.id == userId && conversations.all { it.userA == userId || it.userB == userId }) {
            communityCache = userId to conversations
        }
    }
    private val homeRefreshPolicy = RefreshPolicy(HOME_REFRESH_TTL_MS, SystemClock::elapsedRealtime)
    private val accountRefreshPolicy = RefreshPolicy(ACCOUNT_REFRESH_TTL_MS, SystemClock::elapsedRealtime)
    private val videoInteractions = VideoInteractionTracker()
    private var activeUploadTarget: Pair<String, String>? = null
    private val _uiState = MutableStateFlow(AfiliShopUiState())
    val uiState: StateFlow<AfiliShopUiState> = _uiState.asStateFlow()

    private val _startupReady = MutableStateFlow(false)
    val startupReady: StateFlow<Boolean> = _startupReady.asStateFlow()

    private val _startupProgress = MutableStateFlow(10)
    val startupProgress: StateFlow<Int> = _startupProgress.asStateFlow()

    private val startupStartedAt = SystemClock.elapsedRealtime()
    private var startupSessionComplete = false
    private var startupContentComplete = false
    private var startupFinishing = false

    init {
        val startupHome = repository.startupHome()
        val startupVideos = repository.startupVideos()
        val hasStartupContent = startupHome.products.isNotEmpty() ||
            startupHome.premiumProducts.isNotEmpty() ||
            startupHome.categories.isNotEmpty() ||
            startupHome.banners.isNotEmpty() ||
            startupVideos.isNotEmpty()

        if (hasStartupContent) {
            _uiState.value = _uiState.value.copy(
                isLoading = false,
                home = startupHome,
                videos = startupVideos,
            )
            startupContentComplete = true
            advanceStartupProgress(35)
        }

        restoreSession(startupRestore = true)
        refresh(
            showLoading = !hasStartupContent,
            startupRefresh = !hasStartupContent,
            force = false,
        )

        // Com cache, a abertura continua rápida. Na primeira abertura sem cache,
        // damos um pouco mais de tempo para a Home ficar realmente pronta antes de revelar.
        viewModelScope.launch {
            delay(if (hasStartupContent) 1_500L else 2_500L)
            if (!_startupReady.value) {
                _startupProgress.value = 100
                _startupReady.value = true
            }
        }
    }

    private fun advanceStartupProgress(target: Int) {
        if (target > _startupProgress.value) {
            _startupProgress.value = target.coerceIn(0, 100)
        }
    }

    private fun finishStartupIfReady() {
        if (
            startupFinishing ||
            _startupReady.value ||
            !startupSessionComplete ||
            !startupContentComplete
        ) return

        startupFinishing = true
        viewModelScope.launch {
            advanceStartupProgress(90)
            val elapsed = SystemClock.elapsedRealtime() - startupStartedAt
            val remainingMinimum = (600L - elapsed).coerceAtLeast(0L)
            if (remainingMinimum > 0L) delay(remainingMinimum)
            _startupProgress.value = 100
            delay(90)
            _startupReady.value = true
        }
    }

    fun restoreExternalSession(accessToken: String, refreshToken: String? = null) {
        viewModelScope.launch {
            val session = repository.restoreExternalSession(accessToken, refreshToken)
            if (session?.user != null) {
                _uiState.update { it.copy(user = session.user, authMessage = "Link de recuperação validado.") }
                loadAccountData()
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
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, authMessage = null) }
            val session = repository.restoreGoogleSession(accessToken, refreshToken, returnedState)
            if (session?.user != null) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        user = session.user,
                        authMessage = "Login com Google realizado.",
                    )
                }
                loadAccountData()
                delay(480)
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

    fun restoreSession(startupRestore: Boolean = false) {
        viewModelScope.launch {
            try {
                val session = repository.synchronizeSession()
                if (session?.user != null) {
                    _uiState.update { it.copy(user = session.user) }
                    loadAccountData()
                }
            } finally {
                if (startupRestore) {
                    _uiState.update { it.copy(restoringSession = false) }
                    startupSessionComplete = true
                    advanceStartupProgress(55)
                    finishStartupIfReady()
                }
            }
        }
    }

    fun refresh(
        showLoading: Boolean = true,
        startupRefresh: Boolean = false,
        force: Boolean = true,
    ) {
        val current = _uiState.value
        val hasContent = current.home.products.isNotEmpty() ||
            current.home.premiumProducts.isNotEmpty() ||
            current.home.categories.isNotEmpty() ||
            current.home.banners.isNotEmpty() ||
            current.videos.isNotEmpty()
        if (!homeRefreshPolicy.shouldRefresh(hasContent, force)) {
            if (startupRefresh) {
                startupContentComplete = true
                finishStartupIfReady()
            }
            return
        }
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            if (!homeRefreshMutex.tryLock()) return@launch
            if (showLoading) {
                _uiState.update { it.copy(isLoading = true, error = null) }
            } else {
                _uiState.update { it.copy(error = null) }
            }

            try {
                val (home, videos) = repository.loadHomeAndVideos()
                val receivedContent = home.products.isNotEmpty() ||
                    home.premiumProducts.isNotEmpty() ||
                    home.categories.isNotEmpty() ||
                    home.banners.isNotEmpty() ||
                    !videos.isNullOrEmpty()
                if (receivedContent) homeRefreshPolicy.markSuccess()
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        home = if (receivedContent || state.home == HomePayload()) home else state.home,
                        videos = videos ?: state.videos,
                        error = if (receivedContent) null else "Não foi possível atualizar agora. Mostrando o conteúdo disponível.",
                    )
                }
            } finally {
                if (startupRefresh) {
                    startupContentComplete = true
                    advanceStartupProgress(85)
                    finishStartupIfReady()
                }
                if (_uiState.value.isLoading) {
                    _uiState.update { it.copy(isLoading = false) }
                }
                homeRefreshMutex.unlock()
            }
        }
    }

    /**
     * Atualiza silenciosamente o app a partir do mesmo backend do site.
     * Mantém o conteúdo atual se a rede cair e impede sincronizações sobrepostas.
     */
    fun syncWithSite() {
        viewModelScope.launch {
            if (!siteSyncMutex.tryLock()) return@launch
            _uiState.update { it.copy(isSyncing = true) }

            try {
                val synchronizedSession = repository.synchronizeSession()
                if (synchronizedSession?.user != null) {
                    _uiState.update { it.copy(user = synchronizedSession.user) }
                }

                val (home, videos) = repository.loadHomeAndVideos()

                _uiState.update { current ->
                    val hasHomeData =
                        home.products.isNotEmpty() ||
                            home.premiumProducts.isNotEmpty() ||
                            home.categories.isNotEmpty() ||
                            home.banners.isNotEmpty()
                    val nextHome = if (hasHomeData || current.home == HomePayload()) {
                        home
                    } else {
                        current.home
                    }
                    val nextVideos = videos ?: current.videos

                    current.copy(
                        home = nextHome,
                        videos = nextVideos,
                        lastSyncedAt = Instant.now().toString(),
                    )
                }
                homeRefreshPolicy.markSuccess()

                if (_uiState.value.user != null) loadAccountData()
            } finally {
                _uiState.update { it.copy(isSyncing = false) }
                siteSyncMutex.unlock()
            }
        }
    }

    fun filterCategory(categoryId: String) {
        viewModelScope.launch {
            val products = repository.loadProductsByCategory(categoryId)
            _uiState.update { it.copy(home = it.home.copy(products = products), query = "") }
        }
    }

    fun clearCategoryFilter() {
        refresh()
    }

    fun search(query: String) {
        _uiState.update { it.copy(query = query) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(250)
            _uiState.update { it.copy(isSearching = true) }
            try {
                val results = repository.searchProducts(query)
                _uiState.update { it.copy(home = it.home.copy(products = results)) }
            } finally {
                _uiState.update { it.copy(isSearching = false) }
            }
        }
    }

    fun selectProduct(id: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val product = repository.getProduct(id)
            _uiState.update { it.copy(isLoading = false, selectedProduct = product) }
        }
    }

    fun clearSelectedProduct() { _uiState.update { it.copy(selectedProduct = null) } }

    fun signIn(email: String, password: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, authMessage = null) }
            repository.signIn(email, password).onSuccess { session ->
                _uiState.update { it.copy(isLoading = false, user = session.user, authMessage = "Login realizado") }
                loadAccountData()
                delay(420)
                onSuccess()
            }.onFailure { error -> _uiState.update { it.copy(isLoading = false, authMessage = error.message) } }
        }
    }

    fun signUp(email: String, password: String, name: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, authMessage = null) }
            repository.signUp(email, password, name).onSuccess { session ->
                _uiState.update { it.copy(isLoading = false, user = session?.user, authMessage = "Conta criada. Verifique seu e-mail se solicitado.") }
                loadAccountData()
                delay(420)
                onSuccess()
            }.onFailure { error -> _uiState.update { it.copy(isLoading = false, authMessage = error.message) } }
        }
    }

    fun loadFavorites() {
        val userId = _uiState.value.user?.id ?: return
        viewModelScope.launch { _uiState.update { it.copy(favoriteIds = repository.loadFavoriteIds(userId)) } }
    }

    fun toggleFavorite(productId: String) {
        val userId = _uiState.value.user?.id ?: return
        viewModelScope.launch {
            repository.toggleFavorite(userId, productId).onSuccess { added ->
                _uiState.update { state -> state.copy(favoriteIds = if (added) state.favoriteIds + productId else state.favoriteIds - productId) }
            }
        }
    }

    fun loadPoints() {
        val userId = _uiState.value.user?.id ?: return
        viewModelScope.launch { _uiState.update { it.copy(points = repository.loadPoints(userId), pointTransactions = repository.loadPointTransactions(userId)) } }
    }

    fun loadStore(slug: String) {
        viewModelScope.launch {
            val store = repository.loadStore(slug)
            _uiState.update { it.copy(store = store, storeProducts = store?.let { repository.loadStoreProducts(it.id) } ?: emptyList()) }
        }
    }

    fun loadProductExtras(productId: String) {
        viewModelScope.launch { _uiState.update { it.copy(productOffers = repository.loadProductOffers(productId), priceHistory = repository.loadPriceHistory(productId), productComments = repository.listProductComments(productId)) } }
    }

    fun recordProductClick(productId: String) {
        val userId = _uiState.value.user?.id
        viewModelScope.launch { repository.recordProductClick(userId, productId) }
    }

    fun addProductComment(productId: String, content: String) {
        val userId = _uiState.value.user?.id ?: return
        viewModelScope.launch { if (repository.addProductComment(userId, productId, content)) loadProductExtras(productId) }
    }

    fun toggleVideoLike(videoId: String, displayedVideo: SocialVideo? = null) {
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
                            videoActionMessage = error.message
                                ?: "Não foi possível registrar a curtida. Tente novamente.",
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

    fun toggleVideoSave(videoId: String, displayedVideo: SocialVideo? = null) {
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
                            videoActionMessage = error.message
                                ?: "Não foi possível salvar o vídeo. Tente novamente.",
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
        _uiState.update { it.copy(isSavedVideosLoading = true) }
        viewModelScope.launch {
            val ids = repository.loadSavedVideoIdsSnapshot(userId)
            val videos = repository.loadSavedVideosSnapshot(userId)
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
        viewModelScope.launch { refreshVideoCounts(videoId) }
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

    fun recordVideoShare(videoId: String, displayedVideo: SocialVideo? = null) {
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

    fun recordVideoView(videoId: String, displayedVideo: SocialVideo? = null) {
        if (videoId.isBlank()) return
        val write = videoInteractions.begin(videoId, _uiState.value.user?.id, membership = false)
        _uiState.update { state ->
            state.withAdjustedVideoCounts(videoId = videoId, viewsDelta = 1, displayedVideo = displayedVideo)
        }
        viewModelScope.launch {
            val recorded = repository.recordVideoView(videoId)
            if (!videoInteractions.finish(write, _uiState.value.user?.id)) return@launch
            if (!recorded) {
                _uiState.update { state -> state.withAdjustedVideoCounts(videoId = videoId, viewsDelta = -1) }
            }
            refreshVideoCounts(videoId)
        }
    }

    fun loadVideoComments(videoId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isCommentsLoading = true) }
            val comments = repository.listVideoComments(videoId)
            _uiState.update { it.copy(videoComments = comments, isCommentsLoading = false) }
        }
    }

    fun addVideoComment(videoId: String, content: String, parentId: String? = null) {
        val userId = _uiState.value.user?.id ?: return
        viewModelScope.launch {
            if (repository.addVideoComment(userId, videoId, content, parentId)) {
                loadVideoComments(videoId)
                refreshVideoCounts(videoId)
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

    fun loadPublicProfile(userId: String) {
        loadSocialProfile(userId)
    }

    fun loadSocialProfile(userId: String) {
        if (userId.isBlank()) return
        val current = _uiState.value
        val viewerId = current.user?.id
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

        socialProfileLoadJob?.cancel()
        _uiState.update {
            it.copy(
                isProfileLoading = true,
                publicProfileId = userId,
                socialProfile = cachedProfile,
                profileVideos = cachedVideos,
                profileProducts = cachedProducts,
                isFollowingPublicProfile = cachedFollowing,
            )
        }
        socialProfileLoadJob = viewModelScope.launch {
            coroutineScope {
                launch {
                    val freshProfile = repository.loadProfile(userId)
                    if (freshProfile != null) {
                        _uiState.update {
                            if (it.publicProfileId == userId) it.copy(socialProfile = freshProfile) else it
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
            _uiState.update {
                if (it.publicProfileId == userId) it.copy(isProfileLoading = false) else it
            }
        }
    }

    fun toggleFollow(userId: String) {
        val viewerId = _uiState.value.user?.id ?: return
        viewModelScope.launch { repository.toggleFollow(viewerId, userId).onSuccess { following -> _uiState.update { it.copy(isFollowingPublicProfile = following) } } }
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
            val profile = repository.loadProfile(userId)
            _uiState.update {
                it.copy(
                    profile = profile,
                    socialProfile = profile,
                    accountMessage = if (ok) "Perfil atualizado." else "Não foi possível atualizar o perfil.",
                )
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
            val profile = repository.loadProfile(userId)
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
        viewModelScope.launch {
            val ok = repository.deleteOwnVideo(videoId)
            _uiState.update {
                if (ok) {
                    it.copy(
                        videos = it.videos.filterNot { video -> video.id == videoId },
                        profileVideos = it.profileVideos.filterNot { video -> video.id == videoId },
                        moderationMessage = "Vídeo excluído.",
                    )
                } else {
                    it.copy(moderationMessage = "Não foi possível excluir o vídeo.")
                }
            }
        }
    }

    /**
     * Revalidates the signed-in account's admin role directly against user_roles.
     * Transient network failures are NOT interpreted as an explicit revocation.
     * Every privileged operation is still authorized by the server independently.
     */
    fun refreshAdminAccess(showMessage: Boolean = true) {
        val userId = _uiState.value.user?.id ?: return
        if (_uiState.value.adminAccessChecking) return
        _uiState.update { it.copy(adminAccessChecking = true, adminAccessMessage = null) }
        viewModelScope.launch {
            val verified = repository.checkAdminAccess(userId)
            _uiState.update { current ->
                if (current.user?.id != userId) current
                else current.copy(
                    isAdmin = verified ?: current.isAdmin,
                    adminAccessChecking = false,
                    adminAccessMessage = if (!showMessage) null else when (verified) {
                        true -> "Acesso administrativo confirmado pelo servidor."
                        false -> "Esta conta não possui o cargo de administrador. Confira se entrou com o mesmo login do painel."
                        null -> "Não foi possível verificar o acesso. Confira a conexão e tente novamente."
                    },
                    accountAccessUserId = if (verified == true) userId else current.accountAccessUserId,
                )
            }
        }
    }

    fun loadAdminData() {
        if (!_uiState.value.isAdmin) return
        viewModelScope.launch {
            repository.loadAdminData()
                .onSuccess { response -> _uiState.update { it.copy(adminData = response) } }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(adminBannerMessage = error.message ?: "Não foi possível carregar os banners.")
                    }
                }
        }
    }

    fun adminReviewVideo(
        jobId: String,
        decision: String,
        aiOrigin: String,
        reason: String,
    ) {
        val valid = decision in setOf("approved", "rejected", "needs_more_info") &&
            aiOrigin in setOf("unknown", "suspected_ai", "no_indication") &&
            reason.trim().length in 3..500
        if (!valid || !_uiState.value.isAdmin || _uiState.value.adminReviewSubmitting) return
        _uiState.update { it.copy(adminReviewSubmitting = true, adminReviewMessage = null) }
        viewModelScope.launch {
            repository.adminAction(
                AdminActionRequest(
                    action = "review_video",
                    reviewJobId = jobId,
                    reviewDecision = decision,
                    aiOriginAssessment = aiOrigin,
                    reason = reason.trim(),
                ),
            ).onSuccess {
                _uiState.update {
                    it.copy(adminReviewSubmitting = false, adminReviewMessage = "Decisão registrada com segurança.")
                }
                loadAdminData()
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        adminReviewSubmitting = false,
                        adminReviewMessage = error.message ?: "Não foi possível registrar a decisão.",
                    )
                }
            }
        }
    }

    fun clearAdminReviewMessage() {
        _uiState.update { it.copy(adminReviewMessage = null) }
    }

    fun adminDeactivateVideo(videoId: String) {
        viewModelScope.launch { repository.adminAction(AdminActionRequest("deactivate_video", id = videoId)).onSuccess { loadAdminData() } }
    }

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
                        adminBannerMessage = error.message ?: "Não foi possível publicar o banner.",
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
                    it.copy(adminBannerMessage = error.message ?: "Não foi possível alterar o banner.")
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
                        it.copy(adminBannerMessage = error.message ?: "Não foi possível remover o banner.")
                    }
                }
        }
    }

    fun clearAdminBannerMessage() {
        _uiState.update { it.copy(adminBannerMessage = null) }
    }

    fun loadAccountData(force: Boolean = false) {
        val userId = _uiState.value.user?.id ?: return
        val hasAccountData = _uiState.value.profile != null ||
            _uiState.value.notifications.isNotEmpty() ||
            _uiState.value.subscription != null
        if (!accountRefreshPolicy.shouldRefresh(hasAccountData, force)) return
        if (accountLoadJob?.isActive == true) return
        val snapshot = videoInteractions.snapshot(userId)
        _uiState.update { it.copy(isSavedVideosLoading = true) }
        accountLoadJob = viewModelScope.launch {
            val account = coroutineScope {
                val notifications = async { repository.loadNotifications(userId) }
                val notificationPreferences = async {
                    repository.loadNotificationPreferences(userId) ?: NotificationPreferences()
                }
                val conversations = async { repository.listConversations(userId) }
                val subscription = async { repository.loadSubscription(userId) }
                val isAdmin = async { repository.checkAdminAccess(userId) }
                val effectiveTier = async { repository.checkEffectiveTier(userId) }
                val profile = async { repository.loadProfile(userId) }
                val favoriteIds = async { repository.loadFavoriteIds(userId) }
                val likedVideoIds = async { repository.loadLikedVideoIdsSnapshot(userId) }
                val savedVideoIds = async { repository.loadSavedVideoIdsSnapshot(userId) }
                val savedVideos = async { repository.loadSavedVideosSnapshot(userId) }
                val points = async { repository.loadPoints(userId) }
                val pointTransactions = async { repository.loadPointTransactions(userId) }
                // Resolve authorization without waiting for saved videos, points or other account data.
                val checkedAdmin = isAdmin.await()
                val checkedTier = effectiveTier.await()
                if (checkedAdmin != null && checkedTier != null) {
                    _uiState.update { state ->
                        if (!videoInteractions.isCurrent(snapshot.session, state.user?.id)) state
                        else state.copy(isAdmin = checkedAdmin, effectiveTier = checkedTier, accountAccessUserId = userId)
                    }
                }
                AccountSnapshot(
                    notifications = notifications.await(),
                    notificationPreferences = notificationPreferences.await(),
                    conversations = conversations.await(),
                    subscription = subscription.await(),
                    isAdmin = checkedAdmin,
                    effectiveTier = checkedTier,
                    profile = profile.await(),
                    favoriteIds = favoriteIds.await(),
                    likedVideoIds = likedVideoIds.await(),
                    savedVideoIds = savedVideoIds.await(),
                    savedVideos = savedVideos.await(),
                    points = points.await(),
                    pointTransactions = pointTransactions.await(),
                )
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
                        isAdmin = account.isAdmin ?: (state.accountAccessUserId == userId && state.isAdmin),
                        effectiveTier = account.effectiveTier ?: if (state.accountAccessUserId == userId) state.effectiveTier else 0,
                        accountAccessUserId = when {
                            account.isAdmin != null && account.effectiveTier != null -> userId
                            // Keep a separately verified admin session if the unrelated
                            // subscription/tier call failed. Never keep it after an explicit
                            // role revocation or a different user's session.
                            account.isAdmin != false && state.isAdmin &&
                                state.accountAccessUserId == userId -> userId
                            else -> null
                        },
                        profile = account.profile,
                        favoriteIds = account.favoriteIds,
                        points = account.points,
                        pointTransactions = account.pointTransactions,
                    )
                }
            }
            if (account.isAdmin != null && account.effectiveTier != null) accountRefreshPolicy.markSuccess()
        }
    }

    fun refreshNotifications() {
        val userId = _uiState.value.user?.id ?: return
        viewModelScope.launch {
            val updated = repository.loadNotifications(userId)
            _uiState.update { if (it.user?.id == userId) it.copy(notifications = updated) else it }
        }
    }

    private companion object {
        const val HOME_REFRESH_TTL_MS = 60_000L
        const val ACCOUNT_REFRESH_TTL_MS = 45_000L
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
        viewModelScope.launch {
            if (repository.markNotificationRead(userId, notification)) {
                val now = Instant.now().toString()
                _uiState.update { state ->
                    state.copy(
                        notifications = state.notifications.map {
                            if (it.id == id) it.copy(readAt = now) else it
                        },
                    )
                }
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

    fun loadConversation(conversationId: String) {
        viewModelScope.launch { _uiState.update { it.copy(messages = repository.listMessages(conversationId)) } }
    }

    fun sendMessage(conversationId: String, content: String) {
        val userId = _uiState.value.user?.id ?: return
        viewModelScope.launch {
            if (repository.sendMessage(conversationId, userId, content)) {
                loadConversation(conversationId)
            } else {
                _uiState.update { it.copy(error = "Mensagem não enviada. Verifique a pausa de convivência e mantenha o respeito.") }
            }
        }
    }

    fun startLive(title: String) {
        viewModelScope.launch { repository.startLive(title).onSuccess { response -> _uiState.update { state -> state.copy(activeLive = response, liveMessage = "Live iniciada no canal ${response.channel}.") } }.onFailure { error -> _uiState.update { state -> state.copy(liveMessage = error.message) } } }
    }

    fun joinLive(liveId: String) {
        viewModelScope.launch { repository.joinLive(liveId).onSuccess { response -> _uiState.update { state -> state.copy(activeLive = response, liveMessage = "Entrada autorizada na live.") } }.onFailure { error -> _uiState.update { state -> state.copy(liveMessage = error.message) } } }
    }

    fun leaveLive(liveId: String) {
        viewModelScope.launch { repository.leaveLive(liveId).onSuccess { _uiState.update { state -> state.copy(activeLive = null, liveMessage = "Você saiu da live.") } } }
    }

    fun endLive(liveId: String) {
        viewModelScope.launch { repository.endLive(liveId).onSuccess { _uiState.update { state -> state.copy(activeLive = null, liveMessage = "Live encerrada.") }; loadLives() }.onFailure { error -> _uiState.update { state -> state.copy(liveMessage = error.message) } } }
    }

    fun sendLiveGift(liveId: String, giftId: String) {
        viewModelScope.launch { repository.sendLiveGift(liveId, giftId, 1).onSuccess { _uiState.update { state -> state.copy(liveMessage = "Presente enviado.") } }.onFailure { error -> _uiState.update { state -> state.copy(liveMessage = error.message) } } }
    }

    suspend fun observeFeedRemovals() {
        repository.observeRemovals(
            onVideo = { id ->
                _uiState.update { state -> state.copy(
                    videos = state.videos.filterNot { it.id == id },
                    profileVideos = state.profileVideos.filterNot { it.id == id },
                    savedVideos = state.savedVideos.filterNot { it.id == id },
                    likedVideoIds = state.likedVideoIds - id,
                    savedVideoIds = state.savedVideoIds - id,
                ) }
            },
            onLive = { id ->
                _uiState.update { state -> state.copy(
                    liveRooms = state.liveRooms.filterNot { it.id == id },
                    activeLive = state.activeLive?.takeUnless { it.live?.id == id },
                ) }
            },
        )
    }

    fun loadLives() {
        viewModelScope.launch {
            val rooms = repository.listLiveRooms()
            val gifts = repository.listLiveGifts()
            _uiState.update { it.copy(liveRooms = rooms, liveGifts = gifts) }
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
        viewModelScope.launch {
            _uiState.update { it.copy(billingMessage = "Validando sua compra com segurança…") }
            repository.activatePlayBilling(sku, purchaseToken).onSuccess {
                _uiState.update { it.copy(billingMessage = "Plano ativado com sucesso.") }
                loadAccountData()
                acknowledge()
            }.onFailure { error -> _uiState.update { it.copy(billingMessage = error.message ?: "Não foi possível ativar o plano.") } }
        }
    }

    fun publishVideo(description: String, product: Product? = null) {
        val userId = _uiState.value.user?.id ?: return
        val videoUrl = _uiState.value.uploadedVideoUrl ?: return
        val thumbnailUrl = _uiState.value.uploadedImageUrl
        viewModelScope.launch {
            _uiState.update { it.copy(publishMessage = "Criando publicação...") }
            val ok = repository.publishVideo(SocialVideoInsert(userId, videoUrl, description.ifBlank { null }, product?.id, product?.affiliateUrl, product?.title, product?.price, product?.imageUrl, thumbnailUrl))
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
            if (ok.getOrDefault(false)) refresh()
            if (ok.getOrDefault(false)) loadSocialProfile(userId)
        }
    }

    fun uploadMedia(bucket: String, path: String, uri: Uri, contentType: String, mediaType: String, moderationText: String = "") {
        mediaUploadJob?.cancel()
        activeUploadTarget = bucket to path
        _uiState.update { it.copy(isUploading = true, uploadUrl = null, publishMessage = null) }
        mediaUploadJob = viewModelScope.launch {
            try {
                if (mediaType == "video" && bucket == "videos") {
                    val uid = _uiState.value.user?.id.orEmpty()
                    val tier = repository.loadEffectiveTier(uid)
                    if (tier < 2) {
                        _uiState.update { it.copy(isUploading = false, publishMessage = "Postar vídeos é exclusivo para assinantes VIP. Veja os planos na aba VIP.") }
                        return@launch
                    }
                }
                if (mediaType == "video") {
                    _uiState.update { it.copy(publishMessage = "Verificando o vídeo antes de enviar...") }
                    val (allowed, blockMessage) = repository.checkVideoBeforePublish(
                        text = moderationText,
                        videoUrl = null,
                        thumbnailUrl = null,
                        localVideoUri = uri,
                    )
                    if (!allowed) {
                        _uiState.update {
                            it.copy(
                                isUploading = false,
                                publishMessage = blockMessage.ifBlank { "Este vídeo viola as diretrizes da comunidade e não foi enviado." },
                            )
                        }
                        return@launch
                    }
                    _uiState.update { it.copy(publishMessage = "Vídeo aprovado. Enviando publicação...") }
                }
                val url = repository.uploadObject(bucket, path, uri, contentType)
                _uiState.update {
                    it.copy(
                        isUploading = false,
                        uploadUrl = url,
                        uploadedVideoUrl = if (mediaType == "video" && url != null) url else it.uploadedVideoUrl,
                        uploadedVideoPath = if (mediaType == "video" && url != null) path else it.uploadedVideoPath,
                        uploadedImageUrl = if (mediaType == "image" && url != null) url else it.uploadedImageUrl,
                        uploadedImagePath = if (mediaType == "image" && url != null) path else it.uploadedImagePath,
                        publishMessage = if (url == null) "Não foi possível enviar esta mídia." else null,
                    )
                }
            } catch (cancelled: CancellationException) {
                _uiState.update {
                    it.copy(isUploading = false, uploadUrl = null, publishMessage = "Envio cancelado.")
                }
                throw cancelled
            } finally {
                activeUploadTarget = null
                mediaUploadJob = null
            }
        }
    }

    fun cancelMediaUpload() {
        val target = activeUploadTarget
        mediaUploadJob?.cancel()
        mediaUploadJob = null
        activeUploadTarget = null
        _uiState.update {
            it.copy(isUploading = false, uploadUrl = null, publishMessage = "Envio cancelado.")
        }
        target?.let { (bucket, path) ->
            viewModelScope.launch { repository.deleteStorageObject(bucket, path) }
        }
    }

    fun removeDraftVideo() {
        val path = _uiState.value.uploadedVideoPath
        _uiState.update {
            it.copy(
                uploadedVideoUrl = null,
                uploadedVideoPath = null,
                uploadUrl = null,
                publishMessage = "Vídeo removido da publicação.",
            )
        }
        path?.let { viewModelScope.launch { repository.deleteStorageObject("videos", it) } }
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
        path?.let { viewModelScope.launch { repository.deleteStorageObject("videos", it) } }
    }

    fun signOut() {
        communityCache = null
        socialProfileLoadJob?.cancel()
        socialProfileLoadJob = null
        videoInteractions.reset()
        viewModelScope.launch {
            repository.signOut()
            _uiState.update {
                it.copy(
                    user = null,
                    profile = null,
                    socialProfile = null,
                    profileVideos = emptyList(),
                    profileProducts = emptyList(),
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
                    videoActionMessage = null,
                    points = null,
                    pointTransactions = emptyList(),
                    authMessage = null,
                    accountMessage = null,
                    publishMessage = null,
                    billingMessage = null,
                    liveMessage = null,
                    activeLive = null,
                    adminData = null,
                    adminReviewSubmitting = false,
                    adminReviewMessage = null,
                    adminAccessChecking = false,
                    adminAccessMessage = null,
                    adminBannerMediaUrl = null,
                    adminBannerMediaType = "image",
                    isAdminBannerUploading = false,
                    isAdminBannerSaving = false,
                    adminBannerMessage = null,
                    isAdmin = false,
                    effectiveTier = 0,
                    accountAccessUserId = null,
                    restoringSession = false,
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
        repository.close()
        super.onCleared()
    }
}

private data class AccountSnapshot(
    val notifications: List<NotificationItem>,
    val notificationPreferences: NotificationPreferences,
    val conversations: List<Conversation>,
    val subscription: UserSubscription?,
    val isAdmin: Boolean?,
    val effectiveTier: Int?,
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
    viewsDelta: Int = 0,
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
            viewsCount = ((current.viewsCount ?: 0) + viewsDelta).coerceAtLeast(0),
        ),
    )
}

internal fun AfiliShopUiState.withVideoCounts(counts: VideoCountsRow): AfiliShopUiState {
    fun apply(video: SocialVideo): SocialVideo = if (video.id == counts.id) {
        video.copy(
            likesCount = counts.likesCount ?: video.likesCount,
            commentsCount = counts.commentsCount ?: video.commentsCount,
            savesCount = counts.savesCount ?: video.savesCount,
            sharesCount = counts.sharesCount ?: video.sharesCount,
            viewsCount = counts.viewsCount ?: video.viewsCount,
        )
    } else {
        video
    }
    return copy(
        videos = videos.map(::apply),
        profileVideos = profileVideos.map(::apply),
        savedVideos = savedVideos.map(::apply),
        videoCountOverrides = videoCountOverrides + (counts.id to counts),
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
