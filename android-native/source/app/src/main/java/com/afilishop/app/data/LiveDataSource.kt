package com.afilishop.app.data

import com.afilishop.app.model.*
import kotlinx.coroutines.flow.Flow

/** Only known server guard reasons may reach the chat UI. */
class LiveChatRejected(val reason: String, message: String) : IllegalStateException(message)

internal fun liveChatRejection(reason: String?): LiveChatRejected? {
    val notice = when (reason) {
        "live_chat_auth_required" -> "Entre novamente para comentar."
        "live_chat_room_closed" -> "Esta live não aceita mais comentários."
        "live_chat_invalid_message" -> "Escreva uma mensagem válida de até 300 caracteres."
        "live_chat_disabled" -> "O criador desativou os comentários."
        "live_chat_muted" -> "Você está temporariamente silenciado neste chat."
        "live_chat_keyword_blocked" -> "Esta mensagem contém um termo bloqueado nesta live."
        "live_chat_slow_down" -> "Aguarde alguns segundos antes de comentar novamente."
        "live_chat_duplicate" -> "Evite repetir a mesma mensagem."
        else -> return null
    }
    return LiveChatRejected(requireNotNull(reason), notice)
}

interface LiveDataSource {
    suspend fun listLiveRooms(): List<LiveRoom>
    suspend fun listLiveGifts(): List<LiveGift>
    suspend fun liveGiftBalance(userId: String): Int?
    suspend fun liveEligibility(userId: String): LiveEligibility
    suspend fun startLive(title: String, coverUrl: String? = null): Result<LiveActionResponse>
    suspend fun joinLive(liveId: String): Result<LiveActionResponse>
    suspend fun leaveLive(liveId: String): Result<Boolean>
    suspend fun endLive(liveId: String): Result<Boolean>
    suspend fun sendLiveGiftOnce(liveId: String, giftId: String, quantity: Int, requestId: String, expectedPrice: Int): Result<String?> =
        sendLiveGift(liveId, giftId, quantity).map { null }
    suspend fun recentLiveGifts(liveId: String, since: String): List<LiveGiftSend> = emptyList()
    suspend fun sendLiveGift(liveId: String, giftId: String, quantity: Int): Result<Boolean>
    suspend fun liveRoom(liveId: String): LiveRoom?
    suspend fun livePeople(ids: List<String>): Map<String, LivePerson>
    suspend fun liveEntrancePerson(userId: String): LivePerson?
    suspend fun liveChatHistory(liveId: String): List<LiveChatRow>
    suspend fun sendLiveChat(row: LiveChatRow): LiveChatRow
    suspend fun likeLive(liveId: String, delta: Int): Long
    fun observeLive(liveId: String, entrance: LiveEntrance): Flow<LiveUpdate>
    suspend fun broadcastLiveFollow(liveId: String, entrance: LiveEntrance)
    suspend fun resolveLiveMedia(url: String?): String?
    suspend fun isFollowing(followerId: String, followingId: String): Boolean
    suspend fun setFollow(followerId: String, followingId: String, following: Boolean): Boolean
}
