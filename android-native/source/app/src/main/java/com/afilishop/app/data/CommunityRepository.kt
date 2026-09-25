package com.afilishop.app.data

import android.content.Context
import android.net.Uri
import com.afilishop.app.BuildConfig
import com.afilishop.app.model.AuthSession
import com.afilishop.app.model.RefreshTokenRequest
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.decodeRecordOrNull
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.timeout
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.content.OutgoingContent
import io.ktor.serialization.kotlinx.json.json
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.jvm.javaio.toByteReadChannel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

@Serializable
data class CommunityProfile(
    val id: String,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val bio: String? = null,
    @SerialName("verification_type") val verificationType: String? = null,
    @SerialName("is_admin") val isAdmin: Boolean = false,
    @SerialName("last_seen_at") val lastSeenAt: String? = null,
) {
    val isVerified: Boolean
        get() = verificationType != null && verificationType != "none"
}

@Serializable
private data class CommunitySiteResponse(
    val ok: Boolean = false,
    val conversations: List<CommunityConversationRow> = emptyList(),
    val conversation: CommunityConversationRow? = null,
    val profiles: List<CommunityProfile> = emptyList(),
    val messages: List<CommunityMessage> = emptyList(),
    val message: CommunityMessage? = null,
)

@Serializable
private data class CommunitySiteAction(
    val action: String,
    val conversationId: String,
    val content: String,
)

@Serializable
private data class CommunityConversationRow(
    val id: String,
    @SerialName("user_a") val userA: String,
    @SerialName("user_b") val userB: String,
    val status: String = "accepted",
    @SerialName("requested_by") val requestedBy: String? = null,
    @SerialName("last_message_at") val lastMessageAt: String? = null,
    @SerialName("last_message_preview") val lastMessagePreview: String? = null,
    @SerialName("last_message_sender") val lastMessageSender: String? = null,
    @SerialName("pinned_by_a") val pinnedByA: Boolean = false,
    @SerialName("pinned_by_b") val pinnedByB: Boolean = false,
    @SerialName("unread_a") val unreadA: Int = 0,
    @SerialName("unread_b") val unreadB: Int = 0,
)

data class CommunityConversation(
    val id: String,
    val userA: String,
    val userB: String,
    val status: String,
    val requestedBy: String?,
    val lastMessageAt: String?,
    val lastMessagePreview: String?,
    val lastMessageSender: String?,
    val pinned: Boolean,
    val unread: Int,
    val otherProfile: CommunityProfile?,
) {
    fun otherUserId(currentUserId: String): String = if (userA == currentUserId) userB else userA
}

@Serializable
data class CommunityMessage(
    val id: String,
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("sender_id") val senderId: String,
    val content: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("read_at") val readAt: String? = null,
    @SerialName("delivered_at") val deliveredAt: String? = null,
    @SerialName("reply_to_id") val replyToId: String? = null,
    @SerialName("attachment_type") val attachmentType: String? = null,
    @SerialName("attachment_url") val attachmentUrl: String? = null,
    @SerialName("is_flagged") val isFlagged: Boolean = false,
)

@Serializable
private data class CommunityMessageInsert(
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("sender_id") val senderId: String,
    val content: String = "",
    @SerialName("attachment_type") val attachmentType: String? = null,
    @SerialName("attachment_url") val attachmentUrl: String? = null,
)

@Serializable
private data class CommunityBlockRow(
    val id: String,
)

@Serializable
private data class CommunityUserReportInsert(
    @SerialName("reporter_id") val reporterId: String,
    @SerialName("reported_user_id") val reportedUserId: String,
    @SerialName("conversation_id") val conversationId: String,
    val reason: String,
)

