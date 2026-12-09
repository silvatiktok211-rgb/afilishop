package com.afilishop.app.data

import android.content.Context
import android.net.Uri
import com.afilishop.app.model.AuthSession
import kotlinx.coroutines.async
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import io.ktor.client.statement.HttpResponse
import com.afilishop.app.BuildConfig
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
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

@Serializable
data class ChatTypingState(
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("typing_until") val typingUntil: String,
)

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
private data class TogglePinConversationRequest(
    @SerialName("conv_id") val conversationId: String,
    val pin: Boolean,
)

@Serializable
private data class SetConversationHiddenRequest(
    @SerialName("_conversation_id") val conversationId: String,
    @SerialName("_hidden") val hidden: Boolean,
)

@Serializable
private data class UnreadConversationRow(
    val id: String,
    @SerialName("last_message_at") val lastMessageAt: String? = null,
)

@Serializable
private data class UnreadMessageId(val id: String, @SerialName("conversation_id") val conversationId: String? = null)

@Serializable
private data class ConversationUserStateRow(
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("hidden_at") val hiddenAt: String? = null,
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
    val moderationLocked: Boolean = false,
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
    @SerialName("likes_count") val likesCount: Int = 0,
    @SerialName("edited_at") val editedAt: String? = null,
    @SerialName("deleted_at") val deletedAt: String? = null,
    val liked: Boolean = false,
    @SerialName("attachment_type") val attachmentType: String? = null,
    @SerialName("attachment_url") val attachmentUrl: String? = null,
    @SerialName("is_flagged") val isFlagged: Boolean = false,
)

