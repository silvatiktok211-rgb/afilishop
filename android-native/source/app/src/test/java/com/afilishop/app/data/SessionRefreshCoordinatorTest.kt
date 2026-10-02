package com.afilishop.app.data

import com.afilishop.app.model.AuthSession
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class SessionRefreshCoordinatorTest {
    @Test fun concurrentFailuresRotateRefreshTokenOnlyOnce() = runBlocking {
        val coordinator = SessionRefreshCoordinator()
        var current = AuthSession("old-access", "old-refresh")
        var refreshes = 0
        val sessions = List(12) {
            async {
                coordinator.refresh("old-access", { current }) {
                    refreshes++
                    delay(15)
                    Result.success(AuthSession("new-access", "new-refresh").also { current = it })
                }.getOrThrow()
            }
        }.awaitAll()
        assertEquals(1, refreshes)
        assertTrue(sessions.all { it.accessToken == "new-access" && it.refreshToken == "new-refresh" })
    }

    @Test fun unauthorizedRequestRetriesOnceUsingRenewedSession() = runBlocking {
        val tokens = mutableListOf<String?>()
        var refreshes = 0
        HttpClient(MockEngine { request ->
            tokens += request.headers["Authorization"]
            respond("[]", if (tokens.size == 1) HttpStatusCode.Unauthorized else HttpStatusCode.OK)
        }).use { client ->
            val response = requestWithSessionRefresh("old-access", { token ->
                client.get("https://example.test/favorites") { bearerAuth(token.orEmpty()) }
            }, { stale ->
                assertEquals("old-access", stale)
                refreshes++
                Result.success(AuthSession("new-access", "new-refresh"))
            })
            assertEquals(200, response.status.value)
        }
        assertEquals(listOf("Bearer old-access", "Bearer new-access"), tokens)
        assertEquals(1, refreshes)
    }

    @Test fun permissionsAndOutagesDoNotTriggerTokenRefresh() = runBlocking {
        listOf(HttpStatusCode.Forbidden, HttpStatusCode.ServiceUnavailable).forEach { status ->
            HttpClient(MockEngine { respond("{}", status) }).use { client ->
                val response = requestWithSessionRefresh("access", { client.get("https://example.test/profile") }, {
                    error("Unexpected refresh")
                })
                assertEquals(status, response.status)
            }
        }
    }

    @Test fun refreshFailureDoesNotRetryOrEraseSavedSession() = runBlocking {
        var current = AuthSession("old-access", "saved-refresh")
        val failure = BackendFailure.http(503, "sessão", "{}")
        val result = SessionRefreshCoordinator().refresh("old-access", { current }) { Result.failure(failure) }
        assertSame(failure, result.exceptionOrNull())
        assertEquals("saved-refresh", current.refreshToken)
        var requests = 0
        HttpClient(MockEngine { requests++; respond("{}", HttpStatusCode.Unauthorized) }).use { client ->
            assertSame(failure, runCatching {
                requestWithSessionRefresh("old-access", { client.get("https://example.test/favorites") }, { result })
            }.exceptionOrNull())
        }
        assertEquals(1, requests)
    }
}