class CommunityRepository(context: Context) {
    companion object {
        private val conversationCache = ConcurrentHashMap<String, CommunityConversation>()
        private val messageCache = ConcurrentHashMap<String, List<CommunityMessage>>()
        private val chatProfileCache = ConcurrentHashMap<String, CommunityProfile>()
        private val chatProfileCachedAt = ConcurrentHashMap<String, Long>()
        private val publicProfileCache = ConcurrentHashMap<String, CommunityProfile>()
        private val sessionRefreshMutex = Mutex()
        private const val PROFILE_CACHE_TTL_MS = 60_000L

        private fun cacheKey(viewerId: String, conversationId: String) =
            "$viewerId:$conversationId"

        private fun profileCacheKey(viewerId: String, profileId: String) =
            "$viewerId:$profileId"

        fun cachedConversation(viewerId: String?, conversationId: String): CommunityConversation? {
            if (viewerId.isNullOrBlank() || conversationId.isBlank()) return null
            return conversationCache[cacheKey(viewerId, conversationId)]
        }

        fun cachedConversations(viewerId: String?): List<CommunityConversation> {
            if (viewerId.isNullOrBlank()) return emptyList()
            val prefix = "$viewerId:"
            return conversationCache
                .filterKeys { it.startsWith(prefix) }
                .values
                .sortedWith(
                    compareByDescending<CommunityConversation> { it.pinned }
                        .thenByDescending { it.lastMessageAt.orEmpty() },
                )
        }

        fun cachedMessages(viewerId: String?, conversationId: String): List<CommunityMessage> {
            if (viewerId.isNullOrBlank() || conversationId.isBlank()) return emptyList()
            return messageCache[cacheKey(viewerId, conversationId)].orEmpty()
        }


        fun cachedProfiles(query: String = "", limit: Int = 30): List<CommunityProfile> {
            val needle = query.trim().lowercase()
            return publicProfileCache.values
                .asSequence()
                .filter { profile ->
                    needle.isBlank() ||
                        profile.displayName.orEmpty().lowercase().contains(needle)
                }
                .distinctBy { it.id }
                .sortedBy { it.displayName.orEmpty().lowercase() }
                .take(limit.coerceIn(1, 50))
                .toList()
        }

        private fun putConversation(viewerId: String, conversation: CommunityConversation) {
            conversationCache[cacheKey(viewerId, conversation.id)] = conversation
        }

        private fun putMessages(
            viewerId: String,
            conversationId: String,
            messages: List<CommunityMessage>,
        ) {
            messageCache[cacheKey(viewerId, conversationId)] = messages
        }

        private fun appendMessage(
            viewerId: String,
            conversationId: String,
            message: CommunityMessage,
        ) {
            val key = cacheKey(viewerId, conversationId)
            messageCache[key] = (messageCache[key].orEmpty() + message)
                .distinctBy { it.id }
                .sortedBy { it.createdAt.orEmpty() }
        }
    }
    private val appContext = context.applicationContext
    private val supabaseUrl = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val anonKey = BuildConfig.SUPABASE_ANON_KEY
    private val configured = supabaseUrl.isNotBlank() && anonKey.isNotBlank()
    private val sessionStore = SessionStore(appContext)
    private val wireJson = Json { ignoreUnknownKeys = true; isLenient = true; explicitNulls = false; coerceInputValues = true }
    private val realtimeClientHolder = lazy {
        createSupabaseClient(supabaseUrl, anonKey) {
            httpEngine = OkHttp.create()
            accessToken = { sessionStore.read()?.accessToken }
            install(Realtime)
        }
    }
    private val realtimeClient
        get() = realtimeClientHolder.value
    private val client = HttpClient(Android) {
        install(ContentNegotiation) { json(wireJson) }
        install(HttpTimeout) {
            requestTimeoutMillis = 30_000
            connectTimeoutMillis = 10_000
            socketTimeoutMillis = 30_000
        }
        expectSuccess = false
    }

    private suspend fun loadSiteCommunity(
        token: String,
        conversationId: String? = null,
    ): CommunitySiteResponse? {
        val baseUrl = BuildConfig.API_BASE_URL.trimEnd('/')
        if (baseUrl.isBlank() || token.isBlank()) return null
        return runCatching {
            val response = client.get("$baseUrl/api/mobile/community") {
                bearerAuth(token)
                conversationId?.takeIf { it.isNotBlank() }?.let {
                    url.parameters.append("conversationId", it)
                }
                timeout {
                    requestTimeoutMillis = 15_000
                    connectTimeoutMillis = 10_000
                    socketTimeoutMillis = 15_000
                }
            }
            if (response.status.value !in 200..299) {
                error("Site community ${response.status.value}")
            }
            response.body<CommunitySiteResponse>()
        }.getOrNull()?.takeIf(CommunitySiteResponse::ok)
    }

