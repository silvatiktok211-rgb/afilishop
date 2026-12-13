package com.afilishop.app.ui

import com.afilishop.app.data.LiveDataSource
import com.afilishop.app.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

data class NativeLiveState(
    val rooms: List<LiveRoom> = emptyList(),
    val gifts: List<LiveGift> = emptyList(),
    val active: LiveActionResponse? = null,
    val broadcastSettings: LiveBroadcastSettings = LiveBroadcastSettings(),
    val eligibility: LiveEligibility? = null,
    val loading: Boolean = false,
    val roomsLoading: Boolean = false,
    val roomsError: String? = null,
    val busy: Boolean = false,
    val sendingGift: Boolean = false,
    val giftBalance: Int? = null,
    val balanceLoading: Boolean = false,
    val balanceError: Boolean = false,
    val giftReceipt: LiveGiftReceipt? = null,
    val giftImages: Map<String, String> = emptyMap(),
    val following: Boolean = false,
    val followingBusy: Boolean = false,
    val error: String? = null,
    val chatError: String? = null,
    val chat: List<LiveChatEvent> = emptyList(),
    val recentViewers: List<LivePerson> = emptyList(),
    val entranceNotices: List<LiveEntranceNotice> = emptyList(),
    val effects: List<LiveEffect> = emptyList(),
    val pendingLikes: Int = 0,
    val ended: Boolean = false,
)

