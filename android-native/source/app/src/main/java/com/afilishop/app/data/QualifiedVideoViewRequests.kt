package com.afilishop.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

const val MIN_VIDEO_VIEW_PLAY_MS = 3_000L

@Serializable
data class QualifiedVideoViewStart(
    val ok: Boolean = false,
    val reason: String? = null,
    @SerialName("view_token") val viewToken: String? = null,
    @SerialName("viewer_token") val viewerToken: String? = null,
    @SerialName("views_count") val viewsCount: Long? = null,
)
@Serializable
data class QualifiedVideoViewReceipt(
    val ok: Boolean = false,
    val counted: Boolean = false,
    val reason: String? = null,
    @SerialName("retry_after_ms") val retryAfterMs: Long? = null,
    @SerialName("views_count") val viewsCount: Long? = null,
)
interface VideoViewGuestStore {
    fun read(): String?
    fun write(token: String?)
}

/** Two requests per qualified impression, never a per-second network heartbeat.
 * The server owns identity, clock, cooldown, deduplication and the official count.
 */
class QualifiedVideoViewRequests(
    private val guestStore: VideoViewGuestStore,
    private val identity: () -> String,
    private val beginRequest: suspend (String, String, String?) -> QualifiedVideoViewStart,
    private val confirmRequest: suspend (String, Long, String?) -> QualifiedVideoViewReceipt,
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
    private val wait: suspend (Long) -> Unit = { delay(it) },
) {
    private data class Pending(val start: QualifiedVideoViewStart, val acknowledgedAt: Long)
    private val pending = LinkedHashMap<String, Pending>()
    private val startMutex = Mutex()
    private fun key(video: String, impression: String, actor: String) = "$actor:$video:$impression"

    suspend fun begin(video: String, impression: String): QualifiedVideoViewStart? {
        val actor = identity()
        return startMutex.withLock {
            val key = key(video, impression, actor)
            pending[key]?.start ?: safe {
                var result = beginRequest(video, impression, guestStore.read())
                if (result.reason == "invalid_guest") {
                    guestStore.write(null)
                    result = beginRequest(video, impression, null)
                }
                result.viewerToken?.let(guestStore::write)
                if (actor != identity()) return@safe null
                // Failed attempts may be retried after connectivity returns.
                if (result.ok) {
                    pending[key] = Pending(result, clock())
                    while (pending.size > 64) pending.remove(pending.keys.first())
                }
                result
            }
        }
    }

    suspend fun confirm(video: String, impression: String, watchedMs: Long): QualifiedVideoViewReceipt? {
        if (watchedMs < MIN_VIDEO_VIEW_PLAY_MS) return null
        val actor = identity()
        val start = begin(video, impression) ?: return null
        val token = start.viewToken ?: return QualifiedVideoViewReceipt(
            ok = start.ok, reason = start.reason, viewsCount = start.viewsCount,
        )
        val acknowledgedAt = startMutex.withLock { pending[key(video, impression, actor)]?.acknowledgedAt } ?: return null
        // Waiting from acknowledgement is conservative: server time also must
        // have elapsed. A finished local playback can still submit its proof.
        wait((MIN_VIDEO_VIEW_PLAY_MS - (clock() - acknowledgedAt)).coerceAtLeast(0))
        if (actor != identity()) return null
        return safe {
            // Claim exactly the minimum proof; complete watch quality has its
            // own endpoint and does not increment this public count.
            var result = confirmRequest(token, MIN_VIDEO_VIEW_PLAY_MS, guestStore.read())
            if (result.reason == "too_early") {
                wait((result.retryAfterMs ?: 250).coerceIn(1, MIN_VIDEO_VIEW_PLAY_MS) + 50)
                if (actor != identity()) return@safe null
                result = confirmRequest(token, MIN_VIDEO_VIEW_PLAY_MS, guestStore.read())
            }
            result
        }
    }

    private suspend fun <T> safe(action: suspend () -> T): T? = try {
        action()
    } catch (cancelled: CancellationException) { throw cancelled
    } catch (_: Exception) { null } // Analytics must never stop the player.
}