    private suspend fun sendMessageThroughSite(
        token: String,
        conversationId: String,
        content: String,
    ): CommunityMessage? {
        val baseUrl = BuildConfig.API_BASE_URL.trimEnd('/')
        if (baseUrl.isBlank() || token.isBlank()) return null
        return runCatching {
            val response = client.post("$baseUrl/api/mobile/community") {
                bearerAuth(token)
                header("Content-Type", "application/json")
                setBody(
                    CommunitySiteAction(
                        action = "send_message",
                        conversationId = conversationId,
                        content = content,
                    ),
                )
                timeout {
                    requestTimeoutMillis = 15_000
                    connectTimeoutMillis = 10_000
                    socketTimeoutMillis = 15_000
                }
            }
            if (response.status.value !in 200..299) {
                error("Site message ${response.status.value}")
            }
            response.body<CommunitySiteResponse>().message
        }.getOrNull()
    }

    suspend fun currentUserId(): String? = sessionStore.read()?.user?.id

    fun observeMessages(conversationId: String): Flow<CommunityMessage> = flow {
        if (!configured || conversationId.isBlank()) return@flow

        val channel = realtimeClient.channel("chat-" + conversationId + "-" + UUID.randomUUID())
        val inserts = channel.postgresChangeFlow<PostgresAction.Insert>(schema = "public") {
            table = "messages"
            filter("conversation_id", FilterOperator.EQ, conversationId)
        }

        try {
            channel.subscribe(blockUntilSubscribed = true)
            inserts.collect { action ->
                val message = action.decodeRecordOrNull<CommunityMessage>() ?: return@collect
                if (message.conversationId != conversationId) return@collect
                currentUserId()?.let { viewerId ->
                    appendMessage(viewerId, conversationId, message)
                }
                emit(message)
            }
        } finally {
            runCatching { realtimeClient.realtime.removeChannel(channel) }
        }
    }

    fun observeConversationChanges(): Flow<Unit> = flow {
        if (!configured) return@flow

        val channel = realtimeClient.channel("community-" + UUID.randomUUID())
        val messageInserts = channel
            .postgresChangeFlow<PostgresAction.Insert>(schema = "public") {
                table = "messages"
            }
            .map { Unit }
        val conversationInserts = channel
            .postgresChangeFlow<PostgresAction.Insert>(schema = "public") {
                table = "conversations"
            }
            .map { Unit }
        val conversationUpdates = channel
            .postgresChangeFlow<PostgresAction.Update>(schema = "public") {
                table = "conversations"
            }
            .map { Unit }

        try {
            channel.subscribe(blockUntilSubscribed = true)
            merge(messageInserts, conversationInserts, conversationUpdates).collect {
                emit(Unit)
            }
        } finally {
            runCatching { realtimeClient.realtime.removeChannel(channel) }
        }
    }

    suspend fun touchLastSeen() {
        if (!configured) return
        val session = sessionStore.read() ?: return
        runCatching {
            client.post("$supabaseUrl/rest/v1/rpc/touch_last_seen") {
                commonHeaders(session.accessToken)
                header("Content-Type", "application/json")
                setBody(emptyMap<String, String>())
            }
        }
    }