@Serializable
private data class CommunityMessageInsert(
    val id: String,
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

@Serializable
private data class CommunityBridgeResponse(
    val ok: Boolean = false,
    val conversation: CommunityConversationRow? = null,
    val conversationId: String? = null,
    val conversations: List<CommunityConversationRow> = emptyList(),
    val profiles: List<CommunityProfile> = emptyList(),
    val messages: List<CommunityMessage> = emptyList(),
    val message: CommunityMessage? = null,
)

@Serializable
private data class CommunityBridgeAction(
    val action: String,
    val conversationId: String? = null,
    val content: String? = null,
    val targetUserId: String? = null,
)

class ChatModerationPause(val until: Long, message: String) : Exception(message)
class ChatAttachmentFailure(message: String) : Exception(message)
class ChatSendRejected(message: String) : Exception(message)

class CommunityRepository(context: Context) {
    companion object {
        private val conversationCache = ConcurrentHashMap<String, CommunityConversation>()
        // Account-scoped confirmed snapshots survive navigation and repository recreation.
        // Never replace a confirmed read with a stale denormalized unread_a/unread_b.
        private val confirmedUnread = ConcurrentHashMap<String, Pair<String?, Int>>()
        private val inboxUnreadMutex = Mutex()

        private fun withConfirmedUnread(viewer: String, row: CommunityConversation): CommunityConversation {
            if (row.moderationLocked) return row.copy(unread = 0)
            val known = confirmedUnread[cacheKey(viewer, row.id)]
            return if (known != null && known.first == row.lastMessageAt)
                row.copy(unread = known.second) else row
        }
        private val messageCache = ConcurrentHashMap<String, List<CommunityMessage>>()
        private val chatProfileCache = ConcurrentHashMap<String, CommunityProfile>()
        private val chatProfileCachedAt = ConcurrentHashMap<String, Long>()
        private val publicProfileCache = ConcurrentHashMap<String, CommunityProfile>()
        private const val PROFILE_CACHE_TTL_MS = 60_000L

        private fun cacheKey(viewerId: String, conversationId: String) =
            "$viewerId:$conversationId"

        private fun profileCacheKey(viewerId: String, profileId: String) =
            "$viewerId:$profileId"

        fun cachedConversation(viewerId: String?, conversationId: String): CommunityConversation? {
            if (viewerId.isNullOrBlank() || conversationId.isBlank()) return null
            return conversationCache[cacheKey(viewerId, conversationId)]?.let { withConfirmedUnread(viewerId, it) }
        }

        fun cachedConversations(viewerId: String?): List<CommunityConversation> {
            if (viewerId.isNullOrBlank()) return emptyList()
            val prefix = "$viewerId:"
            return conversationCache
                .filterKeys { it.startsWith(prefix) }
                .values
                .map { withConfirmedUnread(viewerId, it) }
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
            conversationCache[cacheKey(viewerId, conversation.id)] = withConfirmedUnread(viewerId, conversation)
        }

        private fun removeConversation(viewerId: String, conversationId: String) {
            conversationCache.remove(cacheKey(viewerId, conversationId))
            confirmedUnread.remove(cacheKey(viewerId, conversationId))
            messageCache.remove(cacheKey(viewerId, conversationId))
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
            val current = messageCache[key].orEmpty().filterNot { it.id == message.id }
            messageCache[key] = if (message.deletedAt != null) {
                current
            } else {
                (current + message)
                    .distinctBy { it.id }
                    .sortedBy { it.createdAt.orEmpty() }
            }
        }

        private fun removeMessage(
            viewerId: String,
            conversationId: String,
            messageId: String,
        ) {
            val key = cacheKey(viewerId, conversationId)
            messageCache[key] = messageCache[key].orEmpty().filterNot { it.id == messageId }
        }
    }
    private val appContext = context.applicationContext
    private val supabaseUrl = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val anonKey = BuildConfig.SUPABASE_ANON_KEY
    private val configured = supabaseUrl.isNotBlank() && anonKey.isNotBlank()
    private val sessionStore = SessionStore(appContext)
    private val visibilityStore = ConversationVisibilityStore(appContext)
    private val sessionRefresh = SessionRefreshCoordinator()
    private val wireJson = Json { ignoreUnknownKeys = true; isLenient = true; explicitNulls = false }
    private val realtimeClientHolder = lazy {
        createSupabaseClient(supabaseUrl, anonKey) {
            httpEngine = OkHttp.create {
                config {
                    dns(AfiliShopDns)
                }
            }
            accessToken = { sessionStore.read()?.accessToken }
            install(Realtime)
        }
    }
    private val realtimeClient
        get() = realtimeClientHolder.value
    private val client = HttpClient(OkHttp) {
        engine {
            config {
                dns(AfiliShopDns)
            }
        }
        install(ContentNegotiation) { json(wireJson) }
        install(HttpTimeout) {
            requestTimeoutMillis = 12_000
            connectTimeoutMillis = 6_000
            socketTimeoutMillis = 12_000
        }
        expectSuccess = false
    }

    suspend fun currentUserId(): String? = sessionStore.read()?.user?.id

    private suspend fun loadCommunityBridge(conversationId: String? = null): CommunityBridgeResponse? {
        // Lovable pode estar pausado; comunidade usa somente Supabase direto.
        return null
    }

    private suspend fun searchProfilesBridge(
        query: String,
        limit: Int,
    ): List<CommunityProfile>? {
        // Compatibilidade de assinatura: fallback web desativado.
        return null
    }

    private suspend fun communityActionBridge(
        action: String,
        conversationId: String? = null,
        targetUserId: String? = null,
    ): CommunityBridgeResponse? {
        // Operações são executadas pelas tabelas/RPCs do Supabase.
        return null
    }

    private suspend fun sendMessageBridge(
        conversationId: String,
        content: String,
    ): CommunityMessage? {
        // Mensagens são gravadas diretamente no Supabase.
        return null
    }

    private suspend fun loadConversationStates(
        userId: String,
        conversationIds: List<String>,
        accessToken: String,
    ): Map<String, ConversationUserStateRow> {
        if (conversationIds.isEmpty()) return emptyMap()
        return runCatching {
            val response = client.get("$supabaseUrl/rest/v1/conversation_user_states") {
                commonHeaders(accessToken)
                url.parameters.append("select", "conversation_id,user_id,hidden_at")
                url.parameters.append("user_id", "eq.$userId")
                url.parameters.append("conversation_id", "in.(${conversationIds.joinToString(",")})")
            }
            if (response.status.value in 200..299) {
                response.body<List<ConversationUserStateRow>>().associateBy { it.conversationId }
            } else {
                emptyMap()
            }
        }.getOrElse { emptyMap() }
    }

    private fun isHiddenForViewer(row: CommunityConversationRow, state: ConversationUserStateRow?, userId: String): Boolean =
        conversationHiddenAt(state?.hiddenAt, row.lastMessageAt) ||
            conversationHiddenAt(visibilityStore.hiddenAt(userId, row.id), row.lastMessageAt)

    private suspend fun authorizedRequest(request: suspend (String?) -> HttpResponse): HttpResponse {
        val session = sessionStore.read() ?: error("Entre novamente para continuar.")
        return requestWithSessionRefresh(session.accessToken, request) { stale ->
            sessionRefresh.refresh(stale, { sessionStore.read() }) {
                runCatching {
                    val stored = sessionStore.read() ?: error("Entre novamente para continuar.")
                    val refreshToken = stored.refreshToken?.takeIf(String::isNotBlank)
                        ?: error("Entre novamente para continuar.")
                    val response = client.post("$supabaseUrl/auth/v1/token?grant_type=refresh_token") {
                        header("apikey", anonKey)
                        header("Content-Type", "application/json")
                        setBody(mapOf("refresh_token" to refreshToken))
                    }
                    if (response.status.value !in 200..299) {
                        throw BackendFailure.http(response.status.value, "sessão", response.bodyAsText())
                    }
                    response.body<AuthSession>().also { sessionStore.write(it) }
                }.onFailure { if (it is CancellationException) throw it }
            }
        }
    }

    private fun mapConversations(
        rows: List<CommunityConversationRow>,
        profiles: Map<String, CommunityProfile>,
        userId: String,
    ): List<CommunityConversation> = rows.filter { row ->
        (row.userA == userId || row.userB == userId) &&
            !conversationHiddenAt(visibilityStore.hiddenAt(userId, row.id), row.lastMessageAt)
    }.map { row ->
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
            moderationLocked = row.moderationLocked,
        )
    }.map { withConfirmedUnread(userId, it) }.sortedWith(
        compareByDescending<CommunityConversation> { it.pinned }
            .thenByDescending { it.lastMessageAt.orEmpty() },
    ).also { conversations ->
        conversations.forEach { putConversation(userId, it) }
    }

    fun observeMessages(conversationId: String): Flow<CommunityMessage> = flow {
        if (!configured || conversationId.isBlank()) return@flow

        val channel = realtimeClient.channel("chat-" + conversationId + "-" + UUID.randomUUID())
        val inserts = channel.postgresChangeFlow<PostgresAction.Insert>(schema = "public") {
            table = "messages"
            filter("conversation_id", FilterOperator.EQ, conversationId)
        }

        val updates = channel.postgresChangeFlow<PostgresAction.Update>(schema = "public") {
            table = "messages"
            filter("conversation_id", FilterOperator.EQ, conversationId)
        }
        val changes = merge(inserts.map { it.decodeRecordOrNull<CommunityMessage>() }, updates.map { it.decodeRecordOrNull<CommunityMessage>() })
        try {
            channel.subscribe(blockUntilSubscribed = true)
            changes.collect { record ->
                val message = record ?: return@collect
                if (message.conversationId != conversationId) return@collect
                currentUserId()?.let { viewerId ->
                    if (message.deletedAt != null) {
                        removeMessage(viewerId, conversationId, message.id)
                    } else {
                        appendMessage(viewerId, conversationId, message)
                    }
                }
                if (message.deletedAt != null) {
                    emit(message.copy(liked = false, likesCount = 0))
                    return@collect
                }
                val enriched = if (message.likesCount > 0) {
                    val state = interactionRpc<List<com.afilishop.app.model.SocialLikeState>>("social_likes_get",
                        kotlinx.serialization.json.JsonObject(mapOf("_kind" to kotlinx.serialization.json.JsonPrimitive("message"),
                            "_ids" to kotlinx.serialization.json.JsonArray(listOf(kotlinx.serialization.json.JsonPrimitive(message.id)))))).singleOrNull()
                    message.copy(liked = state?.liked ?: false, likesCount = state?.likesCount ?: message.likesCount)
                } else message.copy(liked = false)
                emit(enriched)
            }
        } finally {
            runCatching { realtimeClient.realtime.removeChannel(channel) }
        }
    }

    /** Send only an expiring boolean signal; never transmit an unsent message or keystroke. */
    suspend fun setChatTyping(conversationId: String, typing: Boolean): Boolean {
        if (!configured || conversationId.isBlank()) return false
        return try {
            kotlinx.coroutines.withTimeoutOrNull(2_500L) {
                interactionRpc<Boolean>("set_chat_typing", kotlinx.serialization.json.JsonObject(mapOf(
                    "_conversation_id" to kotlinx.serialization.json.JsonPrimitive(conversationId),
                    "_typing" to kotlinx.serialization.json.JsonPrimitive(typing),
                )))
            } ?: false
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false // Optional presence signal never affects actual messages.
        }
    }

    fun observeChatTyping(conversationId: String, peerId: String): Flow<ChatTypingState> = flow {
        if (!configured || conversationId.isBlank() || peerId.isBlank() || peerId == currentUserId()) return@flow
        val channel = realtimeClient.channel("chat-typing-$conversationId-${UUID.randomUUID()}")
        val inserts = channel.postgresChangeFlow<PostgresAction.Insert>(schema = "public") {
            table = "chat_typing_state"
            filter("conversation_id", FilterOperator.EQ, conversationId)
        }
        val updates = channel.postgresChangeFlow<PostgresAction.Update>(schema = "public") {
            table = "chat_typing_state"
            filter("conversation_id", FilterOperator.EQ, conversationId)
        }
        try {
            channel.subscribe(blockUntilSubscribed = true)
            merge(inserts.map { it.decodeRecordOrNull<ChatTypingState>() },
                updates.map { it.decodeRecordOrNull<ChatTypingState>() }).collect { state ->
                if (state != null && state.conversationId == conversationId && state.userId == peerId) emit(state)
            }
        } finally {
            runCatching { realtimeClient.realtime.removeChannel(channel) }
        }
    }

    fun observeConversationChanges(includeMessageReceipts: Boolean = false): Flow<Unit> = flow {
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

        val changes = mutableListOf(messageInserts, conversationInserts, conversationUpdates)
        if (includeMessageReceipts) {
            changes += channel.postgresChangeFlow<PostgresAction.Update>(schema = "public") {
                table = "messages"
            }.map { Unit }
            changes += channel.postgresChangeFlow<PostgresAction.Delete>(schema = "public") {
                table = "messages"
            }.map { Unit }
            changes += channel.postgresChangeFlow<PostgresAction.Update>(schema = "public") {
                table = "conversation_user_states"
            }.map { Unit }
            changes += channel.postgresChangeFlow<PostgresAction.Insert>(schema = "public") {
                table = "conversation_user_states"
            }.map { Unit }
        }
        try {
            channel.subscribe(blockUntilSubscribed = true)
            merge(*changes.toTypedArray()).collect {
                emit(Unit)
            }
        } finally {
            runCatching { realtimeClient.realtime.removeChannel(channel) }
        }
    }

    /** Refresh both acceptance and safety, scoped to the authenticated participant. */
    fun observeConversationState(conversationId: String): Flow<CommunityConversation> = flow {
        if (!configured || conversationId.isBlank()) return@flow
        val channel = realtimeClient.channel("chat-safety-$conversationId-${UUID.randomUUID()}")
        val changes = channel.postgresChangeFlow<PostgresAction.Update>(schema = "public") {
            table = "conversations"
            filter("id", FilterOperator.EQ, conversationId)
        }
        try {
            channel.subscribe(blockUntilSubscribed = true)
            changes.collect { update ->
                update.decodeRecordOrNull<CommunityConversationRow>()?.let { row ->
                    val viewer = currentUserId() ?: return@collect
                    if (row.id != conversationId || (row.userA != viewer && row.userB != viewer)) return@collect
                    val cached = cachedConversation(viewer, conversationId)
                    val profiles = listOfNotNull(cached?.otherProfile).associateBy { it.id }
                    val updated = mapConversations(listOf(row), profiles, viewer).firstOrNull() ?: return@collect
                    if (row.moderationLocked) putMessages(viewer, conversationId, emptyList())
                    emit(updated)
                }
            }
        } finally { runCatching { realtimeClient.realtime.removeChannel(channel) } }
    }

    suspend fun touchLastSeen(expectedUserId: String? = null) {
        if (!configured) return
        val session = sessionStore.read() ?: return
        val userId = session.user?.id ?: return
        if (expectedUserId != null && expectedUserId != userId) return
        try {
            client.post("$supabaseUrl/rest/v1/rpc/touch_last_seen") {
                commonHeaders(session.accessToken)
                header("Content-Type", "application/json")
                setBody(emptyMap<String, String>())
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Presence is best effort; the next foreground heartbeat retries.
        }
    }

    /** Count actual unread incoming records, not stale denormalized inbox counters.
     * Requests are included; deleted messages and hidden conversations are excluded.
     * The badge caps at 99+, so no more than 100 IDs need to be downloaded. */
    suspend fun loadUnreadMessageCount(viewerId: String): Int? {
        if (!configured || currentUserId() != viewerId) return null
        var total = 0
        var afterId: String? = null
        while (total < 100) {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (currentUserId() != viewerId) return null
            val page = authorizedRequest { token ->
                client.get("$supabaseUrl/rest/v1/conversations") {
                    commonHeaders(requireNotNull(token))
                    url.parameters.append("select", "id,last_message_at")
                    url.parameters.append("or", "(user_a.eq.$viewerId,user_b.eq.$viewerId)")
                    url.parameters.append("status", "in.(accepted,pending)")
                    url.parameters.append("order", "id.asc")
                    url.parameters.append("limit", "100")
                    afterId?.let { url.parameters.append("id", "gt.$it") }
                }
            }
            if (page.status.value !in 200..299) return null
            val rows = page.body<List<UnreadConversationRow>>()
            if (rows.isEmpty()) break
            val token = sessionStore.read()?.accessToken ?: return null
            val states = loadConversationStates(viewerId, rows.map { it.id }, token)
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            val ids = rows.filterNot { row ->
                conversationHiddenAt(states[row.id]?.hiddenAt, row.lastMessageAt) ||
                    conversationHiddenAt(visibilityStore.hiddenAt(viewerId, row.id), row.lastMessageAt)
            }.map { it.id }
            if (ids.isNotEmpty()) {
                val countResponse = authorizedRequest { accessToken ->
                    client.get("$supabaseUrl/rest/v1/messages") {
                        commonHeaders(requireNotNull(accessToken))
                        url.parameters.append("select", "id")
                        url.parameters.append("conversation_id", "in.(${ids.joinToString(",")})")
                        url.parameters.append("sender_id", "neq.$viewerId")
                        url.parameters.append("read_at", "is.null")
                        url.parameters.append("deleted_at", "is.null")
                        url.parameters.append("limit", (100 - total).toString())
                    }
                }
                if (countResponse.status.value !in 200..299) return null
                total += countResponse.body<List<UnreadMessageId>>().size
            }
            val last = rows.last().id
            if (last == afterId || rows.size < 100) break
            afterId = last
        }
        return if (currentUserId() == viewerId) total.coerceAtMost(100) else null
    }

    /** Count actual unread incoming messages rather than stale conversation counters. */
    private suspend fun reconcileInboxUnread(viewerId: String, conversations: List<CommunityConversation>): List<CommunityConversation> =
        inboxUnreadMutex.withLock { reconcileInboxUnreadLocked(viewerId, conversations) }

    private suspend fun reconcileInboxUnreadLocked(viewerId: String, conversations: List<CommunityConversation>): List<CommunityConversation> {
        if (conversations.isEmpty()) return conversations
        fun lastConfirmed() = conversations.map { withConfirmedUnread(viewerId, it) }
        val counts = mutableMapOf<String, Int>()
        try {
            for (batch in conversations.map { it.id }.distinct().chunked(40)) {
                var afterId: String? = null
                while (true) {
                    if (currentUserId() != viewerId) return emptyList()
                    val response = authorizedRequest { token ->
                        client.get("$supabaseUrl/rest/v1/messages") {
                            commonHeaders(requireNotNull(token))
                            url.parameters.append("select", "id,conversation_id")
                            url.parameters.append("conversation_id", "in.(${batch.joinToString(",")})")
                            url.parameters.append("sender_id", "neq.$viewerId")
                            url.parameters.append("read_at", "is.null")
                            url.parameters.append("deleted_at", "is.null")
                            url.parameters.append("order", "id.asc")
                            url.parameters.append("limit", "500")
                            afterId?.let { url.parameters.append("id", "gt.$it") }
                        }
                    }
                    if (response.status.value !in 200..299) return lastConfirmed()
                    val page = response.body<List<UnreadMessageId>>()
                    for (row in page) row.conversationId?.let { id -> counts[id] = (counts[id] ?: 0) + 1 }
                    val last = page.lastOrNull()?.id ?: break
                    if (last == afterId) return lastConfirmed()
                    afterId = last
                    if (page.size < 500) break
                }
            }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { return lastConfirmed() }
        if (currentUserId() != viewerId) return emptyList()
        return conversations.map { row ->
            val count = if (row.moderationLocked) 0 else counts[row.id] ?: 0
            confirmedUnread[cacheKey(viewerId, row.id)] = row.lastMessageAt to count
            row.copy(unread = count)
        }.also { rows -> rows.forEach { putConversation(viewerId, it) } }
    }

    suspend fun loadConversations(): List<CommunityConversation> {
        val session = sessionStore.read() ?: return emptyList()
        val userId = session.user?.id ?: return emptyList()
        val select = "*" // Optional fields such as moderation_locked may not be deployed yet.

        var loadedDirectly = false
        val rows = if (configured) {
            runCatching {
                val response = authorizedRequest { token ->
                    client.get("$supabaseUrl/rest/v1/conversations") {
                        commonHeaders(token.orEmpty())
                        url.parameters.append("select", select)
                        url.parameters.append("or", "(user_a.eq.$userId,user_b.eq.$userId)")
                        url.parameters.append("order", "last_message_at.desc")
                        url.parameters.append("limit", "100")
                    }
                }
                if (response.status.value in 200..299) {
                    response.body<List<CommunityConversationRow>>().also { loadedDirectly = true }
                } else {
                    emptyList()
                }
            }.getOrElse { emptyList() }
        } else {
            emptyList()
        }

        if (loadedDirectly) {
            if (sessionStore.read()?.user?.id != userId) return emptyList()
            val token = sessionStore.read()?.accessToken ?: session.accessToken
            return kotlinx.coroutines.coroutineScope {
                val profileRequest = async {
                    val ids = rows.map { if (it.userA == userId) it.userB else it.userA }.distinct()
                    loadChatProfiles(ids, token, userId).associateBy { it.id }
                }
                val states = loadConversationStates(userId, rows.map { it.id }, token)
                val visibleRows = rows.filterNot { row -> isHiddenForViewer(row, states[row.id], userId) }
                val profiles = profileRequest.await()
                if (sessionStore.read()?.user?.id == userId) reconcileInboxUnread(userId, mapConversations(visibleRows, profiles, userId)) else emptyList()
            }
        }

        val bridge = loadCommunityBridge()
        if (bridge != null) {
            val profiles = bridge.profiles.associateBy { it.id }
            return reconcileInboxUnread(userId, mapConversations(bridge.conversations, profiles, userId))
        }

        return cachedConversations(userId).filterNot {
            conversationHiddenAt(visibilityStore.hiddenAt(userId, it.id), it.lastMessageAt)
        }
    }

    suspend fun loadConversation(conversationId: String, reportFailure: Boolean = false): CommunityConversation? {
        if (conversationId.isBlank()) return null
        val session = sessionStore.read() ?: return null
        val userId = session.user?.id ?: return null
        val select = "*" // Optional fields such as moderation_locked may not be deployed yet.

        var loadFailure: Throwable? = null
        var loadedDirectly = false
        val row = if (configured) {
            runCatching {
                val response = authorizedRequest { token ->
                    client.get("$supabaseUrl/rest/v1/conversations") {
                        commonHeaders(token.orEmpty())
                        url.parameters.append("select", select)
                        url.parameters.append("id", "eq.$conversationId")
                        url.parameters.append("limit", "1")
                    }
                }
                if (response.status.value in 200..299) {
                    response.body<List<CommunityConversationRow>>().also { loadedDirectly = true }.firstOrNull()
                } else {
                    throw BackendFailure.http(response.status.value, "conversa", response.bodyAsText())
                }
            }.onFailure {
                if (it is CancellationException) throw it
                loadFailure = it
            }.getOrNull()
        } else {
            null
        }

        if (sessionStore.read()?.user?.id != userId) return null
        if (row != null) {
            if (row.userA != userId && row.userB != userId) return null
            // The inbox already handles remote visibility. Opening an explicit
            // conversation must not wait on preferences and profile requests.
            val otherId = if (row.userA == userId) row.userB else row.userA
            val profile = chatProfileCache[profileCacheKey(userId, otherId)] ?: publicProfileCache[otherId]
            val profiles = listOfNotNull(profile).associateBy { it.id }
            return mapConversations(listOf(row), profiles, userId).firstOrNull()
        }

        if (loadedDirectly) {
            // An empty authenticated SELECT means unavailable, not an accepted
            // conversation from stale cache. Keep server access authoritative.
            removeConversation(userId, conversationId)
            if (reportFailure) throw BackendFailure(BackendFailureKind.PERMISSION, null, null,
                "Esta conversa não está disponível para sua conta.")
            return null
        }
        if (reportFailure) loadFailure?.let { throw it }
        val bridge = loadCommunityBridge(conversationId)
        val bridgeRow = bridge?.conversation ?: return cachedConversation(userId, conversationId)
        if (bridgeRow.userA != userId && bridgeRow.userB != userId) return null
        return mapConversations(
            listOf(bridgeRow),
            bridge.profiles.associateBy { it.id },
            userId,
        ).firstOrNull()
    }

    suspend fun loadConversationProfile(conversation: CommunityConversation): CommunityProfile? {
        val session = sessionStore.read() ?: return null
        val viewer = session.user?.id ?: return null
        if (viewer != conversation.userA && viewer != conversation.userB) return null
        val otherId = conversation.otherUserId(viewer)
        val profile = loadChatProfiles(listOf(otherId), session.accessToken, viewer).firstOrNull()
        return profile.takeIf { sessionStore.read()?.user?.id == viewer }
    }

    suspend fun searchProfiles(query: String = "", limit: Int = 30): List<CommunityProfile> {
        val cached = cachedProfiles(query, limit)
        val session = sessionStore.read() ?: return cached
        val userId = session.user?.id ?: return cached
        val safeLimit = limit.coerceIn(1, 50)
        val term = query.trim()

        val direct = if (configured) {
            runCatching {
                val response = client.get("$supabaseUrl/rest/v1/profiles_public") {
                    commonHeaders(session.accessToken)
                    url.parameters.append(
                        "select",
                        "id,display_name,avatar_url,bio,verification_type,is_admin",
                    )
                    url.parameters.append("id", "neq.$userId")
                    if (term.isNotBlank()) url.parameters.append("display_name", "ilike.%$term%")
                    url.parameters.append("order", "display_name.asc")
                    url.parameters.append("limit", safeLimit.toString())
                }
                if (response.status.value in 200..299) {
                    response.body<List<CommunityProfile>>()
                } else {
                    null
                }
            }.getOrElse { if (it is CancellationException) throw it; null }
        } else {
            null
        }

        val profiles = direct ?: searchProfilesBridge(term, safeLimit) ?: cached
        profiles.forEach { profile ->
            publicProfileCache[profile.id] = profile.copy(lastSeenAt = null)
        }
        return profiles
    }

    suspend fun hideConversation(conversationId: String): Boolean =
        setConversationHidden(conversationId, true)

    private suspend fun setConversationHidden(conversationId: String, hidden: Boolean): Boolean {
        if (conversationId.isBlank()) return false
        val userId = sessionStore.read()?.user?.id ?: return false
        val conversation = cachedConversation(userId, conversationId) ?: loadConversation(conversationId)
        if (hidden && (conversation == null ||
            (conversation.userA != userId && conversation.userB != userId))) return false
        return try {
            val response = authorizedRequest { token ->
                client.post("$supabaseUrl/rest/v1/rpc/set_conversation_hidden") {
                    commonHeaders(requireNotNull(token))
                    header("Content-Type", "application/json")
                    setBody(SetConversationHiddenRequest(conversationId, hidden))
                }
            }
            val saved = if (response.status.value in 200..299) {
                response.body<Boolean>()
            } else {
                val failure = BackendFailure.http(response.status.value, "conversa", response.bodyAsText())
                if (failure.kind != BackendFailureKind.SCHEMA) throw failure
                // Older Lovable deployments do not have this additive inbox RPC/table yet.
                // Personal visibility is saved on this device, without deleting shared messages.
                true
            }
            if (saved) {
                check(visibilityStore.setHidden(userId, conversationId, hidden))
                if (hidden) removeConversation(userId, conversationId)
            }
            saved
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { false }
    }

    suspend fun startConversation(targetUserId: String): Result<String> = runCatching {
        require(parseConversationRpcId(targetUserId) == targetUserId) { "Usuário inválido." }
        val session = sessionStore.read() ?: error("Faça login para iniciar uma conversa.")
        require(targetUserId != session.user?.id) { "Você não pode iniciar uma conversa consigo." }

        val direct = if (configured) {
            runCatching {
                val response = authorizedRequest { token ->
                    client.post("$supabaseUrl/rest/v1/rpc/start_conversation") {
                        commonHeaders(token.orEmpty())
                        header("Content-Type", "application/json")
                        setBody(mapOf("target_user_id" to targetUserId))
                    }
                }
                if (response.status.value !in 200..299) {
                    throw BackendFailure.http(response.status.value, "conversa", response.bodyAsText())
                }
                parseConversationRpcId(response.bodyAsText())
                    ?: throw BackendFailure(BackendFailureKind.RESPONSE, response.status.value, null,
                        "O servidor retornou uma conversa inválida.")
            }.onFailure { if (it is CancellationException) throw it }.getOrThrow()
        } else {
            null
        }

        val conversationId = direct ?: communityActionBridge(
            action = "start_conversation",
            targetUserId = targetUserId,
        )?.conversationId?.let(::parseConversationRpcId)
            ?: throw BackendFailure(BackendFailureKind.RESPONSE, null, null,
                "Não foi possível confirmar a nova conversa.")
        val viewer = session.user?.id ?: error("Faça login para iniciar uma conversa.")
        check(currentUserId() == viewer) { "Sua conta mudou. Abra o contato novamente." }
        // An explicit invite reopens the caller's own hidden conversation.
        // Do not navigate with an unconfirmed or malformed ID.
        setConversationHidden(conversationId, false)
        val confirmed = loadConversation(conversationId, reportFailure = true)
            ?: throw BackendFailure(BackendFailureKind.PERMISSION, null, null,
                "Esta conversa não está disponível para sua conta.")
        check(currentUserId() == viewer && confirmed.otherUserId(viewer) == targetUserId) {
            "Não foi possível confirmar o destinatário da conversa."
        }
        // The server-confirmed conversation is already cached by loadConversation.
        // Use the profile found in search immediately; refresh metadata inside chat.
        val profile = publicProfileCache[targetUserId]
        if (confirmed.otherProfile == null && profile != null) {
            putConversation(viewer, confirmed.copy(otherProfile = profile))
        }
        conversationId
    }.onFailure { if (it is CancellationException) throw it }

    suspend fun acceptConversation(conversationId: String): Boolean {
        if (conversationId.isBlank()) return false
        val session = sessionStore.read() ?: return false

        val rpcAccepted = if (configured) {
            runCatching {
                val response = authorizedRequest { token ->
                    client.post("$supabaseUrl/rest/v1/rpc/accept_conversation") {
                        commonHeaders(token.orEmpty())
                        header("Content-Type", "application/json")
                        setBody(mapOf("conv_id" to conversationId))
                    }
                }
                response.status.value in 200..299
            }.onFailure { if (it is CancellationException) throw it }.getOrDefault(false)
        } else {
            false
        }
        if (rpcAccepted) return true

        // Compatibility for a backend that has not received the RPC update yet.
        // Once the acceptance-guard migration is present, this REST path is also
        // recipient-only at the database trigger level.
        val guardedPatch = if (configured) {
            runCatching {
                val response = authorizedRequest { token ->
                    client.patch("$supabaseUrl/rest/v1/conversations") {
                        commonHeaders(token.orEmpty())
                        header("Content-Type", "application/json")
                        header("Prefer", "return=representation")
                        url.parameters.append("id", "eq.$conversationId")
                        url.parameters.append("status", "eq.pending")
                        url.parameters.append("requested_by", "neq.${session.user?.id}")
                        setBody(mapOf("status" to "accepted"))
                    }
                }
                response.status.value in 200..299 && response.body<List<CommunityConversationRow>>().isNotEmpty()
            }.getOrDefault(false)
        } else {
            false
        }

        return guardedPatch || communityActionBridge(
            action = "accept_conversation",
            conversationId = conversationId,
        ) != null
    }

    suspend fun loadMessages(conversationId: String, reportFailure: Boolean = false): List<CommunityMessage> {
        if (conversationId.isBlank()) return emptyList()
        val session = sessionStore.read() ?: return emptyList()
        val userId = session.user?.id ?: return emptyList()

        var loadFailure: Throwable? = null
        val direct = if (configured) {
            runCatching {
                val response = authorizedRequest { token ->
                    client.get("$supabaseUrl/rest/v1/messages") {
                        commonHeaders(token.orEmpty())
                        url.parameters.append(
                            "select",
                            "*",
                        )
                        url.parameters.append("conversation_id", "eq.$conversationId")
                        url.parameters.append("deleted_at", "is.null")
                        url.parameters.append("order", "created_at.desc")
                        url.parameters.append("limit", "100")
                    }
                }
                if (response.status.value !in 200..299) {
                    throw BackendFailure.http(response.status.value, "mensagens", response.bodyAsText())
                } else {
                    response.body<List<CommunityMessage>>().asReversed()
                }
            }.onFailure {
                if (it is CancellationException) throw it
                loadFailure = it
            }.getOrNull()
        } else {
            null
        }
        if (direct != null) {
            if (sessionStore.read()?.user?.id != userId) return emptyList()
            val likes = optionalChatMetadata(emptyList<com.afilishop.app.model.SocialLikeState>()) {
                if (direct.isEmpty()) emptyList() else interactionRpc<List<com.afilishop.app.model.SocialLikeState>>(
                    "social_likes_get",
                    kotlinx.serialization.json.JsonObject(mapOf(
                        "_kind" to kotlinx.serialization.json.JsonPrimitive("message"),
                        "_ids" to kotlinx.serialization.json.JsonArray(direct.map { kotlinx.serialization.json.JsonPrimitive(it.id) }),
                    )),
                )
            }.associateBy { it.id }
            val enriched = direct.map {
                it.copy(liked = likes[it.id]?.liked ?: false, likesCount = likes[it.id]?.likesCount ?: it.likesCount)
            }
            putMessages(userId, conversationId, enriched)
            return enriched
        }

        val bridged = loadCommunityBridge(conversationId)?.messages
        if (bridged != null) {
            putMessages(userId, conversationId, bridged)
            return bridged
        }

        if (reportFailure) loadFailure?.let { throw it }
        return cachedMessages(userId, conversationId)
    }

    private suspend fun submittedMessage(
        conversationId: String, requestId: String, senderId: String, content: String,
        attachmentType: String?, attachmentUrl: String?,
    ): CommunityMessage {
        val response = authorizedRequest { token ->
            client.get("$supabaseUrl/rest/v1/messages") {
                commonHeaders(requireNotNull(token))
                url.parameters.append("select", "*")
                url.parameters.append("id", "eq.$requestId")
                url.parameters.append("conversation_id", "eq.$conversationId")
                url.parameters.append("sender_id", "eq.$senderId")
                url.parameters.append("limit", "1")
            }
        }
        if (response.status.value !in 200..299) {
            throw BackendFailure.http(response.status.value, "mensagem", response.bodyAsText())
        }
        val message = response.body<List<CommunityMessage>>().firstOrNull()
            ?: error("A mensagem não está disponível nesta conversa.")
        check(sessionStore.read()?.user?.id == senderId) { "Sua conta mudou. Abra a conversa novamente." }
        // A retry UUID must never retrieve a different message or deleted text.
        check(message.id == requestId && message.conversationId == conversationId &&
            message.senderId == senderId && message.content.orEmpty() == content.trim() &&
            message.attachmentType == attachmentType && message.attachmentUrl == attachmentUrl &&
            message.deletedAt == null) { "Não foi possível confirmar o envio desta mensagem." }
        return message
    }

    private suspend fun submitModeratedMessage(
        conversationId: String, content: String,
        attachmentType: String? = null, attachmentUrl: String? = null,
        requestId: String = UUID.randomUUID().toString(),
    ): CommunityMessage {
        require(configured && conversationId.isNotBlank()) { "Conversa inválida." }
        val senderId = currentUserId() ?: error("Faça login para enviar mensagens.")
        try {
            chatRpcOrLegacy(
                submit = {
                    interactionRpc<SocialModerationReceipt>(
                        "submit_social_text", socialTextSubmission("message", conversationId, content,
                            attachmentType = attachmentType, attachmentUrl = attachmentUrl, requestId = requestId),
                    ).requireAccepted()
                },
                legacy = {
                    val response = authorizedRequest { token ->
                        client.post("$supabaseUrl/rest/v1/messages") {
                            commonHeaders(requireNotNull(token))
                            header("Content-Type", "application/json")
                            header("Prefer", "return=representation")
                            setBody(CommunityMessageInsert(requestId, conversationId, senderId,
                                content.trim(), attachmentType, attachmentUrl))
                        }
                    }
                    if (response.status.value !in 200..299) {
                        throw BackendFailure.http(response.status.value, "mensagem", response.bodyAsText())
                    }
                    // Existing RLS and moderation triggers remain in charge.
                    check(response.body<List<CommunityMessage>>().any { it.id == requestId }) {
                        "O servidor não confirmou o envio desta mensagem."
                    }
                    SocialModerationReceipt(accepted = true, id = requestId)
                },
            )
        } catch (failure: BackendFailure) {
            // A previous attempt may have committed before its response was lost.
            // Confirm the exact original UUID instead of creating another message.
            if (failure.code != "23505") throw failure
        }
        return submittedMessage(conversationId, requestId, senderId, content, attachmentType, attachmentUrl)
    }

    /** Read only the caller's pause and the current conversation's shared pause through existing RLS. */
    suspend fun chatPauseUntil(conversationId: String): Result<Long> = runCatching {
        val user = currentUserId() ?: error("Faça login.")
        suspend fun readPause(table: String, key: String, id: String, field: String): Long {
            val response = authorizedRequest { token ->
                client.get("$supabaseUrl/rest/v1/$table") {
                    commonHeaders(requireNotNull(token))
                    url.parameters.append("select", field)
                    url.parameters.append(key, "eq.$id")
                    url.parameters.append("limit", "1")
                }
            }
            if (response.status.value !in 200..299) throw BackendFailure.http(response.status.value, "mensagem", response.bodyAsText())
            val rows = response.body<List<kotlinx.serialization.json.JsonObject>>()
            return rows.firstOrNull()?.get(field)?.jsonPrimitive?.contentOrNull
                ?.let { java.time.Instant.parse(it).toEpochMilli() } ?: 0L
        }
        val own = readPause("chat_user_moderation", "user_id", user, "cooldown_until")
        val shared = readPause("chat_conversation_moderation", "conversation_id", conversationId, "paused_until")
        check(currentUserId() == user)
        maxOf(own, shared).coerceAtLeast(0L)
    }.onFailure { if (it is CancellationException) throw it }

    suspend fun sendMessage(
        conversationId: String, content: String,
        requestId: String = UUID.randomUUID().toString(),
    ): Result<CommunityMessage> = runCatching {
        require(content.isNotBlank()) { "Mensagem inválida." }
        val userId = currentUserId() ?: error("Faça login para enviar mensagens.")
        val response = authorizedRequest { token ->
            client.post("${BuildConfig.API_BASE_URL.trimEnd('/')}/api/mobile/messages") {
                bearerAuth(requireNotNull(token))
                header("Content-Type", "application/json")
                setBody(mapOf("conversationId" to conversationId, "content" to content.trim(), "requestId" to requestId))
            }
        }
        if (response.status.value !in 200..299) throw BackendFailure.http(response.status.value, "mensagem", response.bodyAsText())
        val result = wireJson.parseToJsonElement(response.bodyAsText()).jsonObject
        when (result["allowed"]?.jsonPrimitive?.contentOrNull) {
            "true" -> Unit
            "false" -> {
                val until = listOf("cooldownUntil", "conversationPausedUntil").mapNotNull { field ->
                    result[field]?.jsonPrimitive?.contentOrNull?.let { runCatching { java.time.Instant.parse(it).toEpochMilli() }.getOrNull() }
                }.maxOrNull() ?: 0L
                val notice = result["notice"]?.jsonPrimitive?.contentOrNull
                    ?: "Não foi possível enviar esta mensagem. Confira as diretrizes da comunidade."
                if (until > System.currentTimeMillis()) throw ChatModerationPause(until, notice)
                throw ChatSendRejected(notice)
            }
            else -> throw BackendFailure.http(502, "mensagem", "")
        }
        val id = result["messageId"]?.jsonPrimitive?.contentOrNull ?: error("Servidor não confirmou o envio.")
        submittedMessage(conversationId, id, userId, content, null, null)
            .also { appendMessage(userId, conversationId, it) }
    }.onFailure { if (it is CancellationException) throw it }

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
        val pause = chatPauseUntil(conversationId).getOrNull() ?: 0L
        if (pause > System.currentTimeMillis()) throw ChatModerationPause(pause, "Envio temporariamente pausado. Aguarde o contador terminar.")
        val maxBytes = when (attachmentType) {
            "image" -> 8L * 1024 * 1024
            "video" -> 50L * 1024 * 1024
            else -> 15L * 1024 * 1024
        }
        val tooLarge = when (attachmentType) {
            "image" -> "Imagem muito grande. O limite é 8 MB."
            "video" -> "Vídeo muito grande. O limite é 50 MB."
            else -> "Áudio muito grande. O limite é 15 MB."
        }
        val temporary = java.io.File.createTempFile("chat-upload-", ".$safeExtension", appContext.cacheDir)
        try {
            // Materialize content:// and FileProvider streams with a bounded copy.
            // A fresh token can then retry the request with the same bytes.
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val source = appContext.contentResolver.openInputStream(contentUri)
                    ?: throw ChatAttachmentFailure("Não foi possível abrir o arquivo selecionado.")
                source.use { input ->
                    temporary.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var total = 0L
                        while (true) {
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            if (total > maxBytes) throw ChatAttachmentFailure(tooLarge)
                            output.write(buffer, 0, count)
                        }
                    }
                }
            }
            val length = temporary.length()
            if (length <= 0L) throw ChatAttachmentFailure("O arquivo está vazio. Selecione ou grave novamente.")
            val path = "$conversationId/${System.currentTimeMillis()}-${UUID.randomUUID()}.$safeExtension"
            val resolvedContentType = runCatching { ContentType.parse(contentType) }
                .getOrDefault(ContentType.Application.OctetStream)
            check(currentUserId() == userId) { "Sua conta mudou. Abra a conversa novamente." }
            val upload = authorizedRequest { token ->
                client.post("$supabaseUrl/storage/v1/object/chat-media/$path") {
                    commonHeaders(requireNotNull(token))
                    header("x-upsert", "false")
                    timeout {
                        requestTimeoutMillis = 5 * 60_000
                        socketTimeoutMillis = 5 * 60_000
                    }
                    setBody(object : OutgoingContent.ReadChannelContent() {
                        override val contentType: ContentType = resolvedContentType
                        override val contentLength: Long = length
                        override fun readFrom(): ByteReadChannel = temporary.inputStream().toByteReadChannel()
                    })
                }
            }
            if (upload.status.value !in 200..299) {
                val status = upload.status.value
                val detail = upload.bodyAsText()
                val failure = BackendFailure.http(status, "anexo", detail)
                if (status == 413 || failure.code == "Payload too large") throw ChatAttachmentFailure(tooLarge)
                if (status == 404 || failure.code == "NoSuchBucket") throw ChatAttachmentFailure("O armazenamento de mensagens está indisponível. Avise o suporte.")
                if (status == 401 || status == 403 || failure.code == "42501") throw ChatAttachmentFailure("O servidor não autorizou o envio deste arquivo. Confira sua sessão e as permissões do chat.")
                if (status == 415 || failure.code == "InvalidMimeType") throw ChatAttachmentFailure("O formato deste arquivo não é aceito pelo armazenamento do chat.")
                throw failure
            }
            try {
                check(currentUserId() == userId) { "Sua conta mudou. Abra a conversa novamente." }
                submitModeratedMessage(conversationId, "", attachmentType, path)
                    .also { appendMessage(userId, conversationId, it) }
            } catch (rejected: SocialModerationRejected) {
                // Only remove an object after a definite rejection.
                runCatching {
                    authorizedRequest { token ->
                        client.delete("$supabaseUrl/storage/v1/object/chat-media/$path") {
                            commonHeaders(requireNotNull(token))
                        }
                    }
                }
                throw rejected
            } catch (failure: BackendFailure) {
                val serverPause = chatPauseUntil(conversationId).getOrNull() ?: 0L
                if (serverPause > System.currentTimeMillis()) {
                    throw ChatModerationPause(serverPause, "Envio temporariamente pausado. Aguarde o contador terminar.")
                }
                throw failure
            }
        } finally {
            temporary.delete()
        }
    }.onFailure { if (it is CancellationException) throw it }

    suspend fun signedMediaUrl(path: String): String? {
        if (!configured || path.isBlank()) return null
        sessionStore.read() ?: return null
        return runCatching {
            val response = authorizedRequest { token ->
                client.post("$supabaseUrl/storage/v1/object/sign/chat-media/$path") {
                    commonHeaders(requireNotNull(token))
                    header("Content-Type", "application/json")
                    setBody(mapOf("expiresIn" to 3600))
                }
            }
            if (response.status.value !in 200..299) return@runCatching null
            val raw = response.bodyAsText()
            val node = wireJson.parseToJsonElement(raw).jsonObject
            val signed = node["signedURL"]?.jsonPrimitive?.contentOrNull
                ?: node["signedUrl"]?.jsonPrimitive?.contentOrNull
                ?: return@runCatching null
            when {
                signed.startsWith("$supabaseUrl/storage/v1/") -> signed
                signed.startsWith("/storage/v1/") -> "$supabaseUrl$signed"
                signed.startsWith("/object/sign/") -> "$supabaseUrl/storage/v1$signed"
                signed.startsWith("object/sign/") -> "$supabaseUrl/storage/v1/$signed"
                else -> null
            }
        }.onFailure { if (it is CancellationException) throw it }.getOrNull()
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
        val userId = session.user?.id ?: return false

        val conversation = cachedConversation(userId, conversationId) ?: loadConversation(conversationId)
        val pinColumn = when {
            conversation?.userA == userId -> "pinned_by_a"
            conversation?.userB == userId -> "pinned_by_b"
            else -> null
        }

        val directSaved = if (pinColumn != null) {
            runCatching {
                val response = client.patch("$supabaseUrl/rest/v1/conversations") {
                    commonHeaders(session.accessToken)
                    header("Content-Type", "application/json")
                    header("Prefer", "return=minimal")
                    url.parameters.append("id", "eq.$conversationId")
                    setBody(
                        kotlinx.serialization.json.JsonObject(
                            mapOf(pinColumn to kotlinx.serialization.json.JsonPrimitive(pinned)),
                        ),
                    )
                }
                response.status.value in 200..299
            }.getOrDefault(false)
        } else {
            false
        }

        val saved = directSaved || runCatching {
            val response = client.post("$supabaseUrl/rest/v1/rpc/toggle_pin_conversation") {
                commonHeaders(session.accessToken)
                header("Content-Type", "application/json")
                setBody(TogglePinConversationRequest(conversationId, pinned))
            }
            response.status.value in 200..299
        }.getOrDefault(false)

        if (saved) {
            val key = cacheKey(userId, conversationId)
            conversationCache.computeIfPresent(key) { _, row -> row.copy(pinned = pinned) }
        }
        return saved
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

    private suspend inline fun <reified T> interactionRpc(name: String, payload: kotlinx.serialization.json.JsonObject): T {
        val response = authorizedRequest { token ->
            client.post("$supabaseUrl/rest/v1/rpc/$name") {
                commonHeaders(requireNotNull(token))
                header("Content-Type", "application/json")
                setBody(payload)
            }
        }
        if (response.status.value !in 200..299) {
            throw BackendFailure.http(response.status.value, "interação", response.bodyAsText())
        }
        return response.body()
    }

    suspend fun editMessage(id: String, content: String): Boolean =
        interactionRpc<SocialModerationReceipt>("moderated_edit_social_text", socialTextEdit("message", id, content))
            .requireAccepted().accepted

    suspend fun deleteOwnMessage(id: String): Boolean {
        if (id.isBlank()) return false
        currentUserId() ?: return false
        val deleted = interactionRpc<Boolean>(
            "delete_own_message",
            kotlinx.serialization.json.JsonObject(mapOf("_message_id" to kotlinx.serialization.json.JsonPrimitive(id))),
        )
        if (deleted) {
            val viewerId = currentUserId()
            if (viewerId != null) {
                messageCache.entries
                    .filter { (key, _) -> key.startsWith("$viewerId:") }
                    .forEach { (key, rows) ->
                        messageCache[key] = rows.filterNot { it.id == id }
                    }
            }
        }
        return deleted
    }

    suspend fun setMessageLike(id: String, liked: Boolean): com.afilishop.app.model.SocialLikeState =
        interactionRpc<List<com.afilishop.app.model.SocialLikeState>>("set_social_like",
            kotlinx.serialization.json.JsonObject(mapOf("_kind" to kotlinx.serialization.json.JsonPrimitive("message"),
                "_id" to kotlinx.serialization.json.JsonPrimitive(id), "_liked" to kotlinx.serialization.json.JsonPrimitive(liked)))).single()

    private fun markOpened(viewerId: String, conversationId: String, snapshot: CommunityConversation?) {
        val key = cacheKey(viewerId, conversationId)
        if (snapshot != null) confirmedUnread[key] = snapshot.lastMessageAt to 0
        conversationCache.computeIfPresent(key) { _, row -> withConfirmedUnread(viewerId, row) }
    }

    /** Only acknowledge records received by this authenticated recipient.
     * Existing recipient-only RLS/column grants remain authoritative. */
    suspend fun acknowledgeChatMessages(conversationId: String, messageIds: List<String>, read: Boolean): List<CommunityMessage> {
        if (!configured || conversationId.isBlank()) return emptyList()
        val viewer = currentUserId() ?: return emptyList()
        val ids = messageIds.distinct().filter { runCatching { UUID.fromString(it).toString() == it.lowercase() }.getOrDefault(false) }.take(100)
        if (ids.isEmpty()) return emptyList()
        val field = if (read) "read_at" else "delivered_at"
        return try {
            val response = authorizedRequest { token ->
                client.patch("$supabaseUrl/rest/v1/messages") {
                    commonHeaders(requireNotNull(token))
                    header("Content-Type", "application/json")
                    header("Prefer", "return=representation")
                    url.parameters.append("conversation_id", "eq.$conversationId")
                    url.parameters.append("id", "in.(${ids.joinToString(",")})")
                    url.parameters.append("sender_id", "neq.$viewer")
                    url.parameters.append("deleted_at", "is.null")
                    url.parameters.append(field, "is.null")
                    setBody(mapOf(field to java.time.Instant.now().toString()))
                }
            }
            if (response.status.value in 200..299) {
                response.body<List<CommunityMessage>>().filter { it.senderId != viewer && it.conversationId == conversationId }
            } else emptyList()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) { emptyList() }
    }

    suspend fun markRead(conversationId: String): Boolean = inboxUnreadMutex.withLock {
        if (!configured || conversationId.isBlank()) return@withLock false
        val session = sessionStore.read() ?: return@withLock false
        val userId = session.user?.id ?: return@withLock false
        val snapshot = cachedConversation(userId, conversationId)
        val ok = try {
            val response = authorizedRequest { token ->
                client.post("$supabaseUrl/rest/v1/rpc/mark_conversation_read") {
                    commonHeaders(requireNotNull(token))
                    header("Content-Type", "application/json")
                    setBody(mapOf("conv_id" to conversationId))
                }
            }
            response.status.value in 200..299
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { false }
        if (ok && currentUserId() == userId) markOpened(userId, conversationId, snapshot)
        ok && currentUserId() == userId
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
                        commonHeaders(token)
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

    private fun io.ktor.client.request.HttpRequestBuilder.commonHeaders(token: String) {
        header("apikey", anonKey)
        bearerAuth(token)
    }
}
