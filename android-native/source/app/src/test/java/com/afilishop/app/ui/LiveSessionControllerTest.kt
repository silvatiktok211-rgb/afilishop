package com.afilishop.app.ui

import com.afilishop.app.data.LiveDataSource
import com.afilishop.app.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.junit.Assert.*
import org.junit.Test

class LiveSessionControllerTest {
    private class Backend : LiveDataSource {
        var room = LiveRoom("room", hostId = "host", isLive = true, totalLikes = 10)
        val updates = MutableSharedFlow<LiveUpdate>(extraBufferCapacity = 10)
        var joins = 0
        var starts = 0
        var startTitle: String? = null
        var failStart = false
        var startGate: CompletableDeferred<Unit>? = null
        var roomLoads = 0
        var recovered = emptyList<LiveGiftSend>()
        override suspend fun recentLiveGifts(liveId: String, since: String) = recovered
        var giftLoads = 0
        var eligibilityLoads = 0
        var failRooms = false
        var roomsGate: CompletableDeferred<Unit>? = null
        var leaves = 0
        var ends = 0
        var gifts = 0
        var likes = 0
        var joinGate: CompletableDeferred<Unit>? = null
        var sendGate: CompletableDeferred<Unit>? = null
        var giftGate: CompletableDeferred<Unit>? = null
        var leaveGate: CompletableDeferred<Unit>? = null
        var mediaGate: CompletableDeferred<Unit>? = null
        var balance: Int? = 1000
        var giftQuantity = 0
        val keys = mutableListOf<String>()
        override suspend fun sendLiveGiftOnce(liveId: String, giftId: String, quantity: Int, requestId: String, expectedPrice: Int): Result<String?> {
            keys.add(requestId)
            return sendLiveGift(liveId, giftId, quantity).map { "event-$requestId" }
        }
        var failGift = false
        var failLeave = false
        var failSend = false
        val sent = mutableListOf<LiveChatRow>()
        var history: List<LiveChatRow> = emptyList()
        private fun session() = Result.success(LiveActionResponse(true, live = room, appId = "app", channel = "channel", uid = 123))
        override suspend fun listLiveRooms(): List<LiveRoom> { roomLoads++; roomsGate?.await(); if (failRooms) error("offline"); return listOf(room) }
        override suspend fun listLiveGifts(): List<LiveGift> { giftLoads++; return listOf(LiveGift("deer", "Cervo Celestial", costPoints = 0), LiveGift("rose", "Rosa", costPoints = 10, videoUrl = "https://example.invalid/rose.mp4")) }
        override suspend fun liveGiftBalance(userId: String) = balance
        override suspend fun liveEligibility(userId: String): LiveEligibility { eligibilityLoads++; return LiveEligibility(500, false) }
        override suspend fun startLive(title: String, coverUrl: String?): Result<LiveActionResponse> {
            starts++; startTitle = title; startGate?.await()
            if (failStart) return Result.failure(Exception("offline"))
            room = room.copy(hostId = "viewer"); return session()
        }
        override suspend fun joinLive(liveId: String): Result<LiveActionResponse> { joins++; joinGate?.await(); return session() }
        override suspend fun leaveLive(liveId: String): Result<Boolean> { leaves++; leaveGate?.await(); return if (failLeave) Result.failure(Exception("offline")) else Result.success(true) }
        override suspend fun endLive(liveId: String): Result<Boolean> { ends++; return Result.success(true) }
        override suspend fun sendLiveGift(liveId: String, giftId: String, quantity: Int): Result<Boolean> { gifts++; giftQuantity = quantity; giftGate?.await(); if (failGift) return Result.failure(Exception("Presente não enviado")); if (giftId == "rose") balance = balance?.minus(quantity * 10); return Result.success(true) }
        override suspend fun liveRoom(liveId: String) = room
        override suspend fun livePeople(ids: List<String>) = ids.associateWith { LivePerson(it, displayName = it) }
        override suspend fun liveEntrancePerson(userId: String) = LivePerson(userId, displayName = userId, welcomeType = "off")
        override suspend fun liveChatHistory(liveId: String) = history
        override suspend fun sendLiveChat(row: LiveChatRow): LiveChatRow { sent += row; sendGate?.await(); if (failSend) error("offline"); return row }
        override suspend fun likeLive(liveId: String, delta: Int): Long { likes += delta; room = room.copy(totalLikes = room.totalLikes + delta); return room.totalLikes }
        override fun observeLive(liveId: String, entrance: LiveEntrance) = updates.onStart { emit(LiveUpdate.Subscribed) }
        override suspend fun broadcastLiveFollow(liveId: String, entrance: LiveEntrance) {}
        override suspend fun resolveLiveMedia(url: String?): String? { if (url != null) mediaGate?.await(); return url }
        override suspend fun isFollowing(followerId: String, followingId: String) = false
        override suspend fun setFollow(followerId: String, followingId: String, following: Boolean) = following
    }