    suspend fun loadConversations(): List<CommunityConversation> {
        val firstSession = sessionStore.read() ?: return emptyList()
        val userId = firstSession.user?.id ?: return emptyList()
        val fullSelect = "id,user_a,user_b,status,requested_by,last_message_at,last_message_preview,last_message_sender,pinned_by_a,pinned_by_b,unread_a,unread_b"
        val minimalSelect = "id,user_a,user_b,status,requested_by,last_message_at"

        suspend fun fetchRows(token: String, select: String): List<CommunityConversationRow>? {
            if (!configured) return null
            return runCatching {
                val response = client.get("$supabaseUrl/rest/v1/conversations") {
                    commonHeaders(token)
                    url.parameters.append("select", select)
                    url.parameters.append("or", "(user_a.eq.$userId,user_b.eq.$userId)")
                    url.parameters.append("order", "last_message_at.desc")
                    url.parameters.append("limit", "100")
                }
                if (response.status.value in 200..299) {
                    response.body<List<CommunityConversationRow>>()
                } else {
                    null
                }
            }.getOrNull()
        }

        var activeSession = firstSession
        var rows = fetchRows(firstSession.accessToken, fullSelect)
            ?: fetchRows(firstSession.accessToken, minimalSelect)

        if (rows == null) {
            refreshStoredSession(firstSession.accessToken)?.let { refreshed ->
                if (refreshed.user?.id == userId) {
                    activeSession = refreshed
                    rows = fetchRows(refreshed.accessToken, fullSelect)
                        ?: fetchRows(refreshed.accessToken, minimalSelect)
                }
            }
        }

        if (rows == null || rows.isEmpty()) {
            delay(250)
            val latestSession = sessionStore.read()
            if (
                latestSession?.user?.id == userId &&
                latestSession.accessToken != activeSession.accessToken
            ) {
                activeSession = latestSession
                rows = fetchRows(latestSession.accessToken, fullSelect)
                    ?: fetchRows(latestSession.accessToken, minimalSelect)
            }
        }

        var siteProfiles = emptyMap<String, CommunityProfile>()
        if (rows == null || rows.isEmpty()) {
            loadSiteCommunity(activeSession.accessToken)?.let { site ->
                if (site.conversations.isNotEmpty()) {
                    rows = site.conversations
                    siteProfiles = site.profiles.associateBy(CommunityProfile::id)
                }
            }
        }

        val resolvedRows = rows.orEmpty()
        if (resolvedRows.isEmpty()) return cachedConversations(userId)

        val otherIds = resolvedRows
            .map { if (it.userA == userId) it.userB else it.userA }
            .distinct()
        val profiles = if (siteProfiles.isNotEmpty()) {
            siteProfiles
        } else {
            loadChatProfiles(otherIds, activeSession.accessToken, userId)
                .associateBy(CommunityProfile::id)
        }

        val conversations = resolvedRows.map { row ->
            val isA = row.userA == userId
            val otherId = if (isA) row.userB else row.userA
            CommunityConversation(
                id = row.id,
                userA = row.userA,
                userB = row.userB,
                status = row.status,
                requestedBy = row.requestedBy,
                lastMessageAt = row.lastMessageAt,
                lastMessagePreview = row.lastMessagePreview,
                lastMessageSender = row.lastMessageSender,
                pinned = if (isA) row.pinnedByA else row.pinnedByB,
                unread = if (isA) row.unreadA else row.unreadB,
                otherProfile = profiles[otherId],
            )
        }.sortedWith(
            compareByDescending<CommunityConversation> { it.pinned }
                .thenByDescending { it.lastMessageAt.orEmpty() },
        )
        conversations.forEach { putConversation(userId, it) }
        return conversations
    }

    suspend fun loadConversation(conversationId: String): CommunityConversation? {
        if (conversationId.isBlank()) return null
        val firstSession = sessionStore.read() ?: return null
        val userId = firstSession.user?.id ?: return null
        val select = "id,user_a,user_b,status,requested_by,last_message_at,last_message_preview,last_message_sender,pinned_by_a,pinned_by_b,unread_a,unread_b"

        suspend fun fetch(token: String): CommunityConversationRow? {
            if (!configured) return null
            return runCatching {
                val response = client.get("$supabaseUrl/rest/v1/conversations") {
                    commonHeaders(token)
                    url.parameters.append("select", select)
                    url.parameters.append("id", "eq.$conversationId")
                    url.parameters.append("limit", "1")
                }
                if (response.status.value in 200..299) {
                    response.body<List<CommunityConversationRow>>().firstOrNull()
                } else {
                    null
                }
            }.getOrNull()
        }

        var activeSession = firstSession
        var row = fetch(activeSession.accessToken)
        if (row == null) {
            refreshStoredSession(activeSession.accessToken)?.let { refreshed ->
                if (refreshed.user?.id == userId) {
                    activeSession = refreshed
                    row = fetch(refreshed.accessToken)
                }
            }
        }

        var siteProfile: CommunityProfile? = null
        if (row == null) {
            loadSiteCommunity(activeSession.accessToken, conversationId)?.let { site ->
                row = site.conversation
                val resolved = row
                if (resolved != null) {
                    val otherId = if (resolved.userA == userId) resolved.userB else resolved.userA
                    siteProfile = site.profiles.firstOrNull { it.id == otherId }
                }
            }
        }

        val resolvedRow = row ?: return cachedConversation(userId, conversationId)
        if (resolvedRow.userA != userId && resolvedRow.userB != userId) return null

        val isA = resolvedRow.userA == userId
        val otherId = if (isA) resolvedRow.userB else resolvedRow.userA
        val otherProfile = siteProfile ?: loadChatProfiles(
            listOf(otherId),
            activeSession.accessToken,
            userId,
        ).firstOrNull()

        return CommunityConversation(
            id = resolvedRow.id,
            userA = resolvedRow.userA,
            userB = resolvedRow.userB,
            status = resolvedRow.status,
            requestedBy = resolvedRow.requestedBy,
            lastMessageAt = resolvedRow.lastMessageAt,
            lastMessagePreview = resolvedRow.lastMessagePreview,
            lastMessageSender = resolvedRow.lastMessageSender,
            pinned = if (isA) resolvedRow.pinnedByA else resolvedRow.pinnedByB,
            unread = if (isA) resolvedRow.unreadA else resolvedRow.unreadB,
            otherProfile = otherProfile,
        ).also { putConversation(userId, it) }
    }

