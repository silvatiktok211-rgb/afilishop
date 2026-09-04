package com.afilishop.app.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.afilishop.app.data.AfiliShopRepository
import com.afilishop.app.data.VideoDraftSnapshot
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
import com.afilishop.app.model.SponsoredCampaign
import com.afilishop.app.model.SponsoredPlan
import com.afilishop.app.model.SponsoredProduct
import com.afilishop.app.model.SponsoredRequest
import com.afilishop.app.model.SponsoredResponse
import com.afilishop.app.model.SponsoredSettings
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
    val composerProducts: List<Product> = emptyList(),
    val videoDraftDescription: String = "",
    val videoDraftProductId: String? = null,
    val videoDraftSavedAt: String? = null,
    val lastPublishedVideoId: String? = null,
    val videoFeedVisitToken: Long = 0L,
    val isProfileLoading: Boolean = false,
    val publicProfileId: String? = null,
    val isFollowingPublicProfile: Boolean = false,
    val favoriteIds: Set<String> = emptySet(),
    val likedVideoIds: Set<String> = emptySet(),
    val savedVideoIds: Set<String> = emptySet(),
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
    val effectiveTier: Int = 0,
    val adminData: AdminResponse? = null,
    val adminBannerMediaUrl: String? = null,
    val adminBannerMediaType: String = "image",
    val isAdminBannerUploading: Boolean = false,
    val isAdminBannerSaving: Boolean = false,
    val adminBannerMessage: String? = null,
    val sponsoredPlans: List<SponsoredPlan> = emptyList(),
    val sponsoredSettings: SponsoredSettings = SponsoredSettings(),
    val sponsoredRotation: List<SponsoredCampaign> = emptyList(),
    val sponsoredOwnProducts: List<SponsoredProduct> = emptyList(),
    val sponsoredCampaigns: List<SponsoredCampaign> = emptyList(),
    val sponsoredAdminCampaigns: List<SponsoredCampaign> = emptyList(),
    val isSponsoredLoading: Boolean = false,
    val sponsoredMessage: String? = null,
    val accountMessage: String? = null,
    val publishMessage: String? = null,
    val moderationMessage: String? = null,
)

