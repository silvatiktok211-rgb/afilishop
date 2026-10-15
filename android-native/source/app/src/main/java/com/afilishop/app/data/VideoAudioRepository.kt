package com.afilishop.app.data

import com.afilishop.app.BuildConfig
import com.afilishop.app.model.SocialVideo
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.*
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap

/** Read-only public sound usages, with shared refresh windows and stale content on failure. */
class VideoAudioRepository {
    private val client = HttpClient(OkHttp) {
        engine { config { dns(AfiliShopDns) } }
        install(HttpTimeout) { requestTimeoutMillis = 15_000; connectTimeoutMillis = 10_000 }
        install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        expectSuccess = false
    }
    fun cachedVideos(soundId: String?): List<SocialVideo> = pages["$soundId:0"]?.second.orEmpty()

    suspend fun videos(soundId: String, offset: Int = 0, refresh: Boolean = false): List<SocialVideo> = lock.withLock {
        require(soundId.matches(Regex("[a-fA-F0-9-]{36}")))
        val key = "$soundId:${offset.coerceAtLeast(0)}"
        val cached = pages[key]
        if (!refresh && cached != null && android.os.SystemClock.elapsedRealtime() - cached.first < 30_000) return@withLock cached.second
        try {
            val response = client.get("${BuildConfig.SUPABASE_URL.trimEnd('/')}/rest/v1/social_videos") {
                header("apikey", BuildConfig.SUPABASE_ANON_KEY)
                if (BuildConfig.SUPABASE_ANON_KEY.startsWith("eyJ")) bearerAuth(BuildConfig.SUPABASE_ANON_KEY)
                url.parameters.append("select", "id,video_url,thumbnail_url,cover_url,user_id,sound_id,views_count,is_active,created_at")
                url.parameters.append("sound_id", "eq.$soundId")
                url.parameters.append("is_active", "eq.true")
                url.parameters.append("order", "created_at.desc,id.desc")
                url.parameters.append("limit", "30")
                url.parameters.append("offset", offset.coerceAtLeast(0).toString())
            }
            check(response.status.value in 200..299) { "Não foi possível carregar os vídeos deste áudio." }
            val rows = response.body<List<SocialVideo>>()
            if (pages.size >= 64) pages.remove(pages.keys.first())
            pages[key] = android.os.SystemClock.elapsedRealtime() to rows
            rows
        } catch (cancelled: CancellationException) { throw cancelled
        } catch (failure: Exception) { cached?.second ?: throw failure }
    }
    fun close() = client.close()
    companion object {
        private val lock = Mutex()
        private val pages = ConcurrentHashMap<String, Pair<Long, List<SocialVideo>>>()
    }
}