    suspend fun searchProfiles(query: String = "", limit: Int = 30): List<CommunityProfile> {
        val cached = cachedProfiles(query, limit)
        if (!configured) return cached
        val session = sessionStore.read() ?: return cached
        val userId = session.user?.id ?: return cached
        return runCatching {
            val response = client.get("$supabaseUrl/rest/v1/profiles_public") {
                header("apikey", anonKey)
                bearerAuth(anonKey)
                url.parameters.append(
                    "select",
                    "id,display_name,avatar_url,bio,verification_type,is_admin",
                )
                url.parameters.append("id", "neq.$userId")
                val term = query.trim()
                if (term.isNotBlank()) url.parameters.append("display_name", "ilike.%$term%")
                url.parameters.append("order", "display_name.asc")
                url.parameters.append("limit", limit.coerceIn(1, 50).toString())
            }
            if (response.status.value in 200..299) {
                response.body<List<CommunityProfile>>().also { profiles ->
                    profiles.forEach { profile ->
                        publicProfileCache[profile.id] = profile.copy(lastSeenAt = null)
                    }
                }
            } else {
                cached
            }
        }.getOrElse { cached }
    }

    suspend fun startConversation(targetUserId: String): Result<String> = runCatching {
        require(configured && targetUserId.isNotBlank()) { "Usuário inválido." }
        val session = sessionStore.read() ?: error("Faça login para iniciar uma conversa.")
        val response = client.post("$supabaseUrl/rest/v1/rpc/start_conversation") {
            commonHeaders(session.accessToken)
            header("Content-Type", "application/json")
            setBody(mapOf("target_user_id" to targetUserId))
        }
        if (response.status.value !in 200..299) {
            error(response.bodyAsText().ifBlank { "Não foi possível iniciar a conversa." })
        }
        response.body<String>()
    }

    suspend fun acceptConversation(conversationId: String): Boolean {
        if (!configured || conversationId.isBlank()) return false
        val session = sessionStore.read() ?: return false
        val response = client.patch("$supabaseUrl/rest/v1/conversations") {
            commonHeaders(session.accessToken)
            header("Content-Type", "application/json")
            header("Prefer", "return=minimal")
            url.parameters.append("id", "eq.$conversationId")
            setBody(mapOf("status" to "accepted"))
        }
        return response.status.value in 200..299
    }

    suspend fun loadMessages(conversationId: String): List<CommunityMessage> {
        if (conversationId.isBlank()) return emptyList()
        val firstSession = sessionStore.read() ?: return emptyList()
        val userId = firstSession.user?.id ?: return emptyList()

        suspend fun fetch(token: String): List<CommunityMessage>? {
            if (!configured) return null
            return runCatching {
                val response = client.get("$supabaseUrl/rest/v1/messages") {
                    commonHeaders(token)
                    url.parameters.append(
                        "select",
                        "id,conversation_id,sender_id,content,created_at,read_at,delivered_at,reply_to_id,attachment_type,attachment_url,is_flagged",
                    )
                    url.parameters.append("conversation_id", "eq.$conversationId")
                    url.parameters.append("order", "created_at.desc")
                    url.parameters.append("limit", "100")
                }
                if (response.status.value !in 200..299) null
                else response.body<List<CommunityMessage>>().asReversed()
            }.getOrNull()
        }

        var activeSession = firstSession
        var messages = fetch(firstSession.accessToken)
        if (messages == null) {
            refreshStoredSession(firstSession.accessToken)?.let { refreshed ->
                if (refreshed.user?.id == userId) {
                    activeSession = refreshed
                    messages = fetch(refreshed.accessToken)
                }
            }
        }

        if (messages == null) {
            messages = loadSiteCommunity(
                activeSession.accessToken,
                conversationId,
            )?.messages
        }

        return messages
            ?.also { putMessages(userId, conversationId, it) }
            ?: cachedMessages(userId, conversationId)
    }

