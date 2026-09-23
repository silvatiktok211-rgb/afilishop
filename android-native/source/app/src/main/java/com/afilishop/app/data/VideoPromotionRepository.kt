package com.afilishop.app.data

import android.content.Context
import com.afilishop.app.BuildConfig
import com.afilishop.app.model.PromotionCreateReply
import com.afilishop.app.model.PromotionEventReply
import com.afilishop.app.model.PromotionFeedReply
import com.afilishop.app.model.PromotionOwnerReply
import com.afilishop.app.model.PromotionRequest
import com.afilishop.app.model.PromotionRewardReply
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.serialization.kotlinx.json.json
import java.util.UUID
import kotlinx.serialization.json.Json

class PromotionFailure(message: String, val retryable: Boolean = true) : Exception(message)

class VideoPromotionRepository(context: Context) {
    private val appContext = context.applicationContext
    private val sessionStore = SessionStore(appContext)
    private val prefs = appContext.getSharedPreferences("video_promotion_viewer", Context.MODE_PRIVATE)
    private val endpoint = "${BuildConfig.API_BASE_URL.trimEnd('/')}/api/mobile/promotions"
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val client = HttpClient(Android) {
        install(ContentNegotiation) { json(json) }
        install(HttpTimeout) {
            requestTimeoutMillis = 20_000
            connectTimeoutMillis = 10_000
            socketTimeoutMillis = 20_000
        }
        expectSuccess = false
    }

    private fun accessToken(): String =
        requireNotNull(sessionStore.read()?.accessToken) { "Entre na sua conta para continuar." }

    fun viewerKey(): String {
        prefs.getString("viewer_key", null)?.let { return it }
        val value = UUID.randomUUID().toString()
        check(prefs.edit().putString("viewer_key", value).commit())
        return value
    }

    suspend fun feed(): PromotionFeedReply {
        val response = client.get(endpoint) { url.parameters.append("feed", "true") }
        if (response.status.value !in 200..299) return PromotionFeedReply()
        return response.body()
    }

    suspend fun owner(): PromotionOwnerReply {
        val response = client.get(endpoint) { bearerAuth(accessToken()) }
        val reply = response.body<PromotionOwnerReply>()
        if (response.status.value !in 200..299 || !reply.ok) {
            throw PromotionFailure(
                reply.message ?: "Não foi possível carregar seus impulsionamentos.",
                reply.retryable,
            )
        }
        return reply
    }

    suspend fun create(
        videoId: String,
        objective: String,
        durationDays: Int,
        costPoints: Int,
        requestId: String,
    ): PromotionCreateReply {
        val response = client.post(endpoint) {
            bearerAuth(accessToken())
            header("Content-Type", "application/json")
            setBody(
                PromotionRequest(
                    action = "create",
                    requestId = requestId,
                    videoId = videoId,
                    objective = objective,
                    durationDays = durationDays,
                    costPoints = costPoints,
                ),
            )
        }
        val reply = response.body<PromotionCreateReply>()
        if (response.status.value !in 200..299 || !reply.ok || reply.campaign == null) {
            throw PromotionFailure(
                reply.message ?: "Não foi possível iniciar o impulsionamento.",
                reply.retryable,
            )
        }
        return reply
    }

    suspend fun rewardView(videoId: String): PromotionRewardReply {
        val response = client.post(endpoint) {
            bearerAuth(accessToken())
            header("Content-Type", "application/json")
            setBody(PromotionRequest(action = "reward_view", videoId = videoId))
        }
        if (response.status.value !in 200..299) return PromotionRewardReply()
        return response.body()
    }

    suspend fun recordEvent(campaignId: String, event: String): Boolean {
        val response = client.post(endpoint) {
            header("Content-Type", "application/json")
            setBody(
                PromotionRequest(
                    action = "event",
                    campaignId = campaignId,
                    viewerKey = viewerKey(),
                    event = event,
                ),
            )
        }
        if (response.status.value !in 200..299) return false
        return runCatching { response.body<PromotionEventReply>().counted }.getOrDefault(false)
    }

    fun close() = client.close()
}
