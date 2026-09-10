package com.afilishop.app.data

import com.afilishop.app.model.AuthSession
import com.afilishop.app.model.AuthUser
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.*
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class AuthRequestsTest {
    private fun client(handler: MockRequestHandler) = HttpClient(MockEngine { handler(it) }) {
        install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
    }
    private val headers = headersOf(HttpHeaders.ContentType, "application/json")
    @Test fun emailConfirmationDoesNotRequireAnAccessToken() = runBlocking {
        val client = client { respond("""{"id":"u","email":"user@example.test"}""", headers = headers) }
        assertNull(AuthRequests(client, "https://example.test", "key").signUp("user@example.test", "password", "User"))
        client.close()
    }
    @Test fun passwordLoginReturnsTheServerSession() = runBlocking {
        val client = client { request ->
            assertEquals("password", request.url.parameters["grant_type"])
            respond("""{"access_token":"access","refresh_token":"refresh","user":{"id":"u"}}""", headers = headers)
        }
        assertEquals("refresh", AuthRequests(client, "https://example.test", "key").signIn(" user@example.test ", "password").refreshToken)
        client.close()
    }
    @Test fun invalidCredentialsGiveAnActionableMessage() = runBlocking {
        val client = client { respond("""{"error_code":"invalid_credentials"}""", HttpStatusCode.BadRequest, headers) }
        val error = runCatching { AuthRequests(client, "https://example.test", "key").signIn("u", "bad") }.exceptionOrNull()
        assertTrue(error?.message.orEmpty().contains("e-mail e a senha"))
        client.close()
    }
    @Test fun outageDoesNotRefreshOrEraseASession() = runBlocking {
        var calls = 0
        val client = client { calls++; respond("{}", HttpStatusCode.ServiceUnavailable, headers) }
        val original = AuthSession("access", "refresh", user = AuthUser("u"))
        assertEquals(original, AuthRequests(client, "https://example.test", "key").synchronize(original))
        assertEquals(1, calls)
        client.close()
    }
    @Test fun expiredAccessTokenUsesRefreshToken() = runBlocking {
        var calls = 0
        val client = client { request ->
            calls++
            if (calls == 1) respond("{}", HttpStatusCode.Unauthorized, headers)
            else {
                assertEquals("refresh_token", request.url.parameters["grant_type"])
                respond("""{"access_token":"new","refresh_token":"rotated","user":{"id":"u"}}""", headers = headers)
            }
        }
        assertEquals("rotated", AuthRequests(client, "https://example.test", "key").synchronize(AuthSession("expired", "refresh", user = AuthUser("u"))).refreshToken)
        client.close()
    }
    @Test fun passwordUpdateUsesPutWithSession() = runBlocking {
        val client = client { request ->
            assertEquals(HttpMethod.Put, request.method)
            assertEquals("Bearer session", request.headers[HttpHeaders.Authorization])
            respond("{}", headers = headers)
        }
        assertTrue(AuthRequests(client, "https://example.test", "key").updatePassword("session", "new-password"))
        client.close()
    }
}
