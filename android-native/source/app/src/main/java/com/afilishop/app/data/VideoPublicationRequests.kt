package com.afilishop.app.data

import com.afilishop.app.model.SocialVideo
import com.afilishop.app.model.SocialVideoInsert
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.*

internal class VideoPublicationRequests(private val client: HttpClient, private val base: String, private val key: String) {
    suspend fun find(id: String, owner: String, token: String): SocialVideo? {
        val response = client.get("$base/rest/v1/social_videos") {
            header("apikey", key); bearerAuth(token)
            parameter("id", "eq.$id"); parameter("user_id", "eq.$owner")
            parameter("select", "*"); parameter("limit", "1")
        }
        check(response.status.value in 200..299) { "Não foi possível consultar a publicação." }
        return response.body<List<SocialVideo>>().singleOrNull()
    }

    suspend fun publish(request: SocialVideoInsert, token: String): SocialVideo {
        val id = requireNotNull(request.id)
        val response = client.post("$base/rest/v1/social_videos") {
            header("apikey", key); bearerAuth(token); header("Content-Type", "application/json")
            header("Prefer", "resolution=ignore-duplicates,return=minimal")
            parameter("on_conflict", "id")
            setBody(request)
        }
        check(response.status.value in 200..299 || response.status.value == 409) { "Não foi possível confirmar a publicação." }
        return find(id, request.userId, token) ?: error("A publicação ainda não foi confirmada pelo servidor.")
    }
}
