package com.afilishop.app.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class LiveChatRow(
    val id: String,
    @SerialName("live_id") val liveId: String,
    @SerialName("user_id") val userId: String,
    val message: String,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class LiveGiftSend(
    val id: String,
    @SerialName("live_id") val liveId: String,
    @SerialName("sender_id") val senderId: String,
    @SerialName("gift_id") val giftId: String,
    val quantity: Int = 1,
)

@Serializable
data class LivePerson(
    val id: String,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("is_admin") val isAdmin: Boolean = false,
    @SerialName("welcome_type") val welcomeType: String? = null,
    @SerialName("welcome_video_url") val welcomeVideoUrl: String? = null,
)

@Serializable
data class LiveEntrance(
    @SerialName("user_id") val userId: String,
    val ts: Long = 0,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("is_admin") val isAdmin: Boolean = false,
    @SerialName("welcome_type") val welcomeType: String? = null,
    @SerialName("welcome_video_url") val welcomeVideoUrl: String? = null,
)

@Serializable
data class LivePermissionRow(@SerialName("live_permission") val allowed: Boolean = false)

data class LiveEligibility(val followers: Int, val permitted: Boolean) {
    fun canHost(isAdmin: Boolean) = isAdmin || permitted || followers >= 500
}

enum class LiveEventKind { CHAT, JOIN, FOLLOW, GIFT }
data class LiveChatEvent(
    val id: String,
    val userId: String,
    val text: String,
    val person: LivePerson? = null,
    val kind: LiveEventKind = LiveEventKind.CHAT,
    val pending: Boolean = false,
    val failed: Boolean = false,
)

data class LiveEffect(
    val id: String,
    val text: String,
    val imageUrl: String? = null,
    val videoUrl: String? = null,
    val emoji: String? = null,
    val welcome: Boolean = false,
    val giftId: String? = null,
    val senderId: String? = null,
    val senderName: String? = null,
    val senderAvatar: String? = null,
    val giftName: String? = null,
    val quantity: Int = 1,
    val priceCoins: Int = 0,
)

sealed interface LiveUpdate {
    data class Room(val room: LiveRoom) : LiveUpdate
    data class Chat(val row: LiveChatRow) : LiveUpdate
    data class Gift(val row: LiveGiftSend) : LiveUpdate
    data class Entrance(val row: LiveEntrance, val follow: Boolean = false) : LiveUpdate
    data object Removed : LiveUpdate
    data object Subscribed : LiveUpdate
}

/** A POST response, realtime echo and history refresh may arrive in any order. */
fun mergeLiveChat(current: List<LiveChatEvent>, incoming: List<LiveChatEvent>): List<LiveChatEvent> {
    val events = LinkedHashMap<String, LiveChatEvent>()
    current.forEach { events[it.id] = it }
    incoming.forEach { event ->
        val previous = events[event.id]
        // A late timeout or optimistic retry cannot overwrite a confirmed echo.
        if (previous == null || previous.pending || previous.failed || (!event.pending && !event.failed)) events[event.id] = event
    }
    return events.values.toList().takeLast(60)
}

fun liveActionError(code: String?): String = when (code) {
    "gift_service_unavailable", "live_action_failed" -> "O serviço de presentes está indisponível no momento."
    "gift_failed", "gift_unconfirmed", "gift_processing_failed" -> "Envio não confirmado. Tente novamente com o mesmo presente e quantidade."
    "gift_not_joined" -> "Entre novamente na live para enviar presentes."
    "gift_access_denied" -> "Esta conta não tem permissão para enviar presentes."
    "gift_self" -> "Você não pode enviar presentes para a própria live."
    "gift_unavailable", "gift_price_changed" -> "O presente mudou ou ficou indisponível. Reabra o catálogo."
    "gift_request_conflict" -> "Esta solicitação já foi usada para outro envio."
    "invalid_request", "invalid_payload" -> "Confira os dados da solicitação."
    "live_permission_required" -> "Você precisa de 500 seguidores ou de uma liberação para transmitir."
    "live_not_active" -> "Esta live já foi encerrada."
    "insufficient_points" -> "Você não tem pontos suficientes para este presente."
    "unauthorized" -> "Sua sessão expirou. Entre novamente."
    "server_not_configured" -> "O serviço de live está indisponível no momento."
    else -> "Não foi possível concluir. Confira sua conexão e tente novamente."
}
