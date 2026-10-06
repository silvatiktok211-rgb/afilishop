package com.afilishop.app.security

sealed interface StartupSecurityResult {
    data object Checking : StartupSecurityResult
    data object Allowed : StartupSecurityResult
    data class Blocked(val message: String) : StartupSecurityResult
    data class Retryable(val message: String) : StartupSecurityResult
}

interface StartupSecurityVerifier {
    fun warmUp() = Unit
    suspend fun verify(): StartupSecurityResult
}
