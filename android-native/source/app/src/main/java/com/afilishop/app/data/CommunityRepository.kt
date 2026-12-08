package com.afilishop.app.data

import android.content.Context
import android.net.Uri
import com.afilishop.app.BuildConfig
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import java.util.UUID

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
data class CommunityModerationResult(
    val allowed: Boolean = false,
    val notice: String = "",
    val error: String? = null,
    @SerialName("cooldownUntil") val cooldownUntil: String? = null,
    @SerialName("conversationPausedUntil") val conversationPausedUntil: String? = null,
)

data class CommunityModerationStatus(
    val ownCooldownUntil: String? = null,
    val conversationPausedUntil: String? = null,
)

@Serializable
private data class CommunityUserCooldownRow(
    @SerialName("cooldown_until") val cooldownUntil: String? = null,
)

@Serializable
private data class CommunityConversationPauseRow(
    @SerialName("paused_until") val pausedUntil: String? = null,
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
    private val appContext = context.applicationContext
    private val supabaseUrl = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val anonKey = BuildConfig.SUPABASE_ANON_KEY
    private val configured = supabaseUrl.isNotBlank() && anonKey.isNotBlank()
    private val sessionStore = SessionStore(appContext)
    private val wireJson = Json { ignoreUnknownKeys = true; isLenient = true; explicitNulls = false }
    private val client = HttpClient(Android) {
        install(ContentNegotiation) { json(wireJson) }
        install(HttpTimeout)
        expectSuccess = false
    }

    suspend fun currentUserId(): String? = sessionStore.read()?.user?.id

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
                timeout { requestTimeoutMillis = 10_000 }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Presence is best effort; the next foreground heartbeat retries.
        }
    }

    suspend fun loadConversations(): List<CommunityConversation> =
        loadConversationsOrNull() ?: emptyList()

    // null means a failed/unavailable refresh; an empty list is a successful result.
    suspend fun loadConversationsOrNull(expectedUserId: String? = null): List<CommunityConversation>? {
        if (!configured) return null
        val session = sessionStore.read() ?: return null
        val userId = session.user?.id ?: return null
        if (expectedUserId != null && expectedUserId != userId) return null
        val select = "id,user_a,user_b,status,requested_by,last_message_at,last_message_preview,last_message_sender,pinned_by_a,pinned_by_b,unread_a,unread_b"

        val rows = try {
            coroutineScope {
                val asA = async { getConversations(select, "user_a", userId, session.accessToken) }
                val asB = async { getConversations(select, "user_b", userId, session.accessToken) }
                (asA.await() + asB.await()).distinctBy { it.id }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return null
        }

        if (rows.isEmpty()) return emptyList()
        val otherIds = rows.map { if (it.userA == userId) it.userB else it.userA }.distinct()
        val profiles = loadChatProfiles(otherIds, session.accessToken).associateBy { it.id }
        if (currentUserId() != userId) return null

        return rows.map { row ->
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
    }

    suspend fun loadConversation(conversationId: String): CommunityConversation? {
        val userId = currentUserId() ?: return null
        return loadConversations().firstOrNull {
            it.id == conversationId && (it.userA == userId || it.userB == userId)
        }
    }

    suspend fun searchProfiles(query: String = "", limit: Int = 30): List<CommunityProfile> {
        if (!configured) return emptyList()
        val session = sessionStore.read() ?: return emptyList()
        val userId = session.user?.id ?: return emptyList()
        return runCatching {
            val response = client.get("$supabaseUrl/rest/v1/profiles_public") {
                commonHeaders(session.accessToken)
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
            if (response.status.value in 200..299) response.body<List<CommunityProfile>>() else emptyList()
        }.getOrElse { emptyList() }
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
        if (!configured || conversationId.isBlank()) return emptyList()
        val session = sessionStore.read() ?: return emptyList()
        return runCatching {
            val response = client.get("$supabaseUrl/rest/v1/messages") {
                commonHeaders(session.accessToken)
                url.parameters.append(
                    "select",
                    "id,conversation_id,sender_id,content,created_at,read_at,delivered_at,reply_to_id,attachment_type,attachment_url,is_flagged",
                )
                url.parameters.append("conversation_id", "eq.$conversationId")
                url.parameters.append("order", "created_at.asc")
                url.parameters.append("limit", "100")
            }
            if (response.status.value !in 200..299) emptyList() else response.body<List<CommunityMessage>>()
        }.getOrElse { emptyList() }
    }

    suspend fun sendMessage(conversationId: String, content: String): CommunityModerationResult {
        if (!configured || conversationId.isBlank() || content.isBlank()) {
            return CommunityModerationResult(error = "send_failed", notice = "Não foi possível enviar a mensagem.")
        }
        val session = sessionStore.read()
            ?: return CommunityModerationResult(error = "unauthorized", notice = "Faça login para enviar mensagens.")
        return runCatching {
            val response = client.post("${BuildConfig.API_BASE_URL.trimEnd('/')}/api/mobile/messages") {
                bearerAuth(session.accessToken)
                header("Content-Type", "application/json")
                timeout { requestTimeoutMillis = 30_000 }
                setBody(mapOf("conversationId" to conversationId, "content" to content.trim().take(4_000)))
            }
            val result = runCatching { response.body<CommunityModerationResult>() }.getOrNull()
                ?: CommunityModerationResult(error = "send_failed", notice = "Não foi possível enviar a mensagem.")
            if (result.notice.isBlank() && !result.error.isNullOrBlank()) result.copy(notice = result.error.orEmpty()) else result
        }.getOrElse {
            CommunityModerationResult(error = "network", notice = "Não foi possível verificar a mensagem. Tente novamente.")
        }
    }

    suspend fun loadModerationStatus(conversationId: String): CommunityModerationStatus {
        if (!configured || conversationId.isBlank()) return CommunityModerationStatus()
        val session = sessionStore.read() ?: return CommunityModerationStatus()
        val userId = session.user?.id ?: return CommunityModerationStatus()
        return runCatching {
            val ownRequest = client.get("$supabaseUrl/rest/v1/chat_user_moderation") {
                commonHeaders(session.accessToken)
                url.parameters.append("select", "cooldown_until")
                url.parameters.append("user_id", "eq.$userId")
                url.parameters.append("limit", "1")
            }
            val sharedRequest = client.get("$supabaseUrl/rest/v1/chat_conversation_moderation") {
                commonHeaders(session.accessToken)
                url.parameters.append("select", "paused_until")
                url.parameters.append("conversation_id", "eq.$conversationId")
                url.parameters.append("limit", "1")
            }
            val own = if (ownRequest.status.value in 200..299) {
                ownRequest.body<List<CommunityUserCooldownRow>>().firstOrNull()?.cooldownUntil
            } else null
            val shared = if (sharedRequest.status.value in 200..299) {
                sharedRequest.body<List<CommunityConversationPauseRow>>().firstOrNull()?.pausedUntil
            } else null
            CommunityModerationStatus(ownCooldownUntil = own, conversationPausedUntil = shared)
        }.getOrElse { CommunityModerationStatus() }
    }

    suspend fun sendAttachment(
        conversationId: String,
        contentUri: Uri,
        contentType: String,
        attachmentType: String,
        extension: String,
    ): Result<Unit> = runCatching {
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
            header("Prefer", "return=minimal")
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
        return response.status.value in 200..299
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
        client.close()
    }

    private suspend fun getConversations(
        select: String,
        field: String,
        userId: String,
        token: String,
    ): List<CommunityConversationRow> {
        val response = client.get("$supabaseUrl/rest/v1/conversations") {
            commonHeaders(token)
            url.parameters.append("select", select)
            url.parameters.append(field, "eq.$userId")
            url.parameters.append("order", "last_message_at.desc")
            url.parameters.append("limit", "100")
        }
        check(response.status.value in 200..299) { "Falha ao atualizar conversas" }
        return response.body()
    }

    private suspend fun loadChatProfiles(ids: List<String>, token: String): List<CommunityProfile> = coroutineScope {
        if (ids.isEmpty()) return@coroutineScope emptyList()

        val publicRequest = async { runCatching {
            val response = client.get("$supabaseUrl/rest/v1/profiles_public") {
                commonHeaders(token)
                url.parameters.append(
                    "select",
                    "id,display_name,avatar_url,bio,verification_type,is_admin",
                )
                url.parameters.append("id", "in.(${ids.joinToString(",")})")
            }
            if (response.status.value in 200..299) response.body<List<CommunityProfile>>() else emptyList()
        }.getOrElse { error ->
            if (error is CancellationException) throw error
            emptyList()
        } }

        val chatRequest = async { runCatching {
            val response = client.get("$supabaseUrl/rest/v1/profiles_chat") {
                commonHeaders(token)
                url.parameters.append(
                    "select",
                    "id,display_name,avatar_url,bio,verification_type,is_admin,last_seen_at",
                )
                url.parameters.append("id", "in.(${ids.joinToString(",")})")
            }
            if (response.status.value in 200..299) response.body<List<CommunityProfile>>() else emptyList()
        }.getOrElse { error ->
            if (error is CancellationException) throw error
            emptyList()
        } }
        val publicProfiles = publicRequest.await()
        val chatProfiles = chatRequest.await().associateBy(CommunityProfile::id)

        if (publicProfiles.isEmpty()) return@coroutineScope chatProfiles.values.toList()
        publicProfiles.map { base ->
            val chat = chatProfiles[base.id]
            if (chat == null) base else base.copy(
                displayName = base.displayName ?: chat.displayName,
                avatarUrl = base.avatarUrl ?: chat.avatarUrl,
                bio = base.bio ?: chat.bio,
                verificationType = base.verificationType ?: chat.verificationType,
                isAdmin = base.isAdmin || chat.isAdmin,
                lastSeenAt = chat.lastSeenAt,
            )
        }
    }

    private fun io.ktor.client.request.HttpRequestBuilder.commonHeaders(token: String) {
        header("apikey", anonKey)
        bearerAuth(token)
    }
}
