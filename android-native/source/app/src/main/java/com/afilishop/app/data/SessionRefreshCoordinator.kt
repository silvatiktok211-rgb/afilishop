package com.afilishop.app.data

import com.afilishop.app.model.AuthSession
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class SessionRefreshCoordinator {
    private companion object { val mutex = Mutex() }

    suspend fun refresh(
        staleAccessToken: String?,
        currentSession: suspend () -> AuthSession?,
        request: suspend () -> Result<AuthSession>,
    ): Result<AuthSession> = mutex.withLock {
        val current = currentSession()
        if (current != null && current.accessToken != staleAccessToken) Result.success(current)
        else request()
    }
}

internal suspend fun requestWithSessionRefresh(
    token: String?,
    request: suspend (String?) -> HttpResponse,
    refresh: suspend (String?) -> Result<AuthSession>,
): HttpResponse {
    val first = request(token)
    if (first.status.value != 401 || token == null) return first
    first.bodyAsText()
    val renewed = refresh(token).getOrThrow()
    return request(renewed.accessToken)
}

