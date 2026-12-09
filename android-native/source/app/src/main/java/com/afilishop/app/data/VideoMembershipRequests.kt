package com.afilishop.app.data

import com.afilishop.app.model.AuthSession
import io.ktor.client.HttpClient
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Writes an explicit desired state and confirms it, including idempotent retries. */
internal class VideoMembershipRequests(
    private val client: HttpClient,
    private val baseUrl: String,
    private val publicKey: String,
    private val refreshSession: (suspend (String?) -> Result<AuthSession>)? = null,
) {
    suspend fun set(table: String, userId: String, videoId: String, enabled: Boolean, accessToken: String): Boolean {
        require(table in setOf("video_likes", "video_saves", "video_reposts"))
        require(userId.isNotBlank() && videoId.isNotBlank() && accessToken.isNotBlank())
        val action = when (table) { "video_likes" -> "a curtida"; "video_reposts" -> "a republicação"; else -> "o salvamento" }
        var currentToken = accessToken
        suspend fun authorized(request: suspend (String?) -> HttpResponse): HttpResponse {
            val refresh = refreshSession ?: return request(currentToken)
            return requestWithSessionRefresh(currentToken, request) { staleToken ->
                refresh(staleToken).onSuccess { currentToken = it.accessToken }
            }
        }
        try {
            val endpoint = "$baseUrl/rest/v1/$table"
            val response = authorized { token ->
                if (enabled) {
                    client.post(endpoint) {
                        header("apikey", publicKey)
                        bearerAuth(requireNotNull(token))
                        header("Content-Type", "application/json")
                        // DO NOTHING preserves the row without requiring UPDATE permission.
                        header("Prefer", "resolution=ignore-duplicates,return=minimal")
                        url.parameters.append("on_conflict", "video_id,user_id")
                        setBody(Json.encodeToString(mapOf("video_id" to videoId, "user_id" to userId)))
                    }
                } else {
                    client.delete(endpoint) {
                        header("apikey", publicKey)
                        bearerAuth(requireNotNull(token))
                        header("Prefer", "return=minimal")
                        url.parameters.append("video_id", "eq.$videoId")
                        url.parameters.append("user_id", "eq.$userId")
                    }
                }
            }
            checkResponse(response, action)
            val confirmation = authorized { token ->
                client.get(endpoint) {
                    header("apikey", publicKey)
                    bearerAuth(requireNotNull(token))
                    url.parameters.append("select", "video_id")
                    url.parameters.append("video_id", "eq.$videoId")
                    url.parameters.append("user_id", "eq.$userId")
                    url.parameters.append("limit", "1")
                }
            }
            checkResponse(confirmation, action)
            val persisted = Json.parseToJsonElement(confirmation.bodyAsText()).jsonArray.any {
                it.jsonObject["video_id"]?.jsonPrimitive?.content == videoId
            }
            if (persisted != enabled) {
                throw VideoMembershipException("O servidor não confirmou $action. Tente novamente.", "STATE_NOT_CONFIRMED")
            }
            return persisted
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: VideoMembershipException) {
            throw failure
        } catch (failure: BackendFailure) {
            throw VideoMembershipException(failure.message.orEmpty(), failure.code ?: "AUTHENTICATION", failure)
        } catch (failure: Exception) {
            throw VideoMembershipException("Não foi possível confirmar $action. Verifique a conexão e tente novamente.", "CONNECTION", failure)
        }
    }

    private suspend fun checkResponse(response: HttpResponse, action: String) {
        if (response.status.value in 200..299) return
        val code = runCatching {
            Json.parseToJsonElement(response.bodyAsText()).jsonObject["code"]?.jsonPrimitive?.content
        }.getOrNull()?.takeIf { it.matches(Regex("[A-Z0-9]{3,24}")) } ?: "HTTP_${response.status.value}"
        val message = if (response.status.value == 401) {
            "Sua sessão expirou. Entre novamente para continuar."
        } else {
            "O servidor não conseguiu registrar $action. Código: $code."
        }
        throw VideoMembershipException(message, code)
    }
}

internal class VideoMembershipException(message: String, val code: String, cause: Throwable? = null) :
    IllegalStateException(message, cause)