    suspend fun sendMessage(
        conversationId: String,
        content: String,
    ): Result<CommunityMessage> = runCatching {
        require(conversationId.isNotBlank() && content.isNotBlank()) {
            "Mensagem inválida."
        }
        val firstSession = sessionStore.read() ?: error("Faça login para enviar mensagens.")
        val userId = firstSession.user?.id ?: error("Usuário inválido.")
        val text = content.trim()

        suspend fun sendDirect(token: String): CommunityMessage? {
            if (!configured) return null
            return runCatching {
                val response = client.post("$supabaseUrl/rest/v1/messages") {
                    commonHeaders(token)
                    header("Content-Type", "application/json")
                    header("Prefer", "return=representation")
                    setBody(CommunityMessageInsert(conversationId, userId, text))
                }
                if (response.status.value !in 200..299) return@runCatching null
                response.body<List<CommunityMessage>>().firstOrNull()
            }.getOrNull()
        }

        var activeSession = firstSession
        var sent = sendDirect(firstSession.accessToken)
        if (sent == null) {
            refreshStoredSession(firstSession.accessToken)?.let { refreshed ->
                if (refreshed.user?.id == userId) {
                    activeSession = refreshed
                    sent = sendDirect(refreshed.accessToken)
                }
            }
        }
        if (sent == null) {
            sent = sendMessageThroughSite(
                activeSession.accessToken,
                conversationId,
                text,
            )
        }

        sent?.also { appendMessage(userId, conversationId, it) }
            ?: error("Não foi possível enviar a mensagem.")
    }

    suspend fun sendAttachment(
        conversationId: String,
        contentUri: Uri,
        contentType: String,
        attachmentType: String,
        extension: String,
    ): Result<CommunityMessage> = runCatching {
        require(configured && conversationId.isNotBlank()) { "Conversa inválida." }
        require(attachmentType in setOf("image", "video", "audio")) { "Tipo de anexo inválido." }
        val session = sessionStore.read() ?: error("Faça login para enviar arquivos.")
        val userId = session.user?.id ?: error("Usuário inválido.")
        val safeExtension = extension.lowercase().replace(Regex("[^a-z0-9]"), "").take(5)
            .ifBlank {
                when (attachmentType) {
                    "image" -> "jpg"
                    "video" -> "mp4"
                    else -> "m4a"
                }
            }
        val objectLength = runCatching {
            appContext.contentResolver.openAssetFileDescriptor(contentUri, "r")
                ?.use { descriptor -> descriptor.length.takeIf { it >= 0 } }
        }.getOrNull()
        val maxBytes = when (attachmentType) {
            "image" -> 8L * 1024 * 1024
            "video" -> 50L * 1024 * 1024
            else -> 15L * 1024 * 1024
        }
        if (objectLength != null && objectLength > maxBytes) {
            error(
                when (attachmentType) {
                    "image" -> "Imagem muito grande. O limite é 8 MB."
                    "video" -> "Vídeo muito grande. O limite é 50 MB."
                    else -> "Áudio muito grande. O limite é 15 MB."
                },
            )
        }

        val path = "$conversationId/${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(8)}.$safeExtension"
        val resolvedContentType = runCatching { ContentType.parse(contentType) }
            .getOrDefault(ContentType.Application.OctetStream)

        val upload = client.post("$supabaseUrl/storage/v1/object/chat-media/$path") {
            commonHeaders(session.accessToken)
            header("x-upsert", "false")
            timeout {
                requestTimeoutMillis = 5 * 60_000
                socketTimeoutMillis = 5 * 60_000
            }
            setBody(
                object : OutgoingContent.ReadChannelContent() {
                    override val contentType: ContentType = resolvedContentType
                    override val contentLength: Long? = objectLength

                    override fun readFrom(): ByteReadChannel {
                        val stream = appContext.contentResolver.openInputStream(contentUri)
                            ?: error("Não foi possível abrir o arquivo selecionado.")
                        return stream.toByteReadChannel()
                    }
                },
            )
        }
        if (upload.status.value !in 200..299) {
            error(upload.bodyAsText().ifBlank { "Falha ao enviar o arquivo." })
        }

        val insert = client.post("$supabaseUrl/rest/v1/messages") {
            commonHeaders(session.accessToken)
            header("Content-Type", "application/json")
            header("Prefer", "return=representation")
            setBody(
                CommunityMessageInsert(
                    conversationId = conversationId,
                    senderId = userId,
                    attachmentType = attachmentType,
                    attachmentUrl = path,
                ),
            )
        }
        if (insert.status.value !in 200..299) {
            runCatching {
                client.delete("$supabaseUrl/storage/v1/object/chat-media/$path") {
                    commonHeaders(session.accessToken)
                }
            }
            error(insert.bodyAsText().ifBlank { "Falha ao criar a mensagem com o anexo." })
        }
        insert.body<List<CommunityMessage>>().firstOrNull()
            ?.also { appendMessage(userId, conversationId, it) }
            ?: error("O arquivo foi enviado, mas a mensagem não retornou do servidor.")
    }

