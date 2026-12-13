package com.afilishop.app.data

import android.content.Context
import com.afilishop.app.BuildConfig
import com.afilishop.app.data.cache.PublicContentCache
import com.afilishop.app.model.Product
import com.afilishop.app.model.Profile
import com.afilishop.app.model.SocialVideo
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.CancellationException
import com.afilishop.app.model.AuthSession
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import java.time.temporal.ChronoUnit

enum class VideoSearchFailureKind { SESSION, SERVER, INVALID_QUERY }
class VideoSearchFailure(val kind: VideoSearchFailureKind) : IllegalStateException(kind.name)

@Serializable
data class VideoTopicCreator(
    val id: String,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val videoCount: Int = 0,
)

@Serializable
data class VideoTopicSearchResult(
    val videos: List<SocialVideo> = emptyList(),
    val creators: List<VideoTopicCreator> = emptyList(),
    val semantic: Boolean = false,
    @kotlinx.serialization.Transient val recentCandidates: List<SocialVideo> = emptyList(),
)

/** The Lovable API embeds a profile without its required Android id. */
internal fun decodeVideoTopicResponse(raw: String): VideoTopicSearchResult {
    val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    val root = json.parseToJsonElement(raw) as JsonObject
    val rows = root["videos"] as? JsonArray ?: error("Resposta de pesquisa inválida")
    val repaired = rows.map { element ->
        val row = element as? JsonObject ?: error("Vídeo inválido")
        val owner = (row["user_id"] as? JsonPrimitive)?.contentOrNull
        val profile = row["profile"] as? JsonObject
        if (profile != null && (profile["id"] as? JsonPrimitive)?.contentOrNull.isNullOrBlank()) {
            JsonObject(row + ("profile" to if (!owner.isNullOrBlank())
                JsonObject(profile + ("id" to JsonPrimitive(owner))) else kotlinx.serialization.json.JsonNull))
        } else row
    }
    return json.decodeFromJsonElement(VideoTopicSearchResult.serializer(), JsonObject(root + ("videos" to JsonArray(repaired))))
}

internal fun videoTopicTerms(query: String): List<String> {
    val words = Regex("[\\p{L}\\p{N}]+").findAll(query.take(120))
        .map { it.value.lowercase(java.util.Locale.ROOT) }.filter { it.length >= 2 }.toList()
    val meaningful = words.filterNot { it in setOf("de", "da", "do", "das", "dos", "em", "um", "uma", "com", "para") }
    return (meaningful.ifEmpty { words }).distinct().take(6)
}

