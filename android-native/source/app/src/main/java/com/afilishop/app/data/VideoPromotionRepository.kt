package com.afilishop.app.data

import android.content.Context
import com.afilishop.app.BuildConfig
import com.afilishop.app.model.PointBalance
import com.afilishop.app.model.PromotionCreateReply
import com.afilishop.app.model.PromotionCreateResult
import com.afilishop.app.model.PromotionFeedItem
import com.afilishop.app.model.PromotionFeedReply
import com.afilishop.app.model.PromotionOwnerReply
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
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class PromotionFailure(message: String, val retryable: Boolean = true) : Exception(message)

class VideoPromotionRepository(context: Context) {
    private val appContext = context.applicationContext
    private val sessionStore = SessionStore(appContext)
    private val prefs = appContext.getSharedPreferences("video_promotion_viewer", Context.MODE_PRIVATE)
    private val supabaseUrl = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val anonKey = BuildConfig.SUPABASE_ANON_KEY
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

    private suspend fun accessToken(): String =
        requireNotNull(sessionStore.read()?.accessToken) { "Entre na sua conta para continuar." }

    private fun rpcUrl(name: String): String = "$supabaseUrl/rest/v1/rpc/$name"

    private fun io.ktor.client.request.HttpRequestBuilder.publicSupabaseAuth() {
        header("apikey", anonKey)
        bearerAuth(anonKey)
        header("Content-Type", "application/json")
    }

    private fun io.ktor.client.request.HttpRequestBuilder.userSupabaseAuth(token: String) {
        header("apikey", anonKey)
        bearerAuth(token)
        header("Content-Type", "application/json")
    }

    fun viewerKey(): String {
        prefs.getString("viewer_key", null)?.let { return it }
        val value = UUID.randomUUID().toString()
        check(prefs.edit().putString("viewer_key", value).commit())
        return value
    }

    suspend fun feed(): PromotionFeedReply {
        if (supabaseUrl.isBlank() || anonKey.isBlank()) return PromotionFeedReply()
        val response = client.post(rpcUrl("native_active_point_video_promotions")) {
            publicSupabaseAuth()
            setBody(buildJsonObject { put("_limit", 8) })
        }
        if (response.status.value !in 200..299) return PromotionFeedReply()
        return PromotionFeedReply(ok = true, items = response.body<List<PromotionFeedItem>>())
    }

    suspend fun owner(): PromotionOwnerReply {
        val session = sessionStore.read()
            ?: throw PromotionFailure("Entre na sua conta para continuar.", false)
        val token = session.accessToken
        val response = client.post(rpcUrl("native_owner_point_video_promotions")) {
            userSupabaseAuth(token)
            setBody(buildJsonObject {})
        }
        if (response.status.value in 200..299) {
            return response.body<PromotionOwnerReply>().also {
                if (!it.ok) {
                    throw PromotionFailure(
                        it.message ?: "Não foi possível carregar seus impulsionamentos.",
                        it.retryable,
                    )
                }
            }
        }

        // Se a migration de promoções ainda não estiver instalada, a carteira
        // continua mostrando o saldo real já existente em user_points e a UI
        // informa que somente a ativação do servidor está pendente.
        val userId = session.user?.id
        val pointsBalance = if (userId.isNullOrBlank()) {
            0
        } else {
            runCatching {
                val pointsResponse = client.get("$supabaseUrl/rest/v1/user_points") {
                    header("apikey", anonKey)
                    bearerAuth(token)
                    url.parameters.append("select", "balance,updated_at")
                    url.parameters.append("user_id", "eq.$userId")
                    url.parameters.append("limit", "1")
                }
                if (pointsResponse.status.value !in 200..299) 0
                else pointsResponse.body<List<PointBalance>>().firstOrNull()?.balance ?: 0
            }.getOrDefault(0)
        }

        return PromotionOwnerReply(
            ok = true,
            pointsBalance = pointsBalance,
            firstBoostOfferAvailable = false,
            campaigns = emptyList(),
            retryable = false,
            message = "O impulsionamento ainda precisa ser ativado no servidor do AfiliShop.",
            backendReady = false,
        )
    }

    suspend fun create(
        videoId: String,
        objective: String,
        durationDays: Int,
        costPoints: Int,
        requestId: String,
    ): PromotionCreateReply {
        val token = accessToken()
        val response = client.post(rpcUrl("native_create_point_video_promotion")) {
            userSupabaseAuth(token)
            setBody(
                buildJsonObject {
                    put("_request_id", requestId)
                    put("_video_id", videoId)
                    put("_objective", objective)
                    put("_duration_days", durationDays)
                    put("_cost_points", costPoints)
                },
            )
        }
        if (response.status.value !in 200..299) {
            val backendMissing = response.status.value == 404 || response.status.value == 400
            throw PromotionFailure(
                if (backendMissing) {
                    "O servidor de impulsionamento ainda não está ativado para este projeto."
                } else {
                    "Não foi possível iniciar o impulsionamento."
                },
                response.status.value >= 500,
            )
        }
        val campaign = response.body<PromotionCreateResult>()
        return PromotionCreateReply(ok = true, campaign = campaign)
    }

    suspend fun rewardView(videoId: String): PromotionRewardReply {
        val token = accessToken()
        val response = client.post(rpcUrl("native_reward_video_watch")) {
            userSupabaseAuth(token)
            setBody(buildJsonObject { put("_video_id", videoId) })
        }
        if (response.status.value !in 200..299) return PromotionRewardReply()
        return response.body()
    }

    suspend fun recordEvent(campaignId: String, event: String): Boolean {
        val response = client.post(rpcUrl("native_record_point_promotion_event")) {
            publicSupabaseAuth()
            setBody(
                buildJsonObject {
                    put("_campaign_id", campaignId)
                    put("_viewer_key", viewerKey())
                    put("_event_type", event)
                },
            )
        }
        if (response.status.value !in 200..299) return false
        return runCatching { response.body<Boolean>() }.getOrDefault(false)
    }

    fun close() = client.close()
}