    suspend fun signedMediaUrl(path: String): String? {
        if (!configured || path.isBlank()) return null
        val session = sessionStore.read() ?: return null
        return runCatching {
            val response = client.post("$supabaseUrl/storage/v1/object/sign/chat-media/$path") {
                commonHeaders(session.accessToken)
                header("Content-Type", "application/json")
                setBody(mapOf("expiresIn" to 3600))
            }
            if (response.status.value !in 200..299) return@runCatching null
            val raw = response.bodyAsText()
            val node = wireJson.parseToJsonElement(raw).jsonObject
            val signed = node["signedURL"]?.jsonPrimitive?.contentOrNull
                ?: node["signedUrl"]?.jsonPrimitive?.contentOrNull
                ?: return@runCatching null
            if (signed.startsWith("http://") || signed.startsWith("https://")) signed
            else "$supabaseUrl$signed"
        }.getOrNull()
    }

    suspend fun isUserBlocked(targetUserId: String): Boolean {
        if (!configured || targetUserId.isBlank()) return false
        val session = sessionStore.read() ?: return false
        val userId = session.user?.id ?: return false
        if (targetUserId == userId) return false
        return runCatching {
            val response = client.get("$supabaseUrl/rest/v1/blocked_users") {
                commonHeaders(session.accessToken)
                url.parameters.append("select", "id")
                url.parameters.append("blocker_id", "eq.$userId")
                url.parameters.append("blocked_id", "eq.$targetUserId")
                url.parameters.append("limit", "1")
            }
            response.status.value in 200..299 && response.body<List<CommunityBlockRow>>().isNotEmpty()
        }.getOrDefault(false)
    }

    suspend fun setUserBlocked(targetUserId: String, blocked: Boolean): Boolean {
        if (!configured || targetUserId.isBlank()) return false
        val session = sessionStore.read() ?: return false
        val userId = session.user?.id ?: return false
        if (targetUserId == userId) return false
        val rpc = if (blocked) "block_user" else "unblock_user"
        val response = client.post("$supabaseUrl/rest/v1/rpc/$rpc") {
            commonHeaders(session.accessToken)
            header("Content-Type", "application/json")
            setBody(mapOf("target_user_id" to targetUserId))
        }
        return (response.status.value in 200..299).also { saved ->
            if (saved) AccountSettingsRepository.invalidate(userId)
        }
    }

    suspend fun setConversationPinned(conversationId: String, pinned: Boolean): Boolean {
        if (!configured || conversationId.isBlank()) return false
        val session = sessionStore.read() ?: return false
        val response = client.post("$supabaseUrl/rest/v1/rpc/toggle_pin_conversation") {
            commonHeaders(session.accessToken)
            header("Content-Type", "application/json")
            setBody(mapOf("conv_id" to conversationId, "pin" to pinned))
        }
        return response.status.value in 200..299
    }

    suspend fun reportUser(conversationId: String, reportedUserId: String, reason: String): Boolean {
        if (!configured || conversationId.isBlank() || reportedUserId.isBlank() || reason.isBlank()) return false
        val session = sessionStore.read() ?: return false
        val userId = session.user?.id ?: return false
        if (reportedUserId == userId) return false
        val response = client.post("$supabaseUrl/rest/v1/user_reports") {
            commonHeaders(session.accessToken)
            header("Content-Type", "application/json")
            header("Prefer", "return=minimal")
            setBody(
                CommunityUserReportInsert(
                    reporterId = userId,
                    reportedUserId = reportedUserId,
                    conversationId = conversationId,
                    reason = reason.trim().take(500),
                ),
            )
        }
        return response.status.value in 200..299
    }