/** Small, safe Portuguese spelling alternatives. No arbitrary PostgREST syntax. */
internal fun videoSearchVariants(term: String): List<String> {
    val plain = java.text.Normalizer.normalize(term, java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").lowercase(java.util.Locale.ROOT)
    if (!plain.matches(Regex("[\\p{L}\\p{N}]+"))) return emptyList()
    val accent = mapOf('a' to "áàâã", 'e' to "éê", 'i' to "í", 'o' to "óôõ", 'u' to "ú", 'c' to "ç")
    val forms = linkedSetOf(term, plain)
    for (i in plain.indices.reversed()) {
        for (letter in accent[plain[i]].orEmpty()) {
            forms.add(plain.replaceRange(i, i + 1, letter.toString()))
        }
    }
    return forms.take(8).flatMap { listOf(it, if (it.endsWith("s") && it.length > 3) it.dropLast(1) else it + "s") }
        .distinct().take(16)
}

/** One insertion, deletion, substitution or adjacent transposition, on bounded tokens. */
internal fun nearVideoSearchPrefix(query: String, token: String): Boolean {
    if (token.startsWith(query)) return true
    if (query.length !in 4..40 || token.length < query.length - 1) return false
    fun withinOne(a: String, b: String): Boolean {
        if (kotlin.math.abs(a.length - b.length) > 1) return false
        if (a.length == b.length) {
            val differences = a.indices.filter { a[it] != b[it] }
            return differences.size <= 1 || (differences.size == 2 &&
                differences[1] == differences[0] + 1 &&
                a[differences[0]] == b[differences[1]] &&
                a[differences[1]] == b[differences[0]])
        }
        val shorter = if (a.length < b.length) a else b
        val longer = if (a.length < b.length) b else a
        val first = shorter.indices.firstOrNull { shorter[it] != longer[it] } ?: shorter.length
        return longer.removeRange(first, first + 1) == shorter
    }
    return (query.length - 1..minOf(query.length + 1, token.length)).any { length ->
        withinOne(query, token.take(length))
    }
}

internal fun matchRecentVideoSearch(query: String, videos: List<SocialVideo>): List<SocialVideo> {
    val words = videoTopicTerms(normalizedSearchText(query))
    if (words.isEmpty()) return emptyList()
    return videos.asSequence().filter { it.isActive }.mapNotNull { video ->
        val tokens = normalizedSearchText(listOf(video.caption.orEmpty(), video.productTitle.orEmpty(),
            video.aiTopics.joinToString(" "), video.profile?.displayName.orEmpty(), video.profile?.username.orEmpty()).joinToString(" ")).split(" ").filter { it.isNotBlank() }
        if (!words.all { word -> tokens.any { nearVideoSearchPrefix(word, it) } }) null
        else video to words.count { word -> tokens.any { it.startsWith(word) } }
    }.sortedByDescending { it.second }.map { it.first }.distinctBy { it.id }.take(30).toList()
}

internal fun mergeTopicSearch(first: VideoTopicSearchResult, next: VideoTopicSearchResult): VideoTopicSearchResult {
    val videos = (first.videos + next.videos).filter { it.isActive }.groupBy { it.id }.values.map { rows ->
        val original = rows.first()
        val latest = rows.last()
        latest.copy(profile = latest.profile ?: original.profile, product = latest.product ?: original.product,
            aiTopics = latest.aiTopics.ifEmpty { original.aiTopics })
    }
    val counts = videos.groupingBy { it.userId }.eachCount()
    val creators = (first.creators + next.creators).groupBy { it.id }.values.map { rows ->
        val original = rows.first()
        val latest = rows.last()
        latest.copy(displayName = latest.displayName ?: original.displayName, avatarUrl = latest.avatarUrl ?: original.avatarUrl,
            videoCount = maxOf(rows.maxOf { it.videoCount }, counts[latest.id] ?: 0))
    }.take(12)
    return VideoTopicSearchResult(videos.take(60), creators, first.semantic || next.semantic)
}

internal fun recentVideoHashtags(videos: List<SocialVideo>): List<String> {
    val counts = mutableMapOf<String, Int>()
    videos.distinctBy { it.id }.filter { it.isActive }.forEach { video ->
        Regex("#[\\p{L}\\p{N}_]{2,48}").findAll(video.caption.orEmpty())
            .map { it.value.lowercase(java.util.Locale.ROOT) }.distinct().forEach { tag ->
                counts[tag] = (counts[tag] ?: 0) + 1
            }
    }
    return counts.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
        .take(10).map { it.key }
}

/** Emerging visual topics need independent creators, not one account flooding tags.
 * Retain existing hashtag suggestions; never interpret popularity as safety approval.
 */
internal fun recentVideoDiscoveryTopics(videos: List<SocialVideo>): List<String> {
    val byTopic = linkedMapOf<String, MutableSet<String>>()
    videos.distinctBy { it.id }.filter { it.isActive }.forEach { video ->
        val owner = video.userId ?: return@forEach
        feedVisualTopics(video.aiTopics).filter { it.matches(Regex("[\\p{L}\\p{N} ]{2,40}")) }.forEach { topic ->
            byTopic.getOrPut(topic) { linkedSetOf() }.add(owner)
        }
    }
    val emerging = byTopic.entries.filter { it.value.size >= 2 }
        .sortedWith(compareByDescending<Map.Entry<String, MutableSet<String>>> { it.value.size }.thenBy { it.key })
        .map { it.key }.take(5)
    return (emerging + recentVideoHashtags(videos)).distinctBy { normalizedSearchText(it) }.take(10)
}

@Serializable
private data class ViralFeedHint(
    @SerialName("video_id") val videoId: String,
    val score: Double,
    val stage: Int,
    @SerialName("computed_at") val computedAt: String,
)

class VideoFeedRepository(context: Context) {
    private val appContext = context.applicationContext
    private val publicContentCache = PublicContentCache(appContext)
    private val supabaseUrl = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val anonKey = BuildConfig.SUPABASE_ANON_KEY
    private val promotionRepository = VideoPromotionRepository(appContext)
    private val configured = supabaseUrl.isNotBlank() && anonKey.isNotBlank()

    private val client = HttpClient(OkHttp) {
        engine {
            config {
                dns(AfiliShopDns)
            }
        }
        install(HttpTimeout) {
            requestTimeoutMillis = 15_000
            connectTimeoutMillis = 10_000
            socketTimeoutMillis = 15_000
        }
        install(ContentNegotiation) {
            json(
                Json {
                    ignoreUnknownKeys = true
                    isLenient = true
                    explicitNulls = false
                },
            )
        }
        expectSuccess = false
    }

    // The supplemental pool does not consume positions in chronological pagination.
    var firstPageOrganicOffset: Int = 0
        private set

    private val searchSession = SessionStore(appContext)
    private val searchRefresh = SessionRefreshCoordinator()

    // The production schema may have AI topics without the optional sound/cover fields.
    // Remember the successful projection for this repository, not the search text or user.
    @Volatile private var preferredVideoSelect = THEMATIC_VIDEO_SELECT
    // Search starts with the live schema's known columns; feed projections remain independent.
    @Volatile private var preferredSearchSelect = INDEXED_VIDEO_SELECT

    private suspend fun readVideoRows(
        thematicOnly: Boolean = false,
        request: suspend (String) -> List<SocialVideo>?,
    ): List<SocialVideo> {
        val projections = listOf(preferredVideoSelect, THEMATIC_VIDEO_SELECT, INDEXED_VIDEO_SELECT,
            FULL_VIDEO_SELECT, LEGACY_VIDEO_SELECT).distinct()
            .filter { !thematicOnly || it == THEMATIC_VIDEO_SELECT || it == INDEXED_VIDEO_SELECT }
        for (select in projections) {
            val rows = request(select) ?: continue
            preferredVideoSelect = select
            return rows
        }
        throw VideoSearchFailure(VideoSearchFailureKind.SERVER)
    }

    private suspend fun searchRequest(viewer: String, request: suspend (String) -> HttpResponse): HttpResponse {
        val initial = searchSession.read()?.takeIf { it.user?.id == viewer }
            ?: throw VideoSearchFailure(VideoSearchFailureKind.SESSION)
        val response = requestWithSessionRefresh(initial.accessToken, { token ->
            if (searchSession.currentViewerId() != viewer) throw VideoSearchFailure(VideoSearchFailureKind.SESSION)
            request(token ?: throw VideoSearchFailure(VideoSearchFailureKind.SESSION))
        }) { stale ->
            searchRefresh.refresh(stale, { searchSession.read()?.takeIf { it.user?.id == viewer } }) {
                try {
                    val stored = searchSession.read()?.takeIf { it.user?.id == viewer }
                        ?: throw VideoSearchFailure(VideoSearchFailureKind.SESSION)
                    val refresh = stored.refreshToken ?: throw VideoSearchFailure(VideoSearchFailureKind.SESSION)
                    val renewed = client.post("$supabaseUrl/auth/v1/token?grant_type=refresh_token") {
                        header("apikey", anonKey)
                        contentType(ContentType.Application.Json)
                        setBody(mapOf("refresh_token" to refresh))
                    }
                    if (renewed.status.value !in 200..299) throw VideoSearchFailure(VideoSearchFailureKind.SESSION)
                    val session = renewed.body<AuthSession>()
                    if (session.user?.id != viewer || searchSession.currentViewerId() != viewer)
                        throw VideoSearchFailure(VideoSearchFailureKind.SESSION)
                    searchSession.write(session)
                    Result.success(session)
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (failure: Exception) { Result.failure(failure) }
            }
        }
        if (searchSession.currentViewerId() != viewer) throw VideoSearchFailure(VideoSearchFailureKind.SESSION)
        if (response.status.value in listOf(401, 403)) throw VideoSearchFailure(VideoSearchFailureKind.SESSION)
        return response
    }

    /** Local lexical/name queries and optional semantic search run independently.
     *  Deliver each verified result as it arrives, without waiting for hydration.
     */
    suspend fun searchVideoTopics(
        query: String,
        includeSemantic: Boolean = true,
        onPartial: (VideoTopicSearchResult) -> Unit = {},
    ): VideoTopicSearchResult = coroutineScope {
        val normalized = query.trim().take(120)
        val terms = videoTopicTerms(normalized)
        if (terms.isEmpty()) throw VideoSearchFailure(VideoSearchFailureKind.INVALID_QUERY)
        val viewer = searchSession.currentViewerId() ?: throw VideoSearchFailure(VideoSearchFailureKind.SESSION)
        if (!configured) throw VideoSearchFailure(VideoSearchFailureKind.SERVER)
        val outcomes = Channel<Result<VideoTopicSearchResult>>(Channel.UNLIMITED)
        fun launchSearch(timeoutMs: Long, block: suspend () -> VideoTopicSearchResult) = launch {
            val outcome = try {
                Result.success(withTimeoutOrNull(timeoutMs) { block() }
                    ?: throw VideoSearchFailure(VideoSearchFailureKind.SERVER))
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { Result.failure(failure) }
            outcomes.send(outcome)
        }
        // Names never wait for a model or video query. Show creators immediately.
        launch {
            val names = try {
                Result.success(withTimeoutOrNull(3_000) { searchNamedCreators(viewer, terms, normalized.startsWith("@")) }
                    ?: throw VideoSearchFailure(VideoSearchFailureKind.SERVER))
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { Result.failure(failure) }
            outcomes.send(names.map { VideoTopicSearchResult(creators = it) })
            val profiles = names.getOrNull().orEmpty()
            val ids = profiles.map { it.id }.filter { runCatching {
                java.util.UUID.fromString(it).toString() == it.lowercase()
            }.getOrDefault(false) }
            val byCreator: Result<VideoTopicSearchResult> = try {
                if (names.isFailure) Result.failure(names.exceptionOrNull()!!)
                else Result.success(VideoTopicSearchResult(
                    videos = if (ids.isEmpty()) emptyList() else withTimeoutOrNull(2_000) {
                        searchVisibleVideos(viewer, mapOf("user_id" to "in.(${ids.joinToString(",")})"), 30)
                    } ?: throw VideoSearchFailure(VideoSearchFailureKind.SERVER),
                    creators = profiles,
                ))
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { Result.failure(failure) }
            outcomes.send(byCreator)
        }
        launchSearch(4_000) {
            val conditions = terms.take(4).joinToString(",") { term ->
                val variants = videoSearchVariants(term).take(8)
                "or(" + variants.flatMap { listOf("description.ilike.*$it*", "product_title.ilike.*$it*") }.joinToString(",") + ")"
            }
            VideoTopicSearchResult(videos = searchVisibleVideos(viewer, mapOf("and" to "($conditions)"), 30))
        }
        launchSearch(4_000) {
            // Array containment uses actual stored topics; e.g. robo matches robôs.
            val conditions = terms.take(4).joinToString(",") { term ->
                "or(" + videoSearchVariants(term).joinToString(",") { "ai_topics.cs.{$it}" } + ")"
            }
            val ids = try { searchTopicPrefixIds(viewer, normalized) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: VideoSearchFailure) {
                if (failure.kind == VideoSearchFailureKind.SESSION) throw failure
                null
            }
            val videos = if (ids == null) searchVisibleVideos(viewer, mapOf("and" to "($conditions)"), 30, thematicOnly = true)
                else if (ids.isEmpty()) emptyList()
                else searchVisibleVideos(viewer, mapOf("id" to "in.(${ids.joinToString(",")})"), 30, thematicOnly = true)
            VideoTopicSearchResult(videos = videos)
        }
        var recentCandidates = emptyList<SocialVideo>()
        var combined = VideoTopicSearchResult()
        var successes = 0
        var received = 0
        var requestedProfiles = emptySet<String>()
        // Four lexical outcomes. Start one optional batch for related creators
        // as soon as a video arrives, while slower sources are still running.
        var expected = 4
        var sessionFailure = false
        while (received < expected) {
            val outcome = outcomes.receive()
            received++
            if (searchSession.currentViewerId() != viewer) throw VideoSearchFailure(VideoSearchFailureKind.SESSION)
            outcome.onSuccess { part ->
                successes++
                if (part.videos.isNotEmpty() || part.creators.isNotEmpty()) {
                    combined = mergeTopicSearch(combined, part)
                    onPartial(combined)
                    if (requestedProfiles.isEmpty() && combined.videos.isNotEmpty() && received < expected) {
                        val firstBatch = combined
                        requestedProfiles = firstBatch.videos.mapNotNull { it.userId }.toSet()
                        if (requestedProfiles.isNotEmpty()) {
                            expected++
                            launchSearch(900) { attachSearchProfiles(viewer, firstBatch) }
                        }
                    }
                }
            }.onFailure { failure ->
                if ((failure as? VideoSearchFailure)?.kind == VideoSearchFailureKind.SESSION) sessionFailure = true
            }
        }
        if (sessionFailure) throw VideoSearchFailure(VideoSearchFailureKind.SESSION)
        // Bounded permission-scoped recent window for small spelling errors.
        // Exact indexed/substring results always win.
        if (combined.videos.isEmpty()) {
            val recent = try {
                withTimeoutOrNull(1_800) {
                    // Match across fields even when a clip is older than the recent window.
                    val mixed = if (terms.size in 2..4) withTimeoutOrNull(850L) {
                        val conditions = terms.joinToString(",") { term ->
                            val options = videoSearchVariants(term).take(3).flatMap {
                                listOf("description.ilike.*$it*", "product_title.ilike.*$it*", "ai_topics.cs.{$it}")
                            }
                            "or(${options.joinToString(",")})"
                        }
                        try {
                            searchVisibleVideos(viewer, mapOf("and" to "($conditions)"), 30, thematicOnly = true)
                        } catch (failure: VideoSearchFailure) {
                            if (failure.kind == VideoSearchFailureKind.SESSION) throw failure
                            emptyList()
                        }
                    } else null
                    mixed.orEmpty().ifEmpty { searchVisibleVideos(viewer, emptyMap(), 120) }
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: VideoSearchFailure) {
                if (failure.kind == VideoSearchFailureKind.SESSION) throw failure
                null
            } catch (_: Exception) { null }
            if (recent != null) {
                val matches = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    matchRecentVideoSearch(normalized, recent)
                }
                if (searchSession.currentViewerId() != viewer) throw VideoSearchFailure(VideoSearchFailureKind.SESSION)
                if (matches.isEmpty()) recentCandidates = recent.take(20)
                if (matches.isNotEmpty()) {
                    combined = mergeTopicSearch(combined, VideoTopicSearchResult(videos = matches))
                    onPartial(combined)
                }
            }
        }
        // AI is optional and must never delay an already usable video result.
        if (includeSemantic && combined.videos.isEmpty()) {
            launchSearch(5_000) { searchSemanticTopics(normalized) }
            val extra = outcomes.receive()
            if (searchSession.currentViewerId() != viewer) throw VideoSearchFailure(VideoSearchFailureKind.SESSION)
            extra.onSuccess { part ->
                successes++
                combined = mergeTopicSearch(combined, part)
                onPartial(combined)
            }.onFailure { failure ->
                if ((failure as? VideoSearchFailure)?.kind == VideoSearchFailureKind.SESSION) sessionFailure = true
            }
        }
        if (sessionFailure) throw VideoSearchFailure(VideoSearchFailureKind.SESSION)
        if (successes == 0 || (successes < expected && combined.videos.isEmpty() && combined.creators.isEmpty()))
            throw VideoSearchFailure(VideoSearchFailureKind.SERVER)
        // Small best-effort profile hydration, after results are already visible.
        val hydrated = withTimeoutOrNull(900) {
            attachSearchProfiles(viewer, combined, requestedProfiles)
        } ?: combined
        if (searchSession.currentViewerId() != viewer) throw VideoSearchFailure(VideoSearchFailureKind.SESSION)
        if (hydrated.videos.isEmpty()) hydrated.copy(recentCandidates = recentCandidates) else hydrated
    }

    /** Enrich an already loaded lexical result without repeating its database lookups. */
    internal suspend fun discoverySuggestions(query: String, viewer: String, recent: List<SocialVideo>): List<SocialVideo> {
        if (searchSession.currentViewerId() != viewer) return emptyList()
        val words = videoTopicTerms(normalizedSearchText(query))
        val filters = words.sortedByDescending { it.length }.take(3).flatMap {
            videoSearchVariants(it).take(3).flatMap { term ->
                listOf("description.ilike.*$term*", "product_title.ilike.*$term*")
            }
        }
        val rows = withTimeoutOrNull(2500L) {
            val partial = if (words.size > 1 && filters.isNotEmpty())
                searchVisibleVideos(viewer, mapOf("or" to "(${filters.joinToString(",")})"), 30)
            else emptyList()
            partial.ifEmpty { recent.ifEmpty { searchVisibleVideos(viewer, emptyMap(), 12) } }
        } ?: recent
        if (searchSession.currentViewerId() != viewer) return emptyList()
        val visible = rows.filter { it.isActive }.distinctBy { it.id }.take(20)
        val enriched = withTimeoutOrNull(1200L) { attachViewerWarnings(visible) } ?: visible
        if (searchSession.currentViewerId() != viewer) return emptyList()
        // Unsolicited suggestions should not promote flagged material.
        return enriched.filterNot { hasReducedRecommendationReach(it.viewerWarningCodes) }
            .distinctBy { it.id }.sortedByDescending { video ->
                val fields = normalizedSearchText(listOf(video.caption.orEmpty(), video.productTitle.orEmpty(),
                    video.aiTopics.joinToString(" ")).joinToString(" "))
                words.count { fields.contains(it) }
            }
    }

    suspend fun searchSemanticTopics(query: String): VideoTopicSearchResult {
        val viewer = searchSession.currentViewerId() ?: throw VideoSearchFailure(VideoSearchFailureKind.SESSION)
        val normalized = query.trim().take(120)
        if (videoTopicTerms(normalized).isEmpty()) throw VideoSearchFailure(VideoSearchFailureKind.INVALID_QUERY)
        return withTimeoutOrNull(5_000) {
            val response = searchRequest(viewer) { token ->
                client.post("${BuildConfig.API_BASE_URL.trimEnd('/')}/api/mobile/video-search") {
                    bearerAuth(token)
                    contentType(ContentType.Application.Json)
                    setBody(buildJsonObject { put("query", normalized) })
                }
            }
            if (response.status.value !in 200..299) throw VideoSearchFailure(VideoSearchFailureKind.SERVER)
            decodeVideoTopicResponse(response.bodyAsText())
        } ?: throw VideoSearchFailure(VideoSearchFailureKind.SERVER)
    }

    /** Optional indexed prefix RPC. Older deployments retain exact topic matching. */
    private suspend fun searchTopicPrefixIds(viewer: String, query: String): List<String>? {
        val response = searchRequest(viewer) { token ->
            client.post("$supabaseUrl/rest/v1/rpc/search_video_topic_prefix") {
                header("apikey", anonKey)
                bearerAuth(token)
                contentType(ContentType.Application.Json)
                setBody(buildJsonObject { put("_query", query); put("_limit", 30) })
            }
        }
        if (response.status.value == 404) return null
        if (response.status.value !in 200..299) throw VideoSearchFailure(VideoSearchFailureKind.SERVER)
        return response.body<JsonArray>().mapNotNull { row ->
            ((row as? JsonObject)?.get("video_id") as? JsonPrimitive)?.contentOrNull
        }.filter { id -> runCatching { java.util.UUID.fromString(id).toString() == id.lowercase() }.getOrDefault(false) }
            .distinct().take(30)
    }

    @Volatile private var handlesSupported = true

    private suspend fun searchNamedCreators(viewer: String, terms: List<String>, preferHandle: Boolean): List<VideoTopicCreator> {
        // Older profiles_public views expose only display_name. Never query private profiles.
        suspend fun handles(): List<VideoTopicCreator> = try {
            withTimeoutOrNull(750L) { creatorMatches(viewer, terms, true) }.orEmpty()
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) {
            if ((failure as? VideoSearchFailure)?.kind == VideoSearchFailureKind.SESSION) throw failure
            emptyList()
        }
        if (preferHandle && handlesSupported) {
            val handleMatches = handles()
            if (handleMatches.isNotEmpty()) return handleMatches
        }
        val names = creatorMatches(viewer, terms, false)
        if (names.isNotEmpty() || preferHandle || !handlesSupported) return names
        return handles()
    }

    private suspend fun creatorMatches(viewer: String, terms: List<String>, byHandle: Boolean): List<VideoTopicCreator> {
        val column = if (byHandle) "username" else "display_name"
        val conditions = terms.take(4).joinToString(",") { term ->
            "or(" + videoSearchVariants(term).take(8).joinToString(",") { "$column.ilike.*$it*" } + ")"
        }
        val response = searchRequest(viewer) { token ->
            client.get("$supabaseUrl/rest/v1/profiles_public") {
                header("apikey", anonKey)
                bearerAuth(token)
                url.parameters.append("select", "id,display_name,avatar_url")
                url.parameters.append("and", "($conditions)")
                url.parameters.append("limit", "12")
            }
        }
        if (byHandle && response.status.value == 400) {
            handlesSupported = false
            return emptyList()
        }
        if (response.status.value !in 200..299) throw VideoSearchFailure(VideoSearchFailureKind.SERVER)
        return response.body<List<VideoTopicCreator>>()
    }

    private suspend fun attachSearchProfiles(
        viewer: String,
        result: VideoTopicSearchResult,
        requested: Set<String> = emptySet(),
    ): VideoTopicSearchResult {
        val ids = result.videos.filter { it.profile == null }.mapNotNull { it.userId }
            .distinct().filterNot { it in requested }.filter {
            runCatching { java.util.UUID.fromString(it).toString() == it.lowercase() }.getOrDefault(false)
        }
        if (ids.isEmpty()) return result
        return try {
            val response = searchRequest(viewer) { token ->
                client.get("$supabaseUrl/rest/v1/profiles_public") {
                    header("apikey", anonKey)
                    bearerAuth(token)
                    url.parameters.append("select", "id,display_name,avatar_url")
                    url.parameters.append("id", "in.(${ids.joinToString(",")})")
                }
            }
            if (response.status.value !in 200..299) return result
            val profiles = response.body<List<Profile>>()
            val byId = profiles.associateBy { it.id }
            val videos = result.videos.map { it.copy(profile = it.profile ?: it.userId?.let(byId::get)) }
            mergeTopicSearch(result, VideoTopicSearchResult(videos, profiles.map {
                VideoTopicCreator(it.id, it.displayName, it.avatarUrl, videos.count { v -> v.userId == it.id })
            }))
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: VideoSearchFailure) { if (failure.kind == VideoSearchFailureKind.SESSION) throw failure else result }
        catch (_: Exception) { result }
    }

    private suspend fun searchVisibleVideos(viewer: String, filters: Map<String, String>, limit: Int,
        thematicOnly: Boolean = false): List<SocialVideo> {
        suspend fun request(select: String): List<SocialVideo>? {
            val response = searchRequest(viewer) { token ->
                client.get("$supabaseUrl/rest/v1/social_videos") {
                    header("apikey", anonKey)
                    bearerAuth(token)
                    url.parameters.append("select", select)
                    url.parameters.append("is_active", "eq.true")
                    url.parameters.append("moderation_disabled", "eq.false")
                    filters.forEach { (key, value) -> url.parameters.append(key, value) }
                    url.parameters.append("order", "created_at.desc,id.asc")
                    url.parameters.append("limit", limit.toString())
                }
            }
            if (response.status.value == 400) return null
            if (response.status.value !in 200..299) throw VideoSearchFailure(VideoSearchFailureKind.SERVER)
            return response.body<List<SocialVideo>>()
        }
        val projections = listOf(preferredSearchSelect, INDEXED_VIDEO_SELECT,
            THEMATIC_VIDEO_SELECT, LEGACY_VIDEO_SELECT, FULL_VIDEO_SELECT).distinct()
            .filter { !thematicOnly || it == INDEXED_VIDEO_SELECT || it == THEMATIC_VIDEO_SELECT }
        for (select in projections) {
            val rows = request(select) ?: continue
            preferredSearchSelect = select
            return rows
        }
        throw VideoSearchFailure(VideoSearchFailureKind.SERVER)
    }

    /** Recent visible hashtags, based on real posts rather than fabricated searches. */
    suspend fun recentTopicHashtags(): List<String> {
        val viewer = searchSession.currentViewerId() ?: return emptyList()
        val since = Instant.now().minus(7, ChronoUnit.DAYS).toString()
        val videos = searchVisibleVideos(viewer, mapOf("created_at" to "gte.$since"), 100)
        if (searchSession.currentViewerId() != viewer) return emptyList()
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            recentVideoDiscoveryTopics(videos)
        }
    }

    suspend fun loadVideoById(videoId: String, creatorUserId: String? = null): SocialVideo? =
        if (videoId.isBlank()) null else loadVideos(1, creatorUserId, videoId).firstOrNull()

    /** Resolve shared publications with the recipient's session and RLS. */
    suspend fun loadSharedVideoById(videoId: String): SocialVideo? {
        require(configured)
        val session = SessionStore(appContext).read()
            ?: throw VideoSearchFailure(VideoSearchFailureKind.SESSION)
        val token = session.accessToken.takeIf { it.isNotBlank() }
            ?: throw VideoSearchFailure(VideoSearchFailureKind.SESSION)
        suspend fun request(select: String): List<SocialVideo>? {
            val response = client.get("$supabaseUrl/rest/v1/social_videos") {
                header("apikey", anonKey)
                bearerAuth(token)
                url.parameters.append("select", select)
                url.parameters.append("id", "eq.$videoId")
                url.parameters.append("is_active", "eq.true")
                url.parameters.append("moderation_disabled", "eq.false")
                url.parameters.append("limit", "1")
            }
            if (response.status.value == 400 && select != LEGACY_VIDEO_SELECT) return null
            check(response.status.value in 200..299) { "Não foi possível carregar a publicação." }
            return response.body<List<SocialVideo>>()
        }
        val rows = readVideoRows(request = ::request)
        val result = attachProfiles(rows).firstOrNull { it.id == videoId && it.isActive }
        check(SessionStore(appContext).read()?.user?.id == session.user?.id)
        return result
    }

    suspend fun loadVideos(
        limit: Int = 40,
        creatorUserId: String? = null,
        videoId: String? = null,
        forceRefresh: Boolean = false,
        offset: Int = 0,
        onOrganicReady: (suspend (List<SocialVideo>) -> Unit)? = null,
    ): List<SocialVideo> {
        val isGeneralFeed = creatorUserId.isNullOrBlank() && videoId.isNullOrBlank()

        val safeOffset = offset.coerceAtLeast(0)
        val source = if (isGeneralFeed) {
            if (configured) {
                if (safeOffset == 0) {
                    val result = publicContentCache.videos(
                        forceRefresh = forceRefresh,
                        fallback = emptyList(),
                    ) {
                        fetchVideos(limit = limit)
                    }
                    // Cache is a safe fallback when available. Otherwise report
                    // the failure to the screen instead of claiming no posts exist.
                    if (result.value.isEmpty()) result.failure?.let { throw it }
                    result.value
                } else {
                    // Later pages should never return the cached first page again.
                    fetchVideos(limit = limit, offset = safeOffset)
                }
            } else {
                emptyList()
            }
        } else if (configured) {
            fetchVideos(
                limit = limit,
                creatorUserId = creatorUserId,
                videoId = videoId,
                offset = safeOffset,
            )
        } else {
            emptyList()
        }

        val hydrated = if (isGeneralFeed) coroutineScope {
            val page = if (safeOffset == 0) source else source.take(limit.coerceIn(1, 100))
            val warnings = async { attachViewerWarnings(page) }
            val products = attachCachedProducts(page)
            val checked = warnings.await().associateBy { it.id }
            products.map { it.copy(viewerWarningCodes = checked[it.id]?.viewerWarningCodes) }
        } else attachCachedProducts(source)
        return if (isGeneralFeed && safeOffset == 0) {
            val organic = hydrated
            // First paint does not wait for ads or the supplemental viral pool.
            // Both the first paint and final ranking retain viewer-warning metadata.
            onOrganicReady?.invoke(organic)
            val normal = withTimeoutOrNull(1_500L) { blendPromotedVideos(organic, limit) } ?: organic
            firstPageOrganicOffset = normal.count { it.promotionCampaignId.isNullOrBlank() }
            withTimeoutOrNull(1_500L) { appendViralCandidates(normal) } ?: normal
        } else {
            hydrated.take(limit.coerceIn(1, 100))
        }
    }

    // One bounded batch per page; no per-item request storm.
    private suspend fun attachViewerWarnings(videos: List<SocialVideo>): List<SocialVideo> {
        if (videos.isEmpty()) return videos
        return try {
            val response = client.post("$supabaseUrl/rest/v1/rpc/video_viewer_warning_batch") {
                header("apikey", anonKey)
                if (anonKey.startsWith("eyJ")) bearerAuth(anonKey)
                contentType(ContentType.Application.Json)
                setBody(JsonObject(mapOf("_videos" to JsonArray(videos.take(100).map { video ->
                    JsonObject(mapOf("id" to JsonPrimitive(video.id), "source_url" to JsonPrimitive(video.videoUrl)))
                }))))
            }
            if (response.status.value !in 200..299) return videos
            val codes = response.body<Map<String, List<String>>>()
            videos.map { video ->
                val warnings = codes[video.id]?.toSet()
                video.copy(viewerWarningCodes = warnings)
            }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { videos }
    }

    /** One bounded authenticated batch; the original feed remains available on failure. */
    private suspend fun appendViralCandidates(normal: List<SocialVideo>): List<SocialVideo> {
        val viewer = searchSession.currentViewerId() ?: return normal
        return try {
            val response = searchRequest(viewer) { token ->
                client.get("$supabaseUrl/rest/v1/video_viral_scores") {
                    header("apikey", anonKey)
                    bearerAuth(token)
                    url.parameters.append("select", "video_id,score,stage,computed_at")
                    url.parameters.append("stage", "gte.2")
                    url.parameters.append("order", "score.desc,video_id.asc")
                    url.parameters.append("limit", "24")
                }
            }
            if (response.status.value !in 200..299) return normal
            val now = System.currentTimeMillis()
            val hints = response.body<List<ViralFeedHint>>().filter {
                it.score.isFinite() && it.score in .60..1.0 && it.stage in 2..5 &&
                    runCatching { java.time.OffsetDateTime.parse(it.computedAt).toInstant().toEpochMilli() }
                        .getOrNull()?.let { t -> t <= now + 60_000L && t + 1_800_000L > now } == true &&
                    runCatching { java.util.UUID.fromString(it.videoId).toString() == it.videoId.lowercase() }.getOrDefault(false)
            }.associateBy { it.videoId }
            if (hints.isEmpty()) return normal
            val existing = normal.mapTo(hashSetOf()) { it.id }
            val missing = hints.keys.filterNot(existing::contains).take(8)
            val extra = if (missing.isEmpty()) emptyList() else attachViewerWarnings(attachCachedProducts(attachRemoteRelations(
                searchVisibleVideos(viewer, mapOf("id" to "in.(${missing.joinToString(",")})"), missing.size))))
                .filter { it.viewerWarningCodes != null && !hasReducedRecommendationReach(it.viewerWarningCodes) }
            if (searchSession.currentViewerId() != viewer) return normal
            (normal + extra).distinctBy { it.id }.map { video ->
                val hint = hints[video.id]
                if (hint == null || video.promotionCampaignId != null || video.viewerWarningCodes == null ||
                    hasReducedRecommendationReach(video.viewerWarningCodes)) video.copy(viralScore = 0.0, viralStage = 0, viralUntilMs = 0L)
                else video.copy(viralScore = hint.score, viralStage = hint.stage,
                    viralUntilMs = java.time.OffsetDateTime.parse(hint.computedAt).toInstant().toEpochMilli() + 1_800_000L)
            }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { normal }
    }

    private suspend fun fetchVideosByIds(ids: List<String>): List<SocialVideo> = runCatching {
        if (ids.isEmpty()) return@runCatching emptyList()
        suspend fun request(select: String): List<SocialVideo>? {
            val response = client.get("$supabaseUrl/rest/v1/social_videos") {
                header("apikey", anonKey)
                // Publishable sb_publishable_* keys are API keys, never bearer JWTs.
                // Match AfiliShopRepository.getPublicTable so feed and profile agree.
                if (anonKey.startsWith("eyJ")) bearerAuth(anonKey)
                url.parameters.append("select", select)
                url.parameters.append("is_active", "eq.true")
                url.parameters.append("id", "in.(${ids.joinToString(",")})")
                url.parameters.append("limit", ids.size.coerceIn(1,100).toString())
            }
            if (response.status.value !in 200..299) return null
            return response.body()
        }
        val videos = readVideoRows(request = ::request)
        attachRemoteRelations(videos)
    }.getOrElse {
        if (it is CancellationException) throw it
        emptyList()
    }

    private suspend fun fetchVideos(
        limit: Int,
        creatorUserId: String? = null,
        videoId: String? = null,
        offset: Int = 0,
    ): List<SocialVideo> {
        suspend fun request(select: String): List<SocialVideo>? {
            val response = client.get("$supabaseUrl/rest/v1/social_videos") {
                header("apikey", anonKey)
                // Publishable sb_publishable_* keys are API keys, never bearer JWTs.
                // Match AfiliShopRepository.getPublicTable so feed and profile agree.
                if (anonKey.startsWith("eyJ")) bearerAuth(anonKey)
                url.parameters.append("select", select)
                url.parameters.append("is_active", "eq.true")
                videoId?.let { url.parameters.append("id", "eq.$it") }
                creatorUserId?.takeIf { it.isNotBlank() }?.let {
                    url.parameters.append("user_id", "eq.$it")
                }
                url.parameters.append("order", "created_at.desc")
                url.parameters.append("limit", limit.coerceIn(1, 100).toString())
                if (offset > 0) url.parameters.append("offset", offset.coerceAtLeast(0).toString())
            }
            if (response.status.value !in 200..299) {
                // Only a missing optional column should fall back to the
                // legacy select. 401/403/5xx must not appear as an empty feed.
                if (select != LEGACY_VIDEO_SELECT && response.status.value == 400) return null
                throw IllegalStateException("Não foi possível carregar vídeos (HTTP ${response.status.value}).")
            }
            return response.body<List<SocialVideo>>()
        }

        // Tenta primeiro o schema completo atual. Se o banco reativado ainda
        // estiver sem alguma migration recente (ex.: shares_count/saves_count),
        // repete com o conjunto de colunas que existe desde a criação do feed.
        // Assim uma coluna opcional ausente não transforma todos os vídeos em
        // uma lista vazia.
        val videos = readVideoRows(request = ::request)

        return attachRemoteRelations(videos)
    }

    private suspend fun blendPromotedVideos(
        organic: List<SocialVideo>,
        requestedLimit: Int,
    ): List<SocialVideo> {
        val reply = try { promotionRepository.feed() }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { com.afilishop.app.model.PromotionFeedReply() }

        if (!reply.ok || reply.items.isEmpty()) return organic

        val existing = organic.associateBy { it.id }
        val sponsoredItems = reply.items.take(4)
        val missingIds = sponsoredItems
            .map { it.videoId }
            .filterNot(existing::containsKey)
            .distinct()
        val missingById = if (missingIds.isEmpty()) {
            emptyMap()
        } else {
            attachViewerWarnings(fetchVideosByIds(missingIds)).associateBy(SocialVideo::id)
        }
        val sponsored = sponsoredItems
            .mapNotNull { item ->
                (existing[item.videoId] ?: missingById[item.videoId])?.takeIf {
                    it.viewerWarningCodes != null && !hasReducedRecommendationReach(it.viewerWarningCodes)
                }?.copy(
                    isFeatured = true,
                    promotionCampaignId = item.campaignId,
                    promotionObjective = item.objective,
                )
            }
            .distinctBy { it.id }

        if (sponsored.isEmpty()) return organic

        val sponsoredIds = sponsored.mapTo(mutableSetOf()) { it.id }
        val normal = organic.filterNot { it.id in sponsoredIds }
        val result = mutableListOf<SocialVideo>()
        var sponsoredIndex = 0

        normal.forEachIndexed { index, video ->
            result += video
            val shouldInsert = index == 1 || ((index + 1) > 2 && (index + 1) % 6 == 0)
            if (shouldInsert && sponsoredIndex < sponsored.size) {
                result += sponsored[sponsoredIndex++]
            }
        }
        while (sponsoredIndex < sponsored.size && result.size < requestedLimit) {
            result += sponsored[sponsoredIndex++]
        }
        return result.take(requestedLimit.coerceIn(1, 100))
    }

    private suspend fun attachCachedProducts(videos: List<SocialVideo>): List<SocialVideo> {
        if (videos.none { it.productId != null && it.product == null }) return videos
        val cachedProducts = publicContentCache.readProducts()
        if (!cachedProducts.hasStoredValue || cachedProducts.value.isEmpty()) return videos
        val byId = cachedProducts.value.associateBy(Product::id)
        return videos.map { video ->
            if (video.product != null) video
            else video.copy(product = video.productId?.let(byId::get))
        }
    }

    private suspend fun attachRemoteRelations(videos: List<SocialVideo>): List<SocialVideo> = coroutineScope {
        if (videos.isEmpty()) return@coroutineScope videos
        val profiles = async { withTimeoutOrNull(1_200L) { attachProfiles(videos) } ?: videos }
        val products = async { withTimeoutOrNull(1_200L) { attachProducts(videos) } ?: videos }
        val profileRows = profiles.await().associateBy(SocialVideo::id)
        val productRows = products.await().associateBy(SocialVideo::id)
        videos.map { base ->
            val profiled = profileRows[base.id]
            val producted = productRows[base.id]
            base.copy(
                profile = profiled?.profile ?: base.profile,
                product = producted?.product ?: base.product,
            )
        }
    }

    private suspend fun attachProfiles(videos: List<SocialVideo>): List<SocialVideo> {
        val ids = videos.mapNotNull { it.userId }.distinct()
        if (ids.isEmpty()) return videos

        val profiles = try {
            val response = client.get("$supabaseUrl/rest/v1/profiles_public") {
                header("apikey", anonKey)
                // Publishable sb_publishable_* keys are API keys, never bearer JWTs.
                // Match AfiliShopRepository.getPublicTable so feed and profile agree.
                if (anonKey.startsWith("eyJ")) bearerAuth(anonKey)
                url.parameters.append(
                    "select",
                    "id,display_name,avatar_url,bio,verification_type,is_admin,followers_count,following_count",
                )
                url.parameters.append("id", "in.(${ids.joinToString(",")})")
            }
            if (response.status.value !in 200..299) emptyList() else response.body<List<Profile>>()
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { emptyList() }

        if (profiles.isEmpty()) return videos
        val byId = profiles.associateBy { it.id }
        return videos.map { video ->
            video.copy(profile = video.userId?.let(byId::get))
        }
    }

    private suspend fun attachProducts(videos: List<SocialVideo>): List<SocialVideo> {
        val ids = videos.mapNotNull { it.productId }.distinct()
        if (ids.isEmpty()) return videos

        val products = try {
            val response = client.get("$supabaseUrl/rest/v1/products") {
                header("apikey", anonKey)
                // Publishable sb_publishable_* keys are API keys, never bearer JWTs.
                // Match AfiliShopRepository.getPublicTable so feed and profile agree.
                if (anonKey.startsWith("eyJ")) bearerAuth(anonKey)
                url.parameters.append(
                    "select",
                    "*",
                )
                url.parameters.append("id", "in.(${ids.joinToString(",")})")
            }
            if (response.status.value !in 200..299) emptyList() else response.body<List<Product>>()
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { emptyList() }

        if (products.isEmpty()) return videos
        val byId = products.associateBy(Product::id)
        return videos.map { video -> video.copy(product = video.productId?.let(byId::get)) }
    }

    private companion object {
        const val FULL_VIDEO_SELECT =
            "id,video_url,thumbnail_url,cover_url,description,category_id,is_active,is_featured,product_id,product_external_url,product_title,product_price,product_image,sound_id,sound_title,sound_owner_name,sound_uses_count,sound_source_video_url,shares_count,views_count,user_id,likes_count,comments_count,saves_count,created_at"
        const val THEMATIC_VIDEO_SELECT = FULL_VIDEO_SELECT + ",ai_topics"
        const val LEGACY_VIDEO_SELECT =
            "id,video_url,thumbnail_url,description,is_active,is_featured,product_id,product_external_url,product_title,product_price,product_image,views_count,user_id,likes_count,comments_count,created_at"
        const val INDEXED_VIDEO_SELECT = LEGACY_VIDEO_SELECT + ",shares_count,saves_count,ai_topics"
    }

    fun close() {
        promotionRepository.close()
        client.close()
    }
}
