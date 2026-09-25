package com.afilishop.app.data

import android.content.Context
import com.afilishop.app.BuildConfig
import com.afilishop.app.model.AuthSession
import com.afilishop.app.model.RefreshTokenRequest
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.afilishop.app.data.cache.TimedSnapshotCache
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Serializable
private data class ProfileSettingsRow(
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val bio: String? = null,
    @SerialName("hide_last_seen") val hideLastSeen: Boolean = false,
    @SerialName("welcome_type") val welcomeType: String? = null,
    @SerialName("welcome_video_url") val welcomeVideoUrl: String? = null,
)

@Serializable
private data class PrivateProfileRow(val phone: String? = null)

@Serializable
private data class ProfilePrivacyRow(
    @SerialName("hide_last_seen") val hideLastSeen: Boolean = false,
)

@Serializable
private data class NotificationPreferenceRow(
    @SerialName("allow_promo") val allowPromo: Boolean = true,
    @SerialName("allow_price_alerts") val allowPriceAlerts: Boolean = true,
)

@Serializable
private data class NotificationPreferenceUpsert(
    @SerialName("user_id") val userId: String,
    @SerialName("allow_promo") val allowPromo: Boolean,
    @SerialName("allow_price_alerts") val allowPriceAlerts: Boolean,
)