    private fun checkLive(allowed: Boolean = true, chatClock: () -> Long = { System.nanoTime() / 1_000_000L }, block: suspend (Backend, LiveSessionController) -> Unit) = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val backend = Backend()
        val controller = LiveSessionController(backend, scope, { "viewer" }, { allowed }, chatNowMillis = chatClock)
        try { controller.load(); block(backend, controller) } finally { scope.cancel() }
    }

    @Test fun feedDiscoveryLoadsOnlyRoomsAndSharesTheirFreshCacheWithTheLobby() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val backend = Backend()
        var now = 1L
        val c = LiveSessionController(backend, scope, { "viewer" }, { true }, { now })
        try {
            c.loadRooms(); c.loadRooms()
            assertEquals(1, backend.roomLoads)
            assertEquals(0, backend.giftLoads)
            assertEquals(0, backend.eligibilityLoads)
            assertEquals(0, backend.joins)
            assertNull(c.state.value.active)
            c.load()
            assertEquals(1, backend.roomLoads)
            assertEquals(1, backend.giftLoads)
            now += 30_000
            c.loadRooms()
            assertEquals(2, backend.roomLoads)
        } finally { scope.cancel() }
    }

    @Test fun failedDiscoveryRetainsUsableRoomsAndCanRetry() = checkLive { backend, c ->
        backend.failRooms = true
        c.loadRooms(force = true)
        assertEquals(listOf(backend.room), c.state.value.rooms)
        assertNotNull(c.state.value.roomsError)
        assertFalse(c.state.value.roomsLoading)
        backend.failRooms = false
        backend.room = backend.room.copy(isLive = false)
        c.loadRooms(force = true)
        assertTrue(c.state.value.rooms.isEmpty())
        assertNull(c.state.value.roomsError)
    }

    @Test fun discoveryDeduplicatesInflightRequestsAndAccountSwitchDiscardsOldResponse() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val backend = Backend()
        var account = "viewer"
        val c = LiveSessionController(backend, scope, { account }, { true })
        try {
            backend.roomsGate = CompletableDeferred()
            c.loadRooms(); c.loadRooms(force = true)
            assertEquals(1, backend.roomLoads)
            account = "other"
            c.reset()
            backend.roomsGate!!.complete(Unit)
            yield()
            assertTrue(c.state.value.rooms.isEmpty())
            assertFalse(c.state.value.roomsLoading)
            c.loadRooms()
            assertEquals(2, backend.roomLoads)
            assertEquals(listOf(backend.room), c.state.value.rooms)
        } finally { scope.cancel() }
    }

    @Test fun accessDeniedNeverRequestsCredentials() = checkLive(allowed = false) { backend, c ->
        c.enter(liveId = "room")
        assertEquals(0, backend.joins)
        assertNull(c.state.value.active)
    }

    @Test fun hostSettingsAreAppliedOnlyAfterAnExplicitSuccessfulStart() = checkLive { backend, c ->
        assertEquals(0, backend.starts)
        assertNull(c.state.value.active)
        val chosen = LiveBroadcastSettings(micOn = false, frontCamera = false)
        c.enter(title = "Meus achados", settings = chosen)
        assertEquals(1, backend.starts)
        assertEquals("Meus achados", backend.startTitle)
        assertEquals(chosen, c.state.value.broadcastSettings)
        assertEquals("viewer", c.state.value.active?.live?.hostId)
    }

    @Test fun repeatedStartTapsKeepOneRequestAndTheOriginalSelectedSettings() = checkLive { backend, c ->
        backend.startGate = CompletableDeferred()
        val chosen = LiveBroadcastSettings(micOn = false, frontCamera = false)
        c.enter(title = "Primeira", settings = chosen)
        c.enter(title = "Duplicada", settings = LiveBroadcastSettings())
        assertEquals(1, backend.starts)
        assertTrue(c.state.value.busy)
        backend.startGate!!.complete(Unit); yield()
        assertEquals(chosen, c.state.value.broadcastSettings)
        assertEquals("Primeira", backend.startTitle)
    }

    @Test fun failedStartDoesNotPublishOrRetryAutomatically() = checkLive { backend, c ->
        backend.failStart = true
        c.enter(title = "Tentativa", settings = LiveBroadcastSettings(micOn = false))
        assertEquals(1, backend.starts)
        assertNull(c.state.value.active)
        assertFalse(c.state.value.busy)
        assertNotNull(c.state.value.error)
        c.load(); yield()
        assertEquals(1, backend.starts)
        backend.failStart = false
        c.enter(title = "Tentativa", settings = LiveBroadcastSettings(micOn = false))
        assertEquals(2, backend.starts)
        assertFalse(c.state.value.broadcastSettings.micOn)
    }

    @Test fun rapidEntryOnlyJoinsOnce() = checkLive { backend, c ->
        backend.joinGate = CompletableDeferred()
        c.enter(liveId = "room"); c.enter(liveId = "room")
        assertEquals(1, backend.joins)
        backend.joinGate!!.complete(Unit)
        yield()
        assertEquals("room", c.state.value.active?.live?.id)
    }

    @Test fun hostExitEndsInsteadOfOnlyDecrementingViewers() = checkLive { backend, c ->
        c.enter(title = "Live")
        assertTrue(c.close())
        assertEquals(1, backend.ends)
        assertEquals(0, backend.leaves)
        assertNull(c.state.value.active)
    }

    @Test fun failedExitKeepsRoomAvailableForRetry() = checkLive { backend, c ->
        c.enter(liveId = "room"); backend.failLeave = true
        assertFalse(c.close())
        assertNotNull(c.state.value.active)
        assertEquals("offline", c.state.value.error)
        backend.failLeave = false
        assertTrue(c.close())
        assertNull(c.state.value.active)
    }

    @Test fun freeGiftDoesNotRequireWalletAndReconnectReplaysOnlyMissingEvents() = checkLive { backend, c ->
        c.enter(liveId = "room")
        backend.balance = null
        c.refreshGiftBalance()
        c.sendGift(LiveGift("deer", "Cervo Celestial", costPoints = 0))
        yield()
        assertEquals(1, backend.gifts)
        assertNull(backend.balance)
        backend.recovered = listOf(LiveGiftSend("missing", "room", "other", "deer"))
        backend.updates.emit(LiveUpdate.Subscribed)
        backend.updates.emit(LiveUpdate.Subscribed)
        yield()
        assertEquals(1, c.state.value.effects.count { it.id == "missing" })
    }

    @Test fun retryKeepsKeyAndRealtimeEchoDoesNotReplay() = checkLive { backend, c ->
        c.enter(liveId = "room")
        val rose = LiveGift("rose", "Rosa", costPoints = 10)
        backend.failGift = true
        c.sendGift(rose)
        backend.failGift = false
        c.sendGift(rose)
        yield()
        assertEquals(2, backend.keys.size)
        assertEquals(backend.keys.first(), backend.keys.last())
        val id = "event-${backend.keys.first()}"
        backend.updates.emit(LiveUpdate.Gift(LiveGiftSend(id, "room", "me", "rose")))
        yield()
        assertEquals(1, c.state.value.effects.count { it.id == id })
        assertEquals(990, c.state.value.giftBalance)
    }

    @Test fun giftDoubleTapMakesOnlyOneDebitRequest() = checkLive { backend, c ->
        c.enter(liveId = "room"); backend.giftGate = CompletableDeferred()
        val gift = LiveGift("rose", "Rosa", costPoints = 10)
        c.sendGift(gift); c.sendGift(gift)
        assertEquals(1, backend.gifts)
        assertTrue(c.state.value.sendingGift)
        backend.giftGate!!.complete(Unit); yield()
        assertFalse(c.state.value.sendingGift)
    }

    @Test fun realtimeEchoBeforeResponseDoesNotDuplicateMessage() = checkLive { backend, c ->
        c.enter(liveId = "room"); backend.sendGate = CompletableDeferred()
        assertTrue(c.sendChat("Olá"))
        val row = backend.sent.single()
        backend.updates.emit(LiveUpdate.Chat(row)); yield()
        backend.sendGate!!.complete(Unit); yield()
        assertEquals(1, c.state.value.chat.count { it.id == row.id })
        assertFalse(c.state.value.chat.single().pending)
    }

    @Test fun lateFailureDoesNotOverwriteConfirmedRealtimeMessage() = checkLive { backend, c ->
        c.enter(liveId = "room"); backend.sendGate = CompletableDeferred(); backend.failSend = true
        c.sendChat("Olá")
        backend.updates.emit(LiveUpdate.Chat(backend.sent.single())); yield()
        backend.sendGate!!.complete(Unit); yield()
        assertFalse(c.state.value.chat.single().failed)
    }

    @Test fun retryRetainsMessageIdAfterLostResponse() {
        var now = 10_000L
        checkLive(chatClock = { now }) { backend, c ->
            c.enter(liveId = "room"); backend.failSend = true
            assertTrue(c.sendChat("Olá"))
            val failed = c.state.value.chat.single()
            assertTrue(failed.failed)
            backend.failSend = false
            assertFalse(c.sendChat(failed.text, failed.id))
            now += 1_000
            assertTrue(c.sendChat(failed.text, failed.id))
            assertEquals(2, backend.sent.size)
            assertEquals(1, backend.sent.map { it.id }.distinct().size)
            assertFalse(c.state.value.chat.single().failed)
        }
    }

    @Test fun liveChatUsesMonotonicClockAndRetainsSpamLimits() {
        var now = 10_000L
        checkLive(chatClock = { now }) { backend, c ->
            c.enter(liveId = "room")
            assertTrue(c.sendChat("Primeira"))
            assertFalse(c.sendChat("Segunda"))
            now += 1_000
            assertFalse(c.sendChat("Primeira"))
            assertTrue(c.sendChat("Segunda"))
            assertEquals(2, backend.sent.size)
        }
    }

    @Test fun historyRefreshDoesNotRestoreFailedStatusOverSavedMessage() = checkLive { backend, c ->
        c.enter(liveId = "room"); backend.failSend = true
        c.sendChat("Resposta perdida")
        backend.history = backend.sent.toList()
        c.refreshActive(); yield()
        assertFalse(c.state.value.chat.single().failed)
        assertEquals(1, c.state.value.chat.size)
    }

    @Test fun endedRoomRejectsChatAndGifts() = checkLive { backend, c ->
        c.enter(liveId = "room")
        backend.updates.emit(LiveUpdate.Room(backend.room.copy(isLive = false))); yield()
        assertFalse(c.sendChat("Depois do fim"))
        c.sendGift(LiveGift("rose", "Rosa"))
        assertEquals(0, backend.gifts)
    }

    @Test fun resetClearsPrivateChatAndStopsOldRoomEvents() = checkLive { backend, c ->
        c.enter(liveId = "room"); c.sendChat("Mensagem privada da sala")
        c.reset()
        backend.updates.emit(LiveUpdate.Chat(LiveChatRow("late", "room", "host", "Tardia"))); yield()
        assertNull(c.state.value.active)
        assertTrue(c.state.value.chat.isEmpty())
    }

    @Test fun likesAreBatchedAndFlushedBeforeLeaving() = checkLive { backend, c ->
        c.enter(liveId = "room"); repeat(12) { c.like() }
        assertEquals(0, backend.likes)
        c.close()
        assertEquals(12, backend.likes)
        assertEquals(1, backend.leaves)
    }

    @Test fun simultaneousExitRequestsOnlyLeaveOnce() = checkLive { backend, c -> coroutineScope {
        c.enter(liveId = "room"); backend.leaveGate = CompletableDeferred()
        val first = async(start = CoroutineStart.UNDISPATCHED) { c.close() }
        val second = async(start = CoroutineStart.UNDISPATCHED) { c.close() }
        assertEquals(1, backend.leaves)
        backend.leaveGate!!.complete(Unit)
        assertTrue(first.await()); assertTrue(second.await())
        assertEquals(1, backend.leaves)
    } }

    @Test fun lateChatResponseCannotEnterANewSessionOfTheSameRoom() = checkLive { backend, c ->
        c.enter(liveId = "room"); backend.sendGate = CompletableDeferred()
        c.sendChat("Mensagem da sessão anterior")
        c.close(); c.enter(liveId = "room")
        backend.sendGate!!.complete(Unit); yield()
        assertTrue(c.state.value.chat.isEmpty())
    }

    @Test fun oldGiftResponseCannotUnlockANewGiftRequest() = checkLive { backend, c ->
        c.enter(liveId = "room")
        val oldRequest = CompletableDeferred<Unit>()
        backend.giftGate = oldRequest
        c.sendGift(LiveGift("rose", "Rosa"))
        c.close(); c.enter(liveId = "room")
        backend.giftGate = CompletableDeferred()
        c.sendGift(LiveGift("rose", "Rosa"))
        oldRequest.complete(Unit); yield()
        assertTrue(c.state.value.sendingGift)
        backend.giftGate!!.complete(Unit); yield()
        assertFalse(c.state.value.sendingGift)
    }

    @Test fun slowGiftMediaDoesNotBlockChatDelivery() = checkLive { backend, c ->
        c.enter(liveId = "room"); backend.mediaGate = CompletableDeferred()
        backend.updates.emit(LiveUpdate.Gift(LiveGiftSend("gift", "room", "sender", "rose"))); yield()
        backend.updates.emit(LiveUpdate.Chat(LiveChatRow("after-gift", "room", "host", "Ao vivo"))); yield()
        assertTrue(c.state.value.chat.any { it.id == "after-gift" })
        assertTrue(c.state.value.effects.isEmpty())
        backend.mediaGate!!.complete(Unit); yield()
        assertEquals("gift", c.state.value.effects.single().id)
    }

    @Test fun giftQuantityUsesCatalogPriceAndRefreshesRealBalance() = checkLive { backend, c ->
        c.enter(liveId = "room"); c.refreshGiftBalance()
        c.sendGift(LiveGift("rose", "Rosa", costPoints = 0), 5)
        assertEquals(5, backend.giftQuantity)
        assertEquals(950, c.state.value.giftBalance)
        assertEquals(5, c.state.value.giftReceipt?.quantity)
    }

    @Test fun insufficientBalanceAndInvalidQuantitiesNeverSendGift() = checkLive { backend, c ->
        backend.balance = 20
        c.enter(liveId = "room"); c.refreshGiftBalance()
        c.sendGift(LiveGift("rose", "Rosa"), 5)
        c.sendGift(LiveGift("rose", "Rosa"), 0)
        c.sendGift(LiveGift("rose", "Rosa"), 100)
        assertEquals(0, backend.gifts)
        assertNull(c.state.value.giftReceipt)
    }

    @Test fun rejectedGiftKeepsBalanceAndNeverShowsSuccessOrRetriesDebit() = checkLive { backend, c ->
        c.enter(liveId = "room"); c.refreshGiftBalance(); backend.failGift = true
        c.sendGift(LiveGift("rose", "Rosa"), 5)
        assertEquals(1, backend.gifts)
        assertEquals(1000, c.state.value.giftBalance)
        assertNull(c.state.value.giftReceipt)
        assertFalse(c.state.value.sendingGift)
        assertEquals(liveActionError("gift_unconfirmed"), c.state.value.error)
    }

    @Test fun entranceBannerQueueIsBoundedAndIgnoresDuplicateJoin() = checkLive { backend, c ->
        c.enter(liveId = "room")
        repeat(8) { backend.updates.emit(LiveUpdate.Entrance(LiveEntrance("visitor-$it"))); yield() }
        val before = c.state.value.entranceNotices
        assertEquals(4, before.size)
        backend.updates.emit(LiveUpdate.Entrance(LiveEntrance("visitor-7"))); yield()
        assertEquals(before, c.state.value.entranceNotices)
        c.entranceFinished(before.first().id)
        assertEquals(3, c.state.value.entranceNotices.size)
        assertEquals(8, c.state.value.recentViewers.size)
    }

    @Test fun publicCountComesFromRoomUpdatesNotEntranceMessages() = checkLive { backend, c ->
        c.enter(liveId = "room")
        backend.updates.emit(LiveUpdate.Entrance(LiveEntrance("visitor"))); yield()
        assertEquals(0, c.state.value.active?.live?.viewerCount)
        backend.updates.emit(LiveUpdate.Room(backend.room.copy(viewerCount = 21, peakViewers = 27))); yield()
        assertEquals(21, c.state.value.active?.live?.viewerCount)
        assertEquals(27, c.state.value.active?.live?.peakViewers)
    }

    @Test fun boundedHistoryKeepsOnlySixtyUniqueEvents() {
        val events = (1..100).map { LiveChatEvent("$it", "user", "Message $it") }
        val result = mergeLiveChat(events.take(50), events)
        assertEquals(60, result.size)
        assertEquals("41", result.first().id)
        assertEquals("100", result.last().id)
    }
}