    suspend fun markRead(conversationId: String) {
        if (!configured || conversationId.isBlank()) return
        val session = sessionStore.read() ?: return
        val userId = session.user?.id ?: return
        runCatching {
            client.patch("$supabaseUrl/rest/v1/messages") {
                commonHeaders(session.accessToken)
                header("Content-Type", "application/json")
                header("Prefer", "return=minimal")
                url.parameters.append("conversation_id", "eq.$conversationId")
                url.parameters.append("sender_id", "neq.$userId")
                url.parameters.append("read_at", "is.null")
                setBody(mapOf("read_at" to Instant.now().toString()))
            }
        }
    }

    fun close() {
        if (realtimeClientHolder.isInitialized()) {
            runCatching { realtimeClient.realtime.disconnect() }
        }
        client.close()
    }

    private suspend fun loadChatProfiles(
        ids: List<String>,
        token: String,
        viewerId: String,
    ): List<CommunityProfile> {
        if (ids.isEmpty()) return emptyList()

        val uniqueIds = ids.distinct()
        val now = System.currentTimeMillis()
        val missingIds = uniqueIds.filter { id ->
            val key = profileCacheKey(viewerId, id)
            val cachedAt = chatProfileCachedAt[key] ?: 0L
            chatProfileCache[key] == null || now - cachedAt >= PROFILE_CACHE_TTL_MS
        }

        if (missingIds.isNotEmpty()) {
            val chatProfiles = runCatching {
                val response = client.get("$supabaseUrl/rest/v1/profiles_chat") {
                    commonHeaders(token)
                    url.parameters.append(
                        "select",
                        "id,display_name,avatar_url,bio,verification_type,is_admin,last_seen_at",
                    )
                    url.parameters.append("id", "in.(${missingIds.joinToString(",")})")
                }
                if (response.status.value in 200..299) {
                    response.body<List<CommunityProfile>>()
                } else {
                    emptyList()
                }
            }.getOrElse { emptyList() }

            val resolvedProfiles = if (chatProfiles.isNotEmpty()) {
                chatProfiles
            } else {
                runCatching {
                    val response = client.get("$supabaseUrl/rest/v1/profiles_public") {
                        header("apikey", anonKey)
                        bearerAuth(anonKey)
                        url.parameters.append(
                            "select",
                            "id,display_name,avatar_url,bio,verification_type,is_admin",
                        )
                        url.parameters.append("id", "in.(${missingIds.joinToString(",")})")
                    }
                    if (response.status.value in 200..299) {
                        response.body<List<CommunityProfile>>()
                    } else {
                        emptyList()
                    }
                }.getOrElse { emptyList() }
            }

            resolvedProfiles.forEach { profile ->
                val key = profileCacheKey(viewerId, profile.id)
                chatProfileCache[key] = profile
                chatProfileCachedAt[key] = now
                publicProfileCache[profile.id] = profile.copy(lastSeenAt = null)
            }
        }

        return uniqueIds.mapNotNull { id ->
            chatProfileCache[profileCacheKey(viewerId, id)] ?: publicProfileCache[id]
        }
    }

    private suspend fun refreshStoredSession(expectedAccessToken: String): AuthSession? =
        sessionRefreshMutex.withLock {
            val latest = sessionStore.read() ?: return@withLock null
            if (latest.accessToken != expectedAccessToken) return@withLock latest
            val refreshToken = latest.refreshToken ?: return@withLock null

            runCatching {
                val response = client.post("$supabaseUrl/auth/v1/token?grant_type=refresh_token") {
                    header("apikey", anonKey)
                    header("Content-Type", "application/json")
                    setBody(RefreshTokenRequest(refreshToken))
                }
                if (response.status.value !in 200..299) return@runCatching null
                val refreshed = response.body<AuthSession>()
                val normalized = if (refreshed.user == null) {
                    refreshed.copy(user = latest.user)
                } else {
                    refreshed
                }
                sessionStore.write(normalized)
                normalized
            }.getOrNull()
        }

    private fun io.ktor.client.request.HttpRequestBuilder.commonHeaders(token: String) {
        header("apikey", anonKey)
        bearerAuth(token)
    }
}