class AfiliShopViewModel(private val repository: AfiliShopRepository) : ViewModel() {
    private val siteSyncMutex = Mutex()
    private var mediaUploadJob: Job? = null
    private var socialProfileLoadJob: Job? = null
    private var activeUploadTarget: Pair<String, String>? = null
    private val _uiState = MutableStateFlow(AfiliShopUiState())
    val uiState: StateFlow<AfiliShopUiState> = _uiState.asStateFlow()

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
        }
        restoreSession()
        refresh()
        loadSponsoredRotation()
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

    fun restoreSession() {
        viewModelScope.launch {
            val session = repository.synchronizeSession()
            val restoredUser = session?.user
            if (restoredUser != null && !restoredUser.isAnonymous) {
                _uiState.update { it.copy(user = restoredUser) }
                loadAccountData()
            } else if (restoredUser?.isAnonymous == true) {
                val likedIds = repository.loadLikedVideoIds(restoredUser.id)
                val savedIds = repository.loadSavedVideoIds(restoredUser.id)
                _uiState.update {
                    it.copy(
                        user = null,
                        likedVideoIds = likedIds,
                        savedVideoIds = savedIds,
                    )
                }
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val (home, videos) = coroutineScope {
                val homeRequest = async { repository.loadHome() }
                val videosRequest = async { repository.loadVideos() }
                homeRequest.await() to videosRequest.await()
            }
            _uiState.update { it.copy(isLoading = false, home = home, videos = videos) }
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
                val synchronizedUser = synchronizedSession?.user
                if (synchronizedUser != null && !synchronizedUser.isAnonymous) {
                    _uiState.update { it.copy(user = synchronizedUser) }
                } else if (synchronizedUser?.isAnonymous == true) {
                    _uiState.update { it.copy(user = null) }
                }

                val (home, videos) = coroutineScope {
                    val homeRequest = async { repository.loadHome() }
                    val videosRequest = async { repository.loadVideos() }
                    homeRequest.await() to videosRequest.await()
                }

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
                    val nextVideos = if (videos.isNotEmpty() || current.videos.isEmpty()) {
                        videos
                    } else {
                        current.videos
                    }

                    current.copy(
                        home = nextHome,
                        videos = nextVideos,
                        lastSyncedAt = Instant.now().toString(),
                    )
                }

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
        viewModelScope.launch {
            _uiState.update { it.copy(isSearching = true) }
            val results = repository.searchProducts(query)
            _uiState.update { it.copy(isSearching = false, home = it.home.copy(products = results)) }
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

    fun toggleVideoLike(
        videoId: String,
        onResult: (Result<Boolean>) -> Unit = {},
    ) {
        viewModelScope.launch {
            val actor = repository.ensureEngagementUser().getOrElse { error ->
                onResult(Result.failure(error))
                return@launch
            }
            val result = repository.toggleVideoLike(actor.id, videoId)
            result.onSuccess { added ->
                val delta = if (added) 1 else -1
                val authoritative = repository.loadVideoInteractionCounts(videoId)
                _uiState.update { state ->
                    fun resolve(video: SocialVideo): SocialVideo {
                        val optimistic = ((video.likesCount ?: 0) + delta).coerceAtLeast(0)
                        val persisted = authoritative?.first ?: optimistic
                        val safeLikes = if (added) {
                            maxOf(persisted, optimistic, 1)
                        } else {
                            persisted.coerceAtLeast(0)
                        }
                        return video.copy(likesCount = safeLikes)
                    }
                    state.copy(
                        likedVideoIds = if (added) {
                            state.likedVideoIds + videoId
                        } else {
                            state.likedVideoIds - videoId
                        },
                        videos = state.videos.updateVideo(videoId, ::resolve),
                        profileVideos = state.profileVideos.updateVideo(videoId, ::resolve),
                    )
                }
            }
            onResult(result)
        }
    }

    fun toggleVideoSave(
        videoId: String,
        onResult: (Result<Boolean>) -> Unit = {},
    ) {
        viewModelScope.launch {
            val actor = repository.ensureEngagementUser().getOrElse { error ->
                onResult(Result.failure(error))
                return@launch
            }
            val result = repository.toggleVideoSave(actor.id, videoId)
            result.onSuccess { added ->
                val delta = if (added) 1 else -1
                val authoritative = repository.loadVideoInteractionCounts(videoId)
                _uiState.update { state ->
                    fun resolve(video: SocialVideo): SocialVideo {
                        val optimistic = (video.savesCount + delta).coerceAtLeast(0)
                        val persisted = authoritative?.third ?: optimistic
                        return video.copy(
                            savesCount = if (added) maxOf(persisted, optimistic, 1) else persisted.coerceAtLeast(0),
                        )
                    }
                    state.copy(
                        savedVideoIds = if (added) {
                            state.savedVideoIds + videoId
                        } else {
                            state.savedVideoIds - videoId
                        },
                        videos = state.videos.updateVideo(videoId, ::resolve),
                        profileVideos = state.profileVideos.updateVideo(videoId, ::resolve),
                    )
                }
            }
            onResult(result)
        }
    }

    fun refreshVideoInteractionCounts(videoId: String) {
        viewModelScope.launch {
            val counts = repository.loadVideoInteractionCounts(videoId)
            val shareCount = repository.loadVideoShareCount(videoId)
            if (counts == null && shareCount == null) return@launch
            _uiState.update { state ->
                val likeFloor = if (videoId in state.likedVideoIds) 1 else 0
                val saveFloor = if (videoId in state.savedVideoIds) 1 else 0
                fun refresh(video: SocialVideo) = video.copy(
                    likesCount = counts?.first?.coerceAtLeast(likeFloor) ?: video.likesCount,
                    commentsCount = counts?.second ?: video.commentsCount,
                    savesCount = counts?.third?.coerceAtLeast(saveFloor) ?: video.savesCount,
                    sharesCount = maxOf(video.sharesCount, shareCount ?: video.sharesCount),
                )
                state.copy(
                    videos = state.videos.updateVideo(videoId, ::refresh),
                    profileVideos = state.profileVideos.updateVideo(videoId, ::refresh),
                )
            }
        }
    }

    fun recordVideoView(videoId: String) {
        viewModelScope.launch {
            if (repository.recordVideoView(videoId)) {
                _uiState.update { state ->
                    state.copy(
                        videos = state.videos.updateVideo(videoId) { it.copy(viewsCount = it.viewsCount + 1) },
                        profileVideos = state.profileVideos.updateVideo(videoId) { it.copy(viewsCount = it.viewsCount + 1) },
                    )
                }
            }
        }
    }

    fun recordVideoShare(
        videoId: String,
        onResult: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            val recorded = repository.recordVideoShare(videoId)
            if (recorded) {
                val authoritative = repository.loadVideoShareCount(videoId)
                _uiState.update { state ->
                    fun resolve(video: SocialVideo): SocialVideo {
                        val optimistic = video.sharesCount + 1
                        return video.copy(
                            sharesCount = maxOf(authoritative ?: optimistic, optimistic),
                        )
                    }
                    state.copy(
                        videos = state.videos.updateVideo(videoId, ::resolve),
                        profileVideos = state.profileVideos.updateVideo(videoId, ::resolve),
                    )
                }
            }
            onResult(recorded)
        }
    }

    fun loadVideoComments(videoId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isCommentsLoading = true) }
            val comments = repository.listVideoComments(videoId)
            _uiState.update { it.copy(videoComments = comments, isCommentsLoading = false) }
        }
    }

    fun addVideoComment(
        videoId: String,
        content: String,
        parentId: String? = null,
        onResult: (Boolean) -> Unit = {},
    ) {
        val cleanContent = content.trim()
        if (cleanContent.isBlank()) {
            onResult(false)
            return
        }
        viewModelScope.launch {
            val actor = repository.ensureEngagementUser().getOrElse {
                _uiState.update {
                    it.copy(moderationMessage = it.moderationMessage ?: "Não foi possível iniciar o acesso de visitante.")
                }
                onResult(false)
                return@launch
            }
            val added = repository.addVideoComment(actor.id, videoId, cleanContent, parentId)
            if (added) {
                val authoritative = repository.loadVideoInteractionCounts(videoId)
                _uiState.update { state ->
                    fun resolve(video: SocialVideo): SocialVideo {
                        val optimistic = (video.commentsCount ?: 0) + 1
                        val persisted = authoritative?.second ?: optimistic
                        return video.copy(commentsCount = maxOf(persisted, optimistic))
                    }
                    state.copy(
                        videos = state.videos.updateVideo(videoId, ::resolve),
                        profileVideos = state.profileVideos.updateVideo(videoId, ::resolve),
                        moderationMessage = null,
                    )
                }
                loadVideoComments(videoId)
            } else {
                _uiState.update {
                    it.copy(moderationMessage = "Não foi possível publicar o comentário.")
                }
            }
            onResult(added)
        }
    }

    fun deleteVideoComment(videoId: String, commentId: String) {
        viewModelScope.launch {
            val ok = repository.deleteOwnVideoComment(commentId)
            val authoritative = if (ok) repository.loadVideoInteractionCounts(videoId) else null
            _uiState.update { state ->
                fun resolve(video: SocialVideo): SocialVideo {
                    val fallback = ((video.commentsCount ?: 0) - 1).coerceAtLeast(0)
                    return video.copy(commentsCount = authoritative?.second ?: fallback)
                }
                state.copy(
                    moderationMessage = if (ok) {
                        "Comentário excluído."
                    } else {
                        "Não foi possível excluir o comentário."
                    },
                    videos = if (ok) state.videos.updateVideo(videoId, ::resolve) else state.videos,
                    profileVideos = if (ok) {
                        state.profileVideos.updateVideo(videoId, ::resolve)
                    } else {
                        state.profileVideos
                    },
                )
            }
            if (ok) loadVideoComments(videoId)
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

    fun loadAccountData() {
        val userId = _uiState.value.user?.id ?: return
        viewModelScope.launch {
            val account = coroutineScope {
                val notifications = async { repository.loadNotifications(userId) }
                val notificationPreferences = async {
                    repository.loadNotificationPreferences(userId) ?: NotificationPreferences()
                }
                val conversations = async { repository.listConversations(userId) }
                val subscription = async { repository.loadSubscription(userId) }
                val isAdmin = async { repository.isAdmin(userId) }
                val effectiveTier = async { repository.loadEffectiveTier(userId) }
                val profile = async { repository.loadProfile(userId) }
                val favoriteIds = async { repository.loadFavoriteIds(userId) }
                val likedVideoIds = async { repository.loadLikedVideoIds(userId) }
                val savedVideoIds = async { repository.loadSavedVideoIds(userId) }
                val points = async { repository.loadPoints(userId) }
                val pointTransactions = async { repository.loadPointTransactions(userId) }
                AccountSnapshot(
                    notifications.await(),
                    notificationPreferences.await(),
                    conversations.await(),
                    subscription.await(),
                    isAdmin.await(),
                    effectiveTier.await(),
                    profile.await(),
                    favoriteIds.await(),
                    likedVideoIds.await(),
                    savedVideoIds.await(),
                    points.await(),
                    pointTransactions.await(),
                )
            }
            val notifications = account.notifications
            val notificationPreferences = account.notificationPreferences
            val conversations = account.conversations
            val subscription = account.subscription
            val isAdmin = account.isAdmin
            val effectiveTier = account.effectiveTier
            val profile = account.profile
            val favoriteIds = account.favoriteIds
            val likedVideoIds = account.likedVideoIds
            val savedVideoIds = account.savedVideoIds
            val points = account.points
            val pointTransactions = account.pointTransactions
            _uiState.update {
                it.copy(
                    notifications = notifications,
                    notificationPreferences = notificationPreferences,
                    conversations = conversations,
                    subscription = subscription,
                    isAdmin = isAdmin,
                    effectiveTier = effectiveTier,
                    profile = profile,
                    favoriteIds = favoriteIds,
                    likedVideoIds = likedVideoIds,
                    savedVideoIds = savedVideoIds,
                    points = points,
                    pointTransactions = pointTransactions,
                )
            }
        }
    }

    fun refreshNotifications() {
        val userId = _uiState.value.user?.id ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(notifications = repository.loadNotifications(userId)) }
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

    fun startConversation(
        targetUserId: String,
        onResult: (Result<String>) -> Unit,
    ) {
        if (_uiState.value.user == null) {
            onResult(Result.failure(IllegalStateException("Entre para enviar mensagem.")))
            return
        }
        viewModelScope.launch {
            val result = repository.startConversation(targetUserId)
            result.onSuccess { loadAccountData() }
            onResult(result)
        }
    }

    fun loadConversation(conversationId: String) {
        viewModelScope.launch { _uiState.update { it.copy(messages = repository.listMessages(conversationId)) } }
    }

    fun sendMessage(conversationId: String, content: String) {
        val userId = _uiState.value.user?.id ?: return
        viewModelScope.launch {
            if (repository.sendMessage(conversationId, userId, content)) loadConversation(conversationId)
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

    fun loadSponsoredRotation() {
        viewModelScope.launch {
            repository.loadSponsoredRotation()
                .onSuccess { response ->
                    _uiState.update {
                        it.copy(
                            sponsoredPlans = response.plans.ifEmpty { it.sponsoredPlans },
                            sponsoredSettings = response.settings,
                            sponsoredRotation = response.campaigns,
                        )
                    }
                }
        }
    }

    fun loadSponsoredAdvertiser() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSponsoredLoading = true, sponsoredMessage = null) }
            repository.loadSponsoredAdvertiser()
                .onSuccess { response ->
                    _uiState.update {
                        it.copy(
                            isSponsoredLoading = false,
                            sponsoredPlans = response.plans,
                            sponsoredSettings = response.settings,
                            sponsoredOwnProducts = response.products,
                            sponsoredCampaigns = response.campaigns,
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isSponsoredLoading = false,
                            sponsoredMessage = error.message ?: "Não foi possível carregar seus anúncios.",
                        )
                    }
                }
        }
    }

    fun createSponsoredCheckout(
        product: SponsoredProduct,
        plan: SponsoredPlan,
        scheduledAt: String,
        onResult: (Result<SponsoredResponse>) -> Unit,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSponsoredLoading = true, sponsoredMessage = "Verificando disponibilidade…") }
            val result = repository.createSponsoredCheckout(
                productSource = product.source,
                productId = product.id,
                planCode = plan.code,
                scheduledAt = scheduledAt,
                idempotencyKey = UUID.randomUUID().toString(),
            )
            result.onSuccess { response ->
                _uiState.update {
                    it.copy(
                        isSponsoredLoading = false,
                        sponsoredMessage = response.message ?: "Aguardando confirmação do pagamento.",
                        sponsoredCampaigns = response.checkoutCampaign?.let { campaign ->
                            listOf(campaign) + it.sponsoredCampaigns.filterNot { current -> current.id == campaign.id }
                        } ?: it.sponsoredCampaigns,
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isSponsoredLoading = false,
                        sponsoredMessage = error.message ?: "Não foi possível criar a campanha.",
                    )
                }
            }
            onResult(result)
        }
    }

    fun activateSponsoredPurchase(
        campaignId: String,
        productId: String,
        purchaseToken: String,
        onResult: (Result<SponsoredResponse>) -> Unit = {},
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSponsoredLoading = true, sponsoredMessage = "Confirmando o pagamento no Google Play…") }
            val result = repository.activateSponsoredPurchase(campaignId, productId, purchaseToken)
            result.onSuccess { response ->
                _uiState.update {
                    it.copy(
                        isSponsoredLoading = false,
                        sponsoredMessage = response.message ?: "Pagamento confirmado. Campanha ativada.",
                    )
                }
                loadSponsoredAdvertiser()
                loadSponsoredRotation()
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isSponsoredLoading = false,
                        sponsoredMessage = error.message ?: "O pagamento ainda não foi confirmado.",
                    )
                }
            }
            onResult(result)
        }
    }

    fun recordSponsoredEvent(campaignId: String, eventType: String) {
        viewModelScope.launch { repository.recordSponsoredEvent(campaignId, eventType) }
    }

    fun loadSponsoredAdmin() {
        if (!_uiState.value.isAdmin) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSponsoredLoading = true, sponsoredMessage = null) }
            repository.loadSponsoredAdmin()
                .onSuccess { response ->
                    _uiState.update {
                        it.copy(
                            isSponsoredLoading = false,
                            sponsoredPlans = response.plans,
                            sponsoredSettings = response.settings,
                            sponsoredAdminCampaigns = response.campaigns,
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isSponsoredLoading = false,
                            sponsoredMessage = error.message ?: "Não foi possível carregar as campanhas.",
                        )
                    }
                }
        }
    }

    fun adminSponsoredAction(request: SponsoredRequest) {
        if (!_uiState.value.isAdmin) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSponsoredLoading = true, sponsoredMessage = "Salvando alteração…") }
            repository.adminSponsoredAction(request)
                .onSuccess { response ->
                    _uiState.update {
                        it.copy(
                            isSponsoredLoading = false,
                            sponsoredMessage = response.message ?: "Alteração salva.",
                        )
                    }
                    loadSponsoredAdmin()
                    loadSponsoredRotation()
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isSponsoredLoading = false,
                            sponsoredMessage = error.message ?: "A alteração foi rejeitada.",
                        )
                    }
                }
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

    fun prepareVideoComposer() {
        val userId = _uiState.value.user?.id ?: return
        viewModelScope.launch {
            val (products, draft) = coroutineScope {
                val productsRequest = async { repository.loadComposerProducts(userId, limit = 100) }
                val draftRequest = async { repository.loadVideoDraft(userId) }
                productsRequest.await() to draftRequest.await()
            }
            _uiState.update { state ->
                val restoreDraft = draft != null && state.uploadedVideoUrl.isNullOrBlank()
                state.copy(
                    composerProducts = products,
                    uploadedVideoUrl = if (restoreDraft) draft?.videoUrl else state.uploadedVideoUrl,
                    uploadedVideoPath = if (restoreDraft) draft?.videoPath else state.uploadedVideoPath,
                    uploadedImageUrl = if (restoreDraft) draft?.imageUrl else state.uploadedImageUrl,
                    uploadedImagePath = if (restoreDraft) draft?.imagePath else state.uploadedImagePath,
                    videoDraftDescription = if (restoreDraft) draft?.description.orEmpty() else state.videoDraftDescription,
                    videoDraftProductId = if (restoreDraft) draft?.productId else state.videoDraftProductId,
                    videoDraftSavedAt = if (restoreDraft) draft?.savedAt else state.videoDraftSavedAt,
                )
            }
        }
    }

    fun saveVideoDraft(description: String, productId: String?): Boolean {
        val snapshot = _uiState.value
        val userId = snapshot.user?.id ?: return false
        val videoUrl = snapshot.uploadedVideoUrl ?: return false
        val savedAt = Instant.now().toString()
        val saved = repository.saveVideoDraft(
            userId,
            VideoDraftSnapshot(
                videoUrl = videoUrl,
                videoPath = snapshot.uploadedVideoPath,
                imageUrl = snapshot.uploadedImageUrl,
                imagePath = snapshot.uploadedImagePath,
                description = description.trim(),
                productId = productId,
                savedAt = savedAt,
            ),
        )
        _uiState.update {
            it.copy(
                videoDraftDescription = if (saved) description.trim() else it.videoDraftDescription,
                videoDraftProductId = if (saved) productId else it.videoDraftProductId,
                videoDraftSavedAt = if (saved) savedAt else it.videoDraftSavedAt,
                publishMessage = if (saved) "Rascunho salvo neste aparelho." else "Não foi possível salvar o rascunho.",
            )
        }
        return saved
    }

    fun publishVideo(description: String, product: Product? = null) {
        val snapshot = _uiState.value
        val userId = snapshot.user?.id ?: return
        val videoUrl = snapshot.uploadedVideoUrl ?: return
        if (snapshot.isUploading) return
        val thumbnailUrl = snapshot.uploadedImageUrl
        // Atualização síncrona impede dois toques antes da coroutine iniciar.
        _uiState.update { it.copy(isUploading = true, publishMessage = null) }
        viewModelScope.launch {
            val result = repository.publishVideo(
                SocialVideoInsert(
                    userId,
                    videoUrl,
                    description.trim().ifBlank { null },
                    product?.id?.takeIf { product.source == "catalog" },
                    product?.affiliateUrl,
                    product?.title,
                    product?.price,
                    product?.imageUrl,
                    thumbnailUrl,
                ),
            )
            val publishedVideoId = result.getOrNull()
            val published = publishedVideoId != null
            val nextFeedVisitToken = if (published) repository.nextVideoFeedVisitToken() else null
            if (published) repository.clearVideoDraft(userId)
            _uiState.update {
                it.copy(
                    isUploading = false,
                    publishMessage = if (published) {
                        "Publicação criada."
                    } else {
                        result.exceptionOrNull()?.message ?: "Não foi possível criar a publicação."
                    },
                    lastPublishedVideoId = publishedVideoId ?: it.lastPublishedVideoId,
                    videoFeedVisitToken = nextFeedVisitToken ?: it.videoFeedVisitToken,
                    uploadedVideoUrl = if (published) null else it.uploadedVideoUrl,
                    uploadedVideoPath = if (published) null else it.uploadedVideoPath,
                    uploadedImageUrl = if (published) null else it.uploadedImageUrl,
                    uploadedImagePath = if (published) null else it.uploadedImagePath,
                    uploadUrl = if (published) null else it.uploadUrl,
                    videoDraftDescription = if (published) "" else it.videoDraftDescription,
                    videoDraftProductId = if (published) null else it.videoDraftProductId,
                    videoDraftSavedAt = if (published) null else it.videoDraftSavedAt,
                )
            }
            if (published) refresh()
            if (published) loadSocialProfile(userId)
        }
    }

    fun uploadMedia(bucket: String, path: String, uri: Uri, contentType: String, mediaType: String) {
        mediaUploadJob?.cancel()
        activeUploadTarget = bucket to path
        mediaUploadJob = viewModelScope.launch {
            _uiState.update { it.copy(isUploading = true, uploadUrl = null, publishMessage = null) }
            try {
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

    fun beginVideoFeedVisit() {
        val nextFeedVisitToken = repository.nextVideoFeedVisitToken()
        _uiState.update {
            it.copy(
                lastPublishedVideoId = null,
                videoFeedVisitToken = nextFeedVisitToken,
            )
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
        val snapshot = _uiState.value
        val path = snapshot.uploadedVideoPath
        snapshot.user?.id?.let(repository::clearVideoDraft)
        _uiState.update {
            it.copy(
                uploadedVideoUrl = null,
                uploadedVideoPath = null,
                uploadUrl = null,
                videoDraftDescription = "",
                videoDraftProductId = null,
                videoDraftSavedAt = null,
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
        socialProfileLoadJob?.cancel()
        socialProfileLoadJob = null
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
                    points = null,
                    pointTransactions = emptyList(),
                    authMessage = null,
                    accountMessage = null,
                    publishMessage = null,
                    billingMessage = null,
                    liveMessage = null,
                    activeLive = null,
                    adminData = null,
                    adminBannerMediaUrl = null,
                    adminBannerMediaType = "image",
                    isAdminBannerUploading = false,
                    isAdminBannerSaving = false,
                    adminBannerMessage = null,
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

    fun clearPublishMessage() {
        _uiState.update { it.copy(publishMessage = null) }
    }

    fun clearMessage() { _uiState.update { it.copy(authMessage = null, error = null) } }

    fun clearModerationMessage() {
        _uiState.update { it.copy(moderationMessage = null) }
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
    val isAdmin: Boolean,
    val effectiveTier: Int,
    val profile: Profile?,
    val favoriteIds: Set<String>,
    val likedVideoIds: Set<String>,
    val savedVideoIds: Set<String>,
    val points: PointBalance?,
    val pointTransactions: List<PointTransaction>,
)

private inline fun List<SocialVideo>.updateVideo(
    videoId: String,
    transform: (SocialVideo) -> SocialVideo,
): List<SocialVideo> = map { video -> if (video.id == videoId) transform(video) else video }
