package com.afilishop.app.data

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
) {
    suspend fun set(table: String, userId: String, videoId: String, enabled: Boolean, accessToken: String): Boolean {
        require(table == "video_likes" || table == "video_saves")
        require(userId.isNotBlank() && videoId.isNotBlank() && accessToken.isNotBlank())
        val action = if (table == "video_likes") "a curtida" else "o salvamento"
        try {
            val endpoint = "$baseUrl/rest/v1/$table"
            val response = if (enabled) {
                client.post(endpoint) {
                    header("apikey", publicKey)
                    bearerAuth(accessToken)
                    header("Content-Type", "application/json")
                    // DO NOTHING preserves the existing row; no UPDATE permission is needed.
                    header("Prefer", "resolution=ignore-duplicates,return=minimal")
                    url.parameters.append("on_conflict", "video_id,user_id")
                    setBody(Json.encodeToString(mapOf("video_id" to videoId, "user_id" to userId)))
                }
            } else {
                client.delete(endpoint) {
                    header("apikey", publicKey)
                    bearerAuth(accessToken)
                    header("Prefer", "return=minimal")
                    url.parameters.append("video_id", "eq.$videoId")
                    url.parameters.append("user_id", "eq.$userId")
                }
            }
            checkResponse(response, action)
            val confirmation = client.get(endpoint) {
                header("apikey", publicKey)
                bearerAuth(accessToken)
                url.parameters.append("select", "video_id")
                url.parameters.append("video_id", "eq.$videoId")
                url.parameters.append("user_id", "eq.$userId")
                url.parameters.append("limit", "1")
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
