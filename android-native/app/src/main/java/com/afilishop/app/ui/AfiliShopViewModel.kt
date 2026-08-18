package com.afilishop.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.afilishop.app.data.AfiliShopRepository
import com.afilishop.app.model.AuthUser
import com.afilishop.app.model.ChatMessage
import com.afilishop.app.model.Conversation
import com.afilishop.app.model.LiveGift
import com.afilishop.app.model.LiveRoom
import com.afilishop.app.model.NotificationItem
import com.afilishop.app.model.UserSubscription
import com.afilishop.app.model.HomePayload
import com.afilishop.app.model.Product
import com.afilishop.app.model.SocialVideo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AfiliShopUiState(
    val isLoading: Boolean = true,
    val isSearching: Boolean = false,
    val home: HomePayload = HomePayload(),
    val videos: List<SocialVideo> = emptyList(),
    val selectedProduct: Product? = null,
    val query: String = "",
    val user: AuthUser? = null,
    val error: String? = null,
    val authMessage: String? = null,
    val notifications: List<NotificationItem> = emptyList(),
    val conversations: List<Conversation> = emptyList(),
    val messages: List<ChatMessage> = emptyList(),
    val liveRooms: List<LiveRoom> = emptyList(),
    val liveGifts: List<LiveGift> = emptyList(),
    val subscription: UserSubscription? = null,
    val uploadUrl: String? = null,
    val isUploading: Boolean = false,
    val billingMessage: String? = null,
    val isAdmin: Boolean = false
)

class AfiliShopViewModel(private val repository: AfiliShopRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(AfiliShopUiState())
    val uiState: StateFlow<AfiliShopUiState> = _uiState.asStateFlow()

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val home = repository.loadHome()
            val videos = repository.loadVideos()
            _uiState.update { it.copy(isLoading = false, home = home, videos = videos) }
        }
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
                onSuccess()
            }.onFailure { error -> _uiState.update { it.copy(isLoading = false, authMessage = error.message) } }
        }
    }

    fun loadAccountData() {
        val userId = _uiState.value.user?.id ?: return
        viewModelScope.launch {
            val notifications = repository.loadNotifications(userId)
            val conversations = repository.listConversations(userId)
            val subscription = repository.loadSubscription(userId)
            val isAdmin = repository.isAdmin(userId)
            _uiState.update { it.copy(notifications = notifications, conversations = conversations, subscription = subscription, isAdmin = isAdmin) }
        }
    }

    fun registerPushToken(token: String) {
        val userId = _uiState.value.user?.id ?: return
        viewModelScope.launch { repository.registerPushToken(userId, token) }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch {
            if (repository.markNotificationRead(id)) _uiState.update { state -> state.copy(notifications = state.notifications.map { if (it.id == id) it.copy(isRead = true) else it }) }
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

    fun loadLives() {
        viewModelScope.launch {
            val rooms = repository.listLiveRooms()
            val gifts = repository.listLiveGifts()
            _uiState.update { it.copy(liveRooms = rooms, liveGifts = gifts) }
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

    fun uploadMedia(bucket: String, path: String, bytes: ByteArray, contentType: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isUploading = true, uploadUrl = null) }
            val url = repository.uploadObject(bucket, path, bytes, contentType)
            _uiState.update { it.copy(isUploading = false, uploadUrl = url) }
        }
    }

    fun signOut() {
        repository.signOut()
        _uiState.update { it.copy(user = null, authMessage = null, billingMessage = null, isAdmin = false, notifications = emptyList(), conversations = emptyList(), messages = emptyList(), subscription = null) }
    }

    fun clearMessage() { _uiState.update { it.copy(authMessage = null, error = null) } }
}