/** Owns one room at a time; no camera, polling or networking in composition. */
class LiveSessionController(
    private val repository: LiveDataSource,
    private val scope: CoroutineScope,
    private val userId: () -> String?,
    private val allow: (String) -> Boolean,
    private val nowMillis: () -> Long = System::currentTimeMillis,
    private val chatNowMillis: () -> Long = { System.nanoTime() / 1_000_000L },
) {
    private val mutable = MutableStateFlow(NativeLiveState())
    val state: StateFlow<NativeLiveState> = mutable.asStateFlow()
    private var account: String? = null
    private var roomJob: Job? = null
    private var entryJob: Job? = null
    private var refreshJob: Job? = null
    private var loadJob: Job? = null
    private var roomsJob: Job? = null
    private var roomsLoadedAt: Long? = null
    private var roomsRequest = 0L
    private var likeJob: Job? = null
    private var balanceJob: Job? = null
    private var giftImagesJob: Job? = null
    private var balanceLoadedAt = 0L
    private var balanceRevision = 0L
    private var loadedAt = 0L
    private var roomGeneration = 0L
    private val closeMutex = Mutex()
    private val people = LinkedHashMap<String, LivePerson>()
    private val giftEcho = MutableSharedFlow<LiveUpdate.Gift>(extraBufferCapacity = 24)
    private val pendingGiftKeys = LinkedHashMap<String, String>()
    private var lastGift: Pair<String, Long>? = null
    private val giftIds = LinkedHashSet<String>()
    private val entrances = LinkedHashMap<String, Long>()
    private var entrance: LiveEntrance? = null
    private var chatLimitRoom: String? = null
    private val chatSendTimes = ArrayDeque<Long>()
    private var previousChatText = ""
    private var previousChatTime: Long? = null

    private fun current(id: String, generation: Long = roomGeneration) = generation == roomGeneration && mutable.value.active?.live?.id == id && account == userId()
    fun clearError() { mutable.update { it.copy(error = null) } }

    /** Shared discovery cache: the feed needs rooms, not gifts or host eligibility. */
    fun loadRooms(force: Boolean = false) {
        if (account != userId()) reset()
        account = userId()
        val age = roomsLoadedAt?.let { nowMillis() - it }
        if (roomsJob?.isActive == true || (!force && age != null && age in 0 until 30_000)) return
        val owner = account
        val request = ++roomsRequest
        mutable.update { it.copy(roomsLoading = true, roomsError = null) }
        roomsJob = scope.launch {
            try {
                val rooms = repository.listLiveRooms().filter { it.isLive }.distinctBy { it.id }
                if (owner == userId() && request == roomsRequest) {
                    roomsLoadedAt = nowMillis()
                    mutable.update { it.copy(rooms = rooms) }
                }
            } catch (e: CancellationException) { throw e
            } catch (_: Exception) {
                // Keep usable cached rooms. Discovery must never interrupt the video feed.
                if (owner == userId() && request == roomsRequest) mutable.update {
                    it.copy(roomsError = "Não foi possível atualizar as lives. Tente novamente.")
                }
            } finally {
                if (owner == userId() && request == roomsRequest) mutable.update { it.copy(roomsLoading = false) }
            }
        }
    }

    fun load(force: Boolean = false) {
        if (account != userId()) reset()
        account = userId()
        loadRooms(force)
        if (loadJob?.isActive == true || (!force && loadedAt > 0 && nowMillis() - loadedAt < 15_000)) return
        val owner = account
        mutable.update { it.copy(loading = true, error = null) }
        loadJob = scope.launch {
            try {
                supervisorScope {
                    // Gifts must never delay or prevent a fresh hosting permission.
                    val gifts = launch {
                        try {
                            val g = repository.listLiveGifts()
                            if (owner == userId()) mutable.update { it.copy(gifts = g) }
                        } catch (e: CancellationException) { throw e }
                        catch (_: Exception) { /* Keep the previous gift catalog. */ }
                    }
                    val eligible = owner?.let { repository.liveEligibility(it) }
                    if (owner == userId()) {
                        mutable.update { it.copy(eligibility = eligible) }
                        loadedAt = nowMillis()
                    }
                    gifts.join()
                }
            } catch (e: CancellationException) { throw e
            } catch (_: Exception) {
                if (owner == userId()) mutable.update { it.copy(eligibility = null, error = "Não foi possível consultar sua autorização de live. Atualize e tente novamente.") }
            } finally { if (owner == userId()) mutable.update { it.copy(loading = false) } }
        }
    }

    fun enter(title: String? = null, liveId: String? = null, settings: LiveBroadcastSettings = LiveBroadcastSettings()) {
        if (mutable.value.busy || mutable.value.active != null || !allow(if (liveId == null) "iniciar uma live" else "entrar em uma live")) return
        val owner = userId() ?: return
        account = owner
        mutable.update { it.copy(busy = true, error = null) }
        entryJob = scope.launch {
            try {
                val response = (if (liveId == null) repository.startLive(title.orEmpty()) else repository.joinLive(liveId)).getOrThrow()
                if (owner != userId()) return@launch
                val room = response.live ?: error("Resposta da live incompleta.")
                if (response.appId.isNullOrBlank() || response.channel.isNullOrBlank() || response.uid == null) {
                    if (room.hostId == owner) repository.endLive(room.id) else repository.leaveLive(room.id)
                    error("Não foi possível preparar a transmissão.")
                }
                val host = mutable.value.rooms.firstOrNull { it.id == room.id }?.host
                roomGeneration++
                mutable.update { it.copy(active = response.copy(live = room.copy(host = host)),
                    broadcastSettings = if (liveId == null && room.hostId == owner) settings else LiveBroadcastSettings(),
                    ended = false, chat = emptyList(), effects = emptyList(), recentViewers = emptyList(), entranceNotices = emptyList(), pendingLikes = 0, chatError = null, following = false, giftReceipt = null) }
                observe(room.id, owner)
                prepareGifts()
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) { if (owner == userId()) mutable.update { it.copy(error = e.message ?: "Não foi possível entrar na live.") }
            } finally { if (owner == userId()) mutable.update { it.copy(busy = false) } }
        }
    }

    private suspend fun person(id: String, details: Boolean = false): LivePerson {
        if (!details) people[id]?.let { return it }
        val person = try {
            if (details) repository.liveEntrancePerson(id) else repository.livePeople(listOf(id))[id]
        } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        val resolved = person ?: people[id] ?: LivePerson(id)
        if (people.size >= 80) people.remove(people.keys.first())
        people[id] = resolved
        return resolved
    }

    private fun observe(id: String, owner: String) {
        roomJob?.cancel()
        roomJob = scope.launch {
            val me = person(owner, details = true)
            entrance = LiveEntrance(owner, System.currentTimeMillis(), me.displayName, me.avatarUrl, me.isAdmin, me.welcomeType, me.welcomeVideoUrl)
            val host = mutable.value.active?.live?.hostId
            val profileLookups = mutableSetOf<String>()
            var pendingEffects = 0
            if (host != null) launch {
                val p = person(host)
                if (current(id)) mutable.update { it.copy(active = it.active?.copy(live = it.active.live?.copy(host = Profile(p.id, displayName = p.displayName, avatarUrl = p.avatarUrl, isAdmin = p.isAdmin)))) }
                if (host != owner) {
                    val following = repository.isFollowing(owner, host)
                    if (current(id)) mutable.update { it.copy(following = following) }
                }
            }
            val joined = System.currentTimeMillis()
            val updates = repository.observeLive(id, entrance!!).retryWhen { cause, attempt ->
                if (cause is CancellationException || !current(id)) false else {
                    mutable.update { it.copy(chatError = "Reconectando o chat…") }
                    delay(minOf(15_000L, 1_000L shl attempt.toInt().coerceAtMost(4)))
                    true
                }
            }
            merge(updates, giftEcho).collect { update ->
                if (!current(id)) return@collect
                when (update) {
                    is LiveUpdate.Subscribed -> {
                        launch {
                            val since = java.time.Instant.ofEpochMilli(maxOf(joined, System.currentTimeMillis() - 15_000))
                            try {
                                repository.recentLiveGifts(id, since.toString()).forEach {
                                    if (current(id)) giftEcho.emit(LiveUpdate.Gift(it))
                                }
                            } catch (e: CancellationException) { throw e }
                            catch (_: Exception) { /* Keep the live subscription running. */ }
                        }
                        mutable.update { it.copy(chatError = null) }
                        refreshActive()
                    }
                    LiveUpdate.Removed -> if (current(id)) mutable.update { state ->
                        state.copy(ended = true, rooms = state.rooms.filterNot { it.id == id })
                    }
                    is LiveUpdate.Room -> applyRoom(id, update.room)
                    is LiveUpdate.Chat -> {
                        val row = update.row
                        if (row.liveId == id) {
                            addChat(id, LiveChatEvent(row.id, row.userId, row.message, people[row.userId]))
                            if (people[row.userId] == null && profileLookups.size < 6 && profileLookups.add(row.userId)) launch {
                                try {
                                    val p = person(row.userId)
                                    if (current(id)) mutable.update { state -> state.copy(chat = state.chat.map { if (it.userId == p.id) it.copy(person = p) else it }) }
                                } finally { profileLookups.remove(row.userId) }
                            }
                        }
                    }
                    is LiveUpdate.Gift -> {
                        val row = update.row
                        if (row.liveId != id || !giftIds.add(row.id)) return@collect
                        if (giftIds.size > 120) giftIds.remove(giftIds.first())
                        val gift = mutable.value.gifts.firstOrNull { it.id == row.giftId }
                        val text = "enviou ${gift?.name ?: "um presente"} ×${row.quantity}"
                        addChat(id, LiveChatEvent("gift-${row.id}", row.senderId, text, people[row.senderId], LiveEventKind.GIFT))
                        if (pendingEffects < 24) {
                            pendingEffects++
                            launch {
                                try {
                                    val sender = person(row.senderId)
                                    addChat(id, LiveChatEvent("gift-${row.id}", row.senderId, text, sender, LiveEventKind.GIFT))
                                    val resolvedGift = gift ?: try {
                                        val fresh = repository.listLiveGifts()
                                        if (current(id)) mutable.update { it.copy(gifts = fresh) }
                                        fresh.firstOrNull { it.id == row.giftId }
                                    } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
                                    if (gift == null && resolvedGift != null) addChat(id, LiveChatEvent("gift-${row.id}", row.senderId, "enviou ${resolvedGift.name} ×${row.quantity}", sender, LiveEventKind.GIFT))
                                    val rawVideo = resolvedGift?.videoUrl
                                    // Versioned public package URLs must not be signed as one isolated object.
                                    val video = if (rawVideo?.substringBefore('?')?.endsWith("/config.json") == true) rawVideo else repository.resolveLiveMedia(rawVideo)
                                    val image = repository.resolveLiveMedia(resolvedGift?.imageUrl)
                                    if (current(id)) mutable.update { it.copy(effects = enqueueLiveGift(it.effects, LiveEffect(row.id, "${sender.displayName ?: "Alguém"} $text", image, video, resolvedGift?.emoji ?: "🎁", giftId = row.giftId, senderId = row.senderId, senderName = sender.displayName, senderAvatar = sender.avatarUrl, giftName = resolvedGift?.name, quantity = row.quantity, priceCoins = resolvedGift?.costPoints ?: 0))) }
                                } catch (e: CancellationException) { throw e } catch (_: Exception) {
                                    if (current(id)) mutable.update { it.copy(effects = enqueueLiveGift(it.effects, LiveEffect(row.id, text, emoji = gift?.emoji ?: "🎁", giftId = row.giftId, senderId = row.senderId, giftName = gift?.name, quantity = row.quantity, priceCoins = gift?.costPoints ?: 0))) }
                                } finally { pendingEffects-- }
                            }
                        }
                    }
                    is LiveUpdate.Entrance -> {
                        val row = update.row
                        val key = "${row.userId}-${update.follow}"
                        val now = System.currentTimeMillis()
                        if (now - (entrances[key] ?: 0) < 10_000) return@collect
                        entrances[key] = now
                        if (entrances.size > 80) entrances.remove(entrances.keys.first())
                        val eventId = "$key-$now"
                        val eventText = if (update.follow) "começou a seguir" else "entrou"
                        val kind = if (update.follow) LiveEventKind.FOLLOW else LiveEventKind.JOIN
                        addChat(id, LiveChatEvent(eventId, row.userId, eventText, people[row.userId], kind))
                        if (pendingEffects < 6) {
                            pendingEffects++
                            launch {
                                try {
                                    // Resolve saved preferences; broadcast cannot grant admin status or supply media.
                                    val p = person(row.userId, details = !update.follow)
                                    if (current(id)) {
                                        addChat(id, LiveChatEvent(eventId, row.userId, eventText, p, kind))
                                        if (p.id != host) mutable.update {
                                            it.copy(
                                                recentViewers = (listOf(p) + it.recentViewers.filterNot { old -> old.id == p.id }).take(12),
                                                entranceNotices = if (p.id != owner) (it.entranceNotices + LiveEntranceNotice(eventId, p, update.follow)).take(4) else it.entranceNotices,
                                            )
                                        }
                                        if (!update.follow && p.id != host && p.welcomeType != "off" && (p.isAdmin || (p.welcomeType == "video" && !p.welcomeVideoUrl.isNullOrBlank()))) {
                                            mutable.update { it.copy(effects = (it.effects + LiveEffect("welcome-$eventId", "${p.displayName ?: "Visitante"} entrou ✨", imageUrl = p.avatarUrl, videoUrl = p.welcomeVideoUrl?.takeIf { _ -> p.welcomeType == "video" }, welcome = true)).take(9)) }
                                        }
                                    }
                                } finally { pendingEffects-- }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun applyRoom(id: String, room: LiveRoom) {
        if (current(id)) mutable.update { it.copy(active = it.active?.copy(live = room.copy(host = it.active.live?.host)), ended = !room.isLive) }
    }

    private suspend fun event(row: LiveChatRow) = LiveChatEvent(row.id, row.userId, row.message, person(row.userId))
    private fun addChat(id: String, item: LiveChatEvent, generation: Long = roomGeneration) { if (current(id, generation)) mutable.update { it.copy(chat = mergeLiveChat(it.chat, listOf(item))) } }

    fun refreshActive() {
        val id = mutable.value.active?.live?.id ?: return
        if (refreshJob?.isActive == true) return
        refreshJob = scope.launch {
            try {
                repository.liveRoom(id)?.let { applyRoom(id, it) }
                val rows = repository.liveChatHistory(id)
                val profiles = repository.livePeople(rows.map { it.userId })
                if (current(id)) {
                    people.putAll(profiles)
                    val history = rows.map { LiveChatEvent(it.id, it.userId, it.message, profiles[it.userId]) }
                    mutable.update { it.copy(chat = mergeLiveChat(history, it.chat), chatError = null) }
                }
            } catch (e: CancellationException) { throw e } catch (_: Exception) {
                if (current(id)) mutable.update { it.copy(chatError = "Não foi possível atualizar o chat.") }
            }
        }
    }

    fun sendChat(text: String, retryId: String? = null): Boolean {
        val id = mutable.value.active?.live?.id ?: return false
        val owner = userId() ?: return false
        if (mutable.value.ended || !allow("comentar na live")) return false
        val content = text.trim().take(300)
        if (content.isEmpty() || mutable.value.chat.count { it.pending } >= 3) return false
        if (retryId != null && mutable.value.chat.none {
            it.id == retryId && it.userId == owner && it.failed && !it.pending && it.text == content
        }) return false
        if (chatLimitRoom != id) {
            chatLimitRoom = id
            chatSendTimes.clear()
            previousChatText = ""
            previousChatTime = null
        }
        val now = chatNowMillis()
        while (chatSendTimes.firstOrNull()?.let { now - it >= 10_000 } == true) chatSendTimes.removeFirst()
        val canonical = java.text.Normalizer.normalize(content, java.text.Normalizer.Form.NFKC)
            .lowercase(java.util.Locale.ROOT).replace(Regex("\\s+"), " ")
        val tooFast = chatSendTimes.size >= 5 || chatSendTimes.lastOrNull()?.let { now - it < 1_000 } == true
        val duplicate = retryId == null && canonical == previousChatText &&
            previousChatTime?.let { now - it < 15_000 } == true
        if (tooFast || duplicate) {
            mutable.update { it.copy(error = if (duplicate) "Evite repetir a mesma mensagem." else "Aguarde alguns segundos para comentar novamente.") }
            return false
        }
        chatSendTimes.addLast(now)
        previousChatText = canonical
        previousChatTime = now
        val row = LiveChatRow(retryId ?: UUID.randomUUID().toString(), id, owner, content)
        val generation = roomGeneration
        mutable.update { it.copy(error = null) }
        addChat(id, LiveChatEvent(row.id, owner, content, people[owner], pending = true))
        scope.launch {
            try { val saved = repository.sendLiveChat(row); if (current(id, generation)) addChat(id, event(saved), generation)
            } catch (e: CancellationException) { throw e }
            catch (e: com.afilishop.app.data.LiveChatRejected) {
                if (current(id, generation)) mutable.update { state ->
                    val retryable = e.reason == "live_chat_slow_down"
                    state.copy(error = e.message, chat = if (retryable)
                        state.chat.map { if (it.id == row.id && it.pending) it.copy(pending = false, failed = true) else it }
                    else state.chat.filterNot { it.id == row.id && it.pending })
                }
            } catch (_: Exception) {
                if (current(id, generation)) mutable.update { state -> state.copy(chat = state.chat.map { if (it.id == row.id && it.pending) it.copy(pending = false, failed = true) else it }) }
            }
        }
        return true
    }

    fun like() {
        val id = mutable.value.active?.live?.id ?: return
        if (mutable.value.ended || mutable.value.active?.live?.hostId == userId()) return
        mutable.update { it.copy(pendingLikes = (it.pendingLikes + 1).coerceAtMost(50)) }
        if (likeJob?.isActive == true) return
        likeJob = scope.launch {
            while (current(id) && mutable.value.pendingLikes > 0) {
                delay(900)
                flushLikes(id)
            }
        }
    }

    private suspend fun flushLikes(id: String) {
        val delta = mutable.value.pendingLikes
        if (delta == 0) return
        mutable.update { it.copy(pendingLikes = 0) }
        try {
            val total = repository.likeLive(id, delta)
            if (current(id)) mutable.update { it.copy(active = it.active?.copy(live = it.active.live?.copy(totalLikes = maxOf(total, it.active.live.totalLikes)))) }
        } catch (e: CancellationException) { throw e } catch (_: Exception) {
            if (current(id)) mutable.update { it.copy(error = "Não foi possível salvar as curtidas. Tente novamente.") }
        }
    }

    fun prepareGifts() {
        refreshGiftBalance()
        val id = mutable.value.active?.live?.id ?: return
        if (giftImagesJob?.isActive == true) return
        val generation = roomGeneration
        giftImagesJob = scope.launch {
            try {
                val fresh = repository.listLiveGifts()
                if (!current(id, generation)) return@launch
                mutable.update { state ->
                    val unchanged = fresh.filter { item -> state.gifts.any { it.id == item.id && it.imageUrl == item.imageUrl } }.map { it.id }.toSet()
                    state.copy(gifts = fresh, giftImages = state.giftImages.filterKeys { it in unchanged })
                }
            } catch (e: CancellationException) { throw e } catch (_: Exception) { /* Preserve last catalog. */ }
            if (!current(id, generation)) return@launch
            val gifts = mutable.value.gifts.filter { it.imageUrl != null && it.id !in mutable.value.giftImages }
            // Four at a time avoids a request burst when opening a large catalog.
            gifts.chunked(4).forEach { batch ->
                coroutineScope {
                    batch.map { gift -> async {
                        try {
                            repository.resolveLiveMedia(gift.imageUrl)?.let { image ->
                                if (current(id, generation)) mutable.update { it.copy(giftImages = it.giftImages + (gift.id to image)) }
                            }
                        } catch (e: CancellationException) { throw e } catch (_: Exception) { /* Emoji remains visible. */ }
                    } }.awaitAll()
                }
            }
        }
    }

    fun refreshGiftBalance(force: Boolean = false) {
        val id = mutable.value.active?.live?.id ?: return
        val owner = userId() ?: return
        if (!force && (balanceJob?.isActive == true || (balanceLoadedAt > 0 && System.currentTimeMillis() - balanceLoadedAt < 15_000))) return
        val revision = ++balanceRevision
        balanceJob?.cancel()
        val generation = roomGeneration
        mutable.update { it.copy(balanceLoading = true, balanceError = false) }
        balanceJob = scope.launch {
            try {
                val balance = repository.liveGiftBalance(owner)
                if (current(id, generation) && revision == balanceRevision) {
                    balanceLoadedAt = System.currentTimeMillis()
                    mutable.update { it.copy(giftBalance = balance, balanceError = balance == null) }
                }
            } catch (e: CancellationException) { throw e } catch (_: Exception) {
                if (current(id, generation) && revision == balanceRevision) mutable.update { it.copy(balanceError = true) }
            } finally { if (current(id, generation) && revision == balanceRevision) mutable.update { it.copy(balanceLoading = false) } }
        }
    }

    @Synchronized
    fun sendGift(gift: LiveGift, quantity: Int = 1) {
        val snapshot = mutable.value
        val id = snapshot.active?.live?.id ?: return
        if (snapshot.sendingGift || snapshot.ended || snapshot.active.live?.hostId == userId() || !allow("enviar presentes em lives")) return
        val available = snapshot.gifts.firstOrNull { it.id == gift.id && it.isActive } ?: return
        if (quantity !in 1..99 || available.costPoints < 0) return
        val sender = userId() ?: return
        val key = "$sender:$id:${available.id}:$quantity:${available.costPoints}"
        if (lastGift?.let { it.first == key && nowMillis() - it.second in 0L..450L } == true) return
        val cost = available.totalCost(quantity)
        if (!snapshot.balanceError && snapshot.giftBalance != null && cost > snapshot.giftBalance) {
            mutable.update { it.copy(error = "Saldo insuficiente para esse presente.") }
            return
        }
        val generation = roomGeneration
        val requestId = pendingGiftKeys.getOrPut(key) { UUID.randomUUID().toString() }
        if (pendingGiftKeys.size > 64) pendingGiftKeys.remove(pendingGiftKeys.keys.first())
        mutable.update { it.copy(sendingGift = true, error = null) }
        scope.launch {
            try {
                val eventId = repository.sendLiveGiftOnce(id, available.id, quantity, requestId, available.costPoints).getOrThrow()
                if (current(id, generation)) {
                    pendingGiftKeys.remove(key)
                    lastGift = key to nowMillis()
                    if (eventId != null) giftEcho.tryEmit(LiveUpdate.Gift(LiveGiftSend(eventId, id, sender, available.id, quantity)))
                    mutable.update { it.copy(giftReceipt = LiveGiftReceipt(requestId, available.name, quantity)) }
                    if (cost > 0) refreshGiftBalance(force = true)
                }
            } catch (e: CancellationException) { throw e } catch (e: Exception) { if (current(id, generation)) mutable.update { it.copy(error = if (e is IllegalStateException) e.message ?: liveActionError("gift_unconfirmed") else liveActionError("gift_unconfirmed")) }
            } finally { if (current(id, generation)) mutable.update { it.copy(sendingGift = false) } }
        }
    }

    fun follow() {
        val snapshot = mutable.value
        val id = snapshot.active?.live?.id ?: return
        val host = snapshot.active.live?.hostId ?: return
        val owner = userId() ?: return
        if (snapshot.following || snapshot.followingBusy || host == owner || !allow("seguir este criador")) return
        val generation = roomGeneration
        mutable.update { it.copy(followingBusy = true) }
        scope.launch {
            try {
                val following = repository.setFollow(owner, host, true)
                if (current(id, generation)) {
                    mutable.update { it.copy(following = following) }
                    if (following) entrance?.let { runCatching { repository.broadcastLiveFollow(id, it.copy(ts = System.currentTimeMillis())) } }
                }
            } catch (e: CancellationException) { throw e } catch (_: Exception) { if (current(id, generation)) mutable.update { it.copy(error = "Não foi possível seguir este criador.") }
            } finally { if (current(id, generation)) mutable.update { it.copy(followingBusy = false) } }
        }
    }

    fun effectFinished(id: String) { mutable.update { it.copy(effects = it.effects.filterNot { effect -> effect.id == id }) } }
    fun entranceFinished(id: String) { mutable.update { it.copy(entranceNotices = it.entranceNotices.filterNot { notice -> notice.id == id }) } }
    fun clearGiftReceipt() { mutable.update { it.copy(giftReceipt = null) } }

    fun leave() {
        if (mutable.value.busy || mutable.value.active == null) return
        mutable.update { it.copy(busy = true) }
        scope.launch { close() }
    }

    fun leaveWhenHidden() {
        scope.launch {
            entryJob?.join()
            if (mutable.value.active != null && !mutable.value.busy) close()
        }
    }

    suspend fun close(): Boolean = closeMutex.withLock {
        entryJob?.join()
        val snapshot = mutable.value
        val room = snapshot.active?.live ?: return@withLock true
        mutable.update { it.copy(busy = true, error = null) }
        try {
            likeJob?.cancelAndJoin()
            flushLikes(room.id)
            (if (room.hostId == account) repository.endLive(room.id) else repository.leaveLive(room.id)).getOrThrow()
            roomJob?.cancelAndJoin()
            refreshJob?.cancelAndJoin()
            balanceJob?.cancelAndJoin(); giftImagesJob?.cancelAndJoin()
            roomGeneration++
            balanceLoadedAt = 0
            giftIds.clear(); people.clear(); entrances.clear()
            mutable.update { it.copy(active = null, chat = emptyList(), effects = emptyList(), recentViewers = emptyList(), entranceNotices = emptyList(), ended = false, pendingLikes = 0, sendingGift = false, followingBusy = false, giftReceipt = null, giftImages = emptyMap(), giftBalance = null, balanceLoading = false, balanceError = false) }
            loadedAt = 0
            load(force = true)
            true
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            mutable.update { it.copy(error = e.message ?: "Não foi possível sair. Tente novamente.") }
            false
        } finally { mutable.update { it.copy(busy = false) } }
    }

    fun reset() {
        roomGeneration++
        roomsRequest++
        roomsJob?.cancel(); roomsLoadedAt = null
        roomJob?.cancel(); loadJob?.cancel(); likeJob?.cancel(); refreshJob?.cancel(); entryJob?.cancel()
        balanceJob?.cancel(); giftImagesJob?.cancel(); balanceLoadedAt = 0
        people.clear(); giftIds.clear(); entrances.clear(); entrance = null; loadedAt = 0; account = null
        chatLimitRoom = null; chatSendTimes.clear(); previousChatText = ""; previousChatTime = null
        mutable.value = NativeLiveState()
    }
}
