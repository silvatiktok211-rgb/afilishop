package com.afilishop.app.data

import android.content.Context
import android.os.SystemClock
import com.afilishop.app.BuildConfig
import com.afilishop.app.model.ProfileFrameSelection
import com.afilishop.app.model.ProfileFrames
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.add

/** Separate cosmetic API. No changes to profile, chat, feed, auth or startup requests. */
class ProfileFrameRepository(context: Context) {
    private val sessionStore = SessionStore(context.applicationContext)
    private val baseUrl = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val apiKey = BuildConfig.SUPABASE_ANON_KEY
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val requestMutex = Mutex()
    private val pending = linkedSetOf<String>()
    private val loadedAt = mutableMapOf<String, Long>()
    private var flushJob: Job? = null
    private var retryAfter = 0L
    private var unavailable = false
    private val _selections = MutableStateFlow<Map<String, ProfileFrameSelection>>(emptyMap())
    val selections = _selections.asStateFlow()
    private val client = HttpClient(Android) {
        install(HttpTimeout) { requestTimeoutMillis = 8_000; connectTimeoutMillis = 5_000 }
        install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true; explicitNulls = true }) }
        expectSuccess = false
    }

    fun observe(userId: String?) = selections.map { it[userId] }.distinctUntilChanged()

    /** Coalesces avatars composed in the same frame into batches, never polling. */
    fun request(userId: String?) {
        if (!validId(userId) || unavailable || SystemClock.elapsedRealtime() < retryAfter) return
        val id = userId ?: return
        val lastLoad = loadedAt[id]
        if (lastLoad != null && SystemClock.elapsedRealtime() - lastLoad < 300_000) return
        pending += id
        if (flushJob?.isActive == true) return
        flushJob = scope.launch {
            delay(40)
            while (pending.isNotEmpty()) {
                val ids = pending.take(100)
                pending.removeAll(ids.toSet())
                try {
                    fetch(ids)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    retryAfter = SystemClock.elapsedRealtime() + 30_000
                    pending.clear()
                }
            }
        }
    }

    suspend fun refresh(userId: String): ProfileFrameSelection {
        require(validId(userId)) { "Entre na sua conta para escolher uma moldura." }
        recordActivity(userId)
        return fetch(listOf(userId))[userId]
            ?: error("Não foi possível carregar as molduras deste perfil.")
    }

    private suspend fun recordActivity(userId: String) {
        val session = sessionStore.read() ?: return
        if (session.user?.id != userId) return
        runCatching {
            client.post("$baseUrl/rest/v1/rpc/app_activity") {
                header("apikey", apiKey)
                header("Content-Type", "application/json")
                bearerAuth(session.accessToken)
                setBody(emptyMap<String, String>())
            }
        }
    }

    private suspend fun fetch(ids: List<String>): Map<String, ProfileFrameSelection> = requestMutex.withLock {
        checkConfigured()
        val response = client.post("$baseUrl/rest/v1/rpc/profile_frames_get") {
            header("apikey", apiKey)
            header("Content-Type", "application/json")
            // The read endpoint exposes only cosmetic data for already-public profiles.
            setBody(buildJsonObject { putJsonArray("_user_ids") { ids.forEach { add(it) } } })
        }
        if (response.status.value == 404) {
            unavailable = true
            error("As molduras ainda não estão disponíveis. Tente novamente mais tarde.")
        }
        check(response.status.value in 200..299) { "Não foi possível carregar as molduras. Tente novamente." }
        val rows = response.body<List<ProfileFrameSelection>>().filter { it.userId in ids }
        unavailable = false
        retryAfter = 0L
        val now = SystemClock.elapsedRealtime()
        ids.forEach { loadedAt[it] = now }
        _selections.update { current -> (current - ids.toSet()) + rows.associateBy { it.userId } }
        rows.associateBy { it.userId }
    }

    /** Success is shown only after an authenticated, server-validated write. */
    suspend fun select(userId: String, frameId: String?): ProfileFrameSelection = requestMutex.withLock {
        checkConfigured()
        require(frameId == null || ProfileFrames.find(frameId) != null) { "Moldura desconhecida." }
        val session = sessionStore.read()
        check(session?.user?.id == userId && validId(userId)) { "Entre novamente para salvar sua moldura." }
        val response = client.post("$baseUrl/rest/v1/rpc/profile_frame_select") {
            header("apikey", apiKey)
            header("Content-Type", "application/json")
            bearerAuth(session!!.accessToken)
            setBody(buildJsonObject {
                if (frameId == null) put("_frame_id", JsonNull) else put("_frame_id", frameId)
            })
        }
        check(response.status.value in 200..299) {
            when (response.status.value) {
                401 -> "Entre novamente para salvar sua moldura."
                403 -> "Esta moldura não está liberada para o seu nível. Atualize a lista."
                404 -> "As molduras ainda não estão disponíveis. Tente novamente mais tarde."
                else -> "Não foi possível salvar. Sua moldura anterior foi mantida."
            }
        }
        val selection = response.body<List<ProfileFrameSelection>>().singleOrNull()
            ?: error("Não foi possível confirmar a alteração. Atualize a lista.")
        check(selection.userId == userId && selection.selectedFrameId == frameId) {
            "Não foi possível confirmar a alteração. Atualize a lista."
        }
        val saved = checkNotNull(selection)
        _selections.update { it + (userId to saved) }
        loadedAt[userId] = SystemClock.elapsedRealtime()
        unavailable = false
        saved
    }

    private fun checkConfigured() {
        check(baseUrl.isNotBlank() && apiKey.isNotBlank()) { "As molduras ainda não estão disponíveis." }
    }

    fun close() { scope.cancel(); client.close() }

    private fun validId(id: String?): Boolean = id != null &&
        UUID_PATTERN.matches(id)

    private companion object {
        val UUID_PATTERN = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
    }
}
