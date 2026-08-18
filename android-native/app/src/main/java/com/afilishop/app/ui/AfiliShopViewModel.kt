package com.afilishop.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.afilishop.app.data.AfiliShopRepository
import com.afilishop.app.model.AuthUser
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
    val authMessage: String? = null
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
                onSuccess()
            }.onFailure { error -> _uiState.update { it.copy(isLoading = false, authMessage = error.message) } }
        }
    }

    fun signUp(email: String, password: String, name: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, authMessage = null) }
            repository.signUp(email, password, name).onSuccess { session ->
                _uiState.update { it.copy(isLoading = false, user = session?.user, authMessage = "Conta criada. Verifique seu e-mail se solicitado.") }
                onSuccess()
            }.onFailure { error -> _uiState.update { it.copy(isLoading = false, authMessage = error.message) } }
        }
    }

    fun signOut() {
        repository.signOut()
        _uiState.update { it.copy(user = null, authMessage = null) }
    }

    fun clearMessage() { _uiState.update { it.copy(authMessage = null, error = null) } }
}