@Serializable
private data class BlockedRow(
    @SerialName("blocked_id") val blockedId: String,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
private data class BlockedProfileRow(
    val id: String,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
)

@Serializable
private data class UnblockRequest(
    @SerialName("target_user_id") val targetUserId: String,
)

data class BlockedAccount(
    val id: String,
    val displayName: String,
    val avatarUrl: String? = null,
    val blockedAt: String? = null,
)

data class AccountSettingsSnapshot(
    val displayName: String = "",
    val avatarUrl: String? = null,
    val bio: String = "",
    val phone: String = "",
    val welcomeType: String = "animation",
    val welcomeVideoUrl: String? = null,
    val activityStatusEnabled: Boolean = true,
    val allowPromo: Boolean = true,
    val allowPriceAlerts: Boolean = true,
    val blockedAccounts: List<BlockedAccount> = emptyList(),
)

class AccountSettingsRepository(context: Context) {
    companion object {
        private val snapshotCache = TimedSnapshotCache<String, AccountSettingsSnapshot>(120_000L)
        private val sessionRefreshMutex = Mutex()

        fun cached(userId: String?): AccountSettingsSnapshot? =
            userId?.takeIf(String::isNotBlank)?.let(snapshotCache::get)

        fun invalidate(userId: String) { snapshotCache.invalidate(userId) }

        fun isFresh(userId: String?): Boolean = userId != null && snapshotCache.isFresh(userId)

        private fun updateCached(
            userId: String,
            transform: (AccountSettingsSnapshot) -> AccountSettingsSnapshot,
        ) {
            snapshotCache.update(userId, transform)
        }

        private fun clearCached(userId: String) {
            snapshotCache.clear(userId)
        }
    }
    private val supabaseUrl = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val anonKey = BuildConfig.SUPABASE_ANON_KEY
    private val configured = supabaseUrl.isNotBlank() && anonKey.isNotBlank()
    private val sessionStore = SessionStore(context.applicationContext)
    private val preferenceStore = AccountPreferencesStore(context.applicationContext)
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true }
    private val clientDelegate = lazy {
        HttpClient(Android) {
            install(HttpTimeout) {
                requestTimeoutMillis = 30_000
                connectTimeoutMillis = 10_000
                socketTimeoutMillis = 30_000
            }
            install(ContentNegotiation) { json(json) }
            expectSuccess = false
        }
    }
    private val client by clientDelegate

    suspend fun rememberedPreferences(userId: String): AccountSettingsSnapshot? = preferenceStore.read(userId)

    suspend fun load(forceRefresh: Boolean = false): AccountSettingsSnapshot {
        val session = withContext(Dispatchers.IO) { sessionStore.read() }
        val userId = session?.user?.id
        val cachedSnapshot = cached(userId)

        if (!configured || session == null || userId.isNullOrBlank()) {
            return cachedSnapshot ?: AccountSettingsSnapshot()
        }

        return try {
            snapshotCache.getOrLoad(userId, forceRefresh) {
                coroutineScope {
                    val profileDeferred = async {
                        getTable<ProfileSettingsRow>(
                            table = "profiles",
                            token = session.accessToken,
                            params = mapOf(
                                "select" to "display_name,avatar_url,bio,hide_last_seen,welcome_type,welcome_video_url",
                                "id" to "eq.$userId",
                                "limit" to "1",
                            ),
                        ).firstOrNull()
                    }
                    val privateProfileDeferred = async {
                        loadPrivateProfile(session.accessToken)
                    }
                    val notificationDeferred = async {
                        getTable<NotificationPreferenceRow>(
                            table = "notification_preferences",
                            token = session.accessToken,
                            params = mapOf(
                                "select" to "allow_promo,allow_price_alerts",
                                "user_id" to "eq.$userId",
                                "limit" to "1",
                            ),
                        ).firstOrNull()
                    }
                    val blocksDeferred = async {
                        getTable<BlockedRow>(
                            table = "blocked_users",
                            token = session.accessToken,
                            params = mapOf(
                                "select" to "blocked_id,created_at",
                                "blocker_id" to "eq.$userId",
                                "order" to "created_at.desc",
                                "limit" to "100",
                            ),
                        )
                    }

                    val profile = profileDeferred.await()
                    val privateProfile = privateProfileDeferred.await()
                    val notification = notificationDeferred.await()
                    val blocks = blocksDeferred.await()

                    val blockedIds = blocks.map { it.blockedId }.distinct()
                    val blockedProfiles = if (blockedIds.isEmpty()) {
                        emptyMap()
                    } else {
                        getTable<BlockedProfileRow>(
                            table = "profiles_public",
                            token = session.accessToken,
                            params = mapOf(
                                "select" to "id,display_name,avatar_url",
                                "id" to "in.(${blockedIds.joinToString(",")})",
                                "limit" to blockedIds.size.coerceAtMost(100).toString(),
                            ),
                        ).associateBy { it.id }
                    }

                    val blockedAccounts = blocks.map { block ->
                        val blockedProfile = blockedProfiles[block.blockedId]
                        BlockedAccount(
                            id = block.blockedId,
                            displayName = blockedProfile?.displayName?.trim().takeUnless { it.isNullOrBlank() }
                                ?: "Usuário da AfiliShop",
                            avatarUrl = blockedProfile?.avatarUrl,
                            blockedAt = block.createdAt,
                        )
                    }

                    AccountSettingsSnapshot(
                        displayName = profile?.displayName.orEmpty(),
                        avatarUrl = profile?.avatarUrl,
                        bio = profile?.bio.orEmpty(),
                        phone = privateProfile?.phone ?: cachedSnapshot?.phone.orEmpty(),
                        welcomeType = profile?.welcomeType ?: "animation",
                        welcomeVideoUrl = profile?.welcomeVideoUrl,
                        activityStatusEnabled = profile?.hideLastSeen != true,
                        allowPromo = notification?.allowPromo ?: true,
                        allowPriceAlerts = notification?.allowPriceAlerts ?: true,
                        blockedAccounts = blockedAccounts,
                    )
                }
            }.also {
                // A response invalidated by account removal must not recreate disk preferences.
                if (cached(userId) == it) persistPreferences(userId, it)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            cached(userId) ?: preferenceStore.read(userId) ?: AccountSettingsSnapshot()
        }
    }

    suspend fun saveProfile(displayName: String, bio: String, phone: String): Boolean {
        val session = sessionStore.read() ?: return false
        val userId = session.user?.id ?: return false
        val response = client.patch("$supabaseUrl/rest/v1/profiles") {
            commonHeaders(session.accessToken)
            header("Prefer", "return=minimal")
            url.parameters.append("id", "eq.$userId")
            setBody(
                buildJsonObject {
                    put("display_name", displayName.trim())
                    if (bio.isBlank()) put("bio", JsonNull) else put("bio", bio.trim())
                    if (phone.isBlank()) put("phone", JsonNull) else put("phone", phone.trim())
                },
            )
        }
        val ok = response.status.value in 200..299
        if (ok) {
            updateCached(userId) {
                it.copy(
                    displayName = displayName.trim(),
                    bio = bio.trim(),
                    phone = phone.trim(),
                )
            }
        }
        return ok
    }

    suspend fun setWelcomeType(type: String): Boolean {
        if (type !in setOf("off", "animation", "video")) return false
        val session = sessionStore.read() ?: return false
        val userId = session.user?.id ?: return false
        val response = client.patch("$supabaseUrl/rest/v1/profiles") {
            commonHeaders(session.accessToken)
            header("Prefer", "return=minimal")
            url.parameters.append("id", "eq.$userId")
            setBody(mapOf("welcome_type" to type))
        }
        val ok = response.status.value in 200..299
        if (ok) updateCached(userId) { it.copy(welcomeType = type) }
        return ok
    }

    suspend fun setActivityStatus(enabled: Boolean): Boolean {
        val session = sessionStore.read() ?: return false
        val userId = session.user?.id ?: return false
        val response = client.patch("$supabaseUrl/rest/v1/profiles") {
            commonHeaders(session.accessToken)
            header("Prefer", "return=minimal")
            url.parameters.append("id", "eq.$userId")
            setBody(json.encodeToString(mapOf("hide_last_seen" to !enabled)))
        }
        val ok = response.status.value in 200..299
        if (ok) {
            updateCached(userId) { it.copy(activityStatusEnabled = enabled) }
            val base = cached(userId) ?: preferenceStore.read(userId)
            if (base != null) persistPreferences(userId, base.copy(activityStatusEnabled = enabled))
        }
        return ok
    }

    suspend fun setNotificationPreferences(allowPromo: Boolean, allowPriceAlerts: Boolean): Boolean {
        val session = sessionStore.read() ?: return false
        val userId = session.user?.id ?: return false
        val response = client.post("$supabaseUrl/rest/v1/notification_preferences") {
            commonHeaders(session.accessToken)
            header("Prefer", "resolution=merge-duplicates,return=minimal")
            url.parameters.append("on_conflict", "user_id")
            setBody(NotificationPreferenceUpsert(userId, allowPromo, allowPriceAlerts))
        }
        val ok = response.status.value in 200..299
        if (ok) {
            updateCached(userId) {
                it.copy(
                    allowPromo = allowPromo,
                    allowPriceAlerts = allowPriceAlerts,
                )
            }
            val base = cached(userId) ?: preferenceStore.read(userId)
            if (base != null) persistPreferences(userId, base.copy(allowPromo = allowPromo, allowPriceAlerts = allowPriceAlerts))
        }
        return ok
    }

    suspend fun unblockUser(targetUserId: String): Boolean {
        if (targetUserId.isBlank()) return false
        val session = sessionStore.read() ?: return false
        val userId = session.user?.id ?: return false
        val response = client.post("$supabaseUrl/rest/v1/rpc/unblock_user") {
            commonHeaders(session.accessToken)
            setBody(UnblockRequest(targetUserId))
        }
        val ok = response.status.value in 200..299
        if (ok) {
            updateCached(userId) {
                it.copy(
                    blockedAccounts = it.blockedAccounts.filterNot { blocked ->
                        blocked.id == targetUserId
                    },
                )
            }
        }
        return ok
    }

    suspend fun deleteAccount(): Result<Unit> = runCatching {
        val session = sessionStore.read() ?: error("Sessão não encontrada.")
        val response = client.post("$supabaseUrl/rest/v1/rpc/delete_user_account") {
            commonHeaders(session.accessToken)
            setBody("{}")
        }
        if (response.status.value !in 200..299) {
            error(response.bodyAsText().ifBlank { "Não foi possível excluir a conta." })
        }
        session.user?.id?.let {
            clearCached(it)
            try { preferenceStore.clear(it) } catch (_: IOException) { }
        }
        sessionStore.clear()
    }

    fun close() {
        if (clientDelegate.isInitialized()) client.close()
    }

    private suspend fun persistPreferences(userId: String, snapshot: AccountSettingsSnapshot) {
        try { preferenceStore.write(userId, snapshot) } catch (_: IOException) { }
    }

    private fun io.ktor.client.request.HttpRequestBuilder.commonHeaders(token: String) {
        header("apikey", anonKey)
        bearerAuth(token)
        header("Content-Type", "application/json")
    }

    private suspend fun getTableResponse(
        table: String,
        token: String,
        params: Map<String, String>,
    ): HttpResponse = client.get("$supabaseUrl/rest/v1/$table") {
        commonHeaders(token)
        params.forEach { (key, value) -> url.parameters.append(key, value) }
    }

    private suspend inline fun <reified T> getTable(
        table: String,
        token: String,
        params: Map<String, String>,
    ): List<T> {
        var response = getTableResponse(table, token, params)
        if (response.status.value == 401) {
            refreshStoredSession(token)?.let { refreshed ->
                response = getTableResponse(table, refreshed.accessToken, params)
            }
        }

        check(response.status.value in 200..299) { "Não foi possível atualizar as preferências." }
        return response.body()
    }

    private suspend fun loadPrivateProfile(token: String): PrivateProfileRow? {
        suspend fun fetch(accessToken: String) = client.post(
            "$supabaseUrl/rest/v1/rpc/get_my_private_profile",
        ) {
            commonHeaders(accessToken)
            setBody("{}")
        }

        var response = fetch(token)
        if (response.status.value == 401) {
            refreshStoredSession(token)?.let { refreshed ->
                response = fetch(refreshed.accessToken)
            }
        }
        if (response.status.value !in 200..299) return null
        val raw = response.bodyAsText()
        return runCatching { json.decodeFromString<List<PrivateProfileRow>>(raw).firstOrNull() }
            .recoverCatching { json.decodeFromString<PrivateProfileRow>(raw) }
            .getOrNull()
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
}
