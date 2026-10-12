package com.afilishop.app.data

import com.afilishop.app.model.*
import kotlinx.coroutines.flow.Flow

interface LiveDataSource {
    suspend fun listLiveRooms(): List<LiveRoom>
    suspend fun listLiveGifts(): List<LiveGift>
    suspend fun liveGiftBalance(userId: String): Int?
    suspend fun liveEligibility(userId: String): LiveEligibility
    suspend fun startLive(title: String, coverUrl: String? = null): Result<LiveActionResponse>
    suspend fun joinLive(liveId: String): Result<LiveActionResponse>
    suspend fun leaveLive(liveId: String): Result<Boolean>
    suspend fun endLive(liveId: String): Result<Boolean>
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
