package com.afilishop.app.data

import com.afilishop.app.model.AuthSession
import com.afilishop.app.model.AuthUser
import com.afilishop.app.model.RefreshTokenRequest
import com.afilishop.app.model.SignInRequest
import com.afilishop.app.model.SignUpRequest
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal class AuthRequests(private val client: HttpClient, private val base: String, private val key: String) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun signIn(email: String, password: String): AuthSession {
        val response = client.post("$base/auth/v1/token?grant_type=password") {
            header("apikey", key); header("Content-Type", "application/json")
            setBody(SignInRequest(email.trim(), password))
        }
        if (response.status.value !in 200..299) error(authError(response.status.value, response.bodyAsText()))
        return response.body<AuthSession>().also { check(it.user != null && it.accessToken.isNotBlank()) { "Não foi possível validar a sessão." } }
    }

    suspend fun signUp(email: String, password: String, name: String): AuthSession? {
        val response = client.post("$base/auth/v1/signup") {
            header("apikey", key); header("Content-Type", "application/json")
            setBody(SignUpRequest(email.trim(), password, mapOf("display_name" to name.trim())))
        }
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) error(authError(response.status.value, body))
        val payload = json.parseToJsonElement(body).jsonObject
        // Supabase returns a user without tokens when email confirmation is enabled.
        if (payload["access_token"]?.jsonPrimitive?.contentOrNull.isNullOrBlank()) return null
        return json.decodeFromString<AuthSession>(body)
    }

    suspend fun synchronize(current: AuthSession): AuthSession {
        try {
            val response = client.get("$base/auth/v1/user") {
                header("apikey", key); bearerAuth(current.accessToken)
            }
            if (response.status.value in 200..299) return current.copy(user = response.body<AuthUser>())
            if (response.status.value !in setOf(401, 403) || current.refreshToken.isNullOrBlank()) return current
            val refreshed = client.post("$base/auth/v1/token?grant_type=refresh_token") {
                header("apikey", key); header("Content-Type", "application/json")
                setBody(RefreshTokenRequest(current.refreshToken))
            }
            // A temporary outage must not erase the persisted session.
            if (refreshed.status.value !in 200..299) return current
            return refreshed.body<AuthSession>().let {
                check(it.accessToken.isNotBlank()) { "A sessão renovada não trouxe um token válido." }
                it.copy(
                    refreshToken = it.refreshToken ?: current.refreshToken,
                    user = it.user ?: current.user,
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return current
        }
    }

    suspend fun updatePassword(token: String, password: String): Boolean {
        val response = client.put("$base/auth/v1/user") {
            header("apikey", key); bearerAuth(token); header("Content-Type", "application/json")
            setBody(mapOf("password" to password))
        }
        return response.status.value in 200..299
    }

    private fun authError(status: Int, body: String): String {
        val code = runCatching { json.parseToJsonElement(body).jsonObject["error_code"]?.jsonPrimitive?.contentOrNull }.getOrNull()
        return when {
            code == "email_not_confirmed" -> "Confirme seu e-mail antes de entrar."
            code == "invalid_credentials" || status == 400 -> "Confira o e-mail e a senha informados."
            status == 429 -> "Muitas tentativas. Aguarde um pouco e tente novamente."
            else -> "Não foi possível acessar sua conta agora. Tente novamente."
        }
    }
}
