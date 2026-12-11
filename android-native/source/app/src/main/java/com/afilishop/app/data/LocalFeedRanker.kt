package com.afilishop.app.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt

@Serializable
enum class FeedMode { DESCOBRINDO, COMPARAR, COMPRAR, REJEITANDO }
@Serializable
enum class FeedLane { EXPLOIT, VIZINHO, EXPLORAR, RECUPERAR }
@Serializable
enum class FeedAction(val signal: Double) {
    PURCHASE(3.0), AFFILIATE_CLICK(3.0), CART(2.2), PRODUCT_OPEN(1.4),
    SAVE(1.2), SHARE(1.2), LIKE(1.0), WATCH_80(0.8), REPLAY(0.6),
    EARLY_EXIT(-0.3), QUICK_SKIP(-1.0), PASSIVE_END(0.2),
    // Reversals remove preference; profile/comment/search are not buying evidence.
    UNLIKE(-0.3), UNSAVE(-0.3), NOT_INTERESTED(-1.0), WATCH_END(0.0),
}

/** Observable metadata only. Missing brand/commission/completions stay missing. */
@Serializable
data class FeedCandidate(
    val id: String,
    val category: String,
    val categoryLabel: String = category,
    val tags: List<String> = emptyList(),
    val brand: String? = null,
    val price: Double? = null,
    val durationMs: Long = 0,
    val views: Int = 0,
    val completions: Double? = null,
    val commission: Double = 0.0,
    val productId: String? = null,
    val creatorId: String? = null,
    val viralScore: Double = 0.0,
    val viralStage: Int = 0,
    val viralUntilMs: Long = 0L,
)
@Serializable
data class FeedEvent(
    val video: FeedCandidate,
    val action: FeedAction,
    val atMs: Long,
    val position: Int,
    val watchedMs: Long,
    val gestureMs: Long,
    val lane: FeedLane,
    val completed: Boolean = false,
)
@Serializable
data class FeedAffinity(val value: Double, val updatedDay: Long)
@Serializable
data class FeedQuality(val views: Int = 0, val correctedCompletions: Double = 0.0)
@Serializable
data class FeedMemory(
    val affinities: MutableMap<String, FeedAffinity> = mutableMapOf(),
    val quality: MutableMap<String, FeedQuality> = mutableMapOf(),
    val categoryQuality: MutableMap<String, FeedQuality> = mutableMapOf(),
    val positivePrices: MutableList<Double> = mutableListOf(),
    val transitions: MutableMap<String, Int> = mutableMapOf(),
    val recentIds: MutableList<String> = mutableListOf(),
    val events: MutableList<FeedEvent> = mutableListOf(),
    val interests: MutableList<String> = mutableListOf(),
    var exposures: Int = 0,
    var lastPositiveCategory: String? = null,
    // Local-only playback history, independent of public view/engagement writes.
    val lastPlaybackAt: MutableMap<String, Long> = mutableMapOf(),
)

interface FeedMemoryStorage {
    fun read(): String?
    fun write(value: String)
}

/** The entire decision path is pure Kotlin and injected local storage/clock. No client or network. */
class LocalFeedRanker(
    private val storage: FeedMemoryStorage,
    private val clock: () -> Long = System::currentTimeMillis,
    initialInterests: List<String> = emptyList(),
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    val memory: FeedMemory = storage.read()?.let {
        runCatching { json.decodeFromString<FeedMemory>(it) }.getOrNull()
    } ?: FeedMemory(interests = initialInterests.distinct().take(3).toMutableList())
    private val sessionEvents = mutableListOf<FeedEvent>()
    private val sessionShown = mutableListOf<FeedCandidate>()
    private val completedTags = mutableMapOf<String, MutableSet<String>>()
    private val metrics = mutableMapOf<String, Pair<Long, Long>>()
    private val enteredAt = mutableMapOf<String, Long>()
    private val delivery = mutableMapOf<String, FeedDecision>()
    private var lastActiveId: String? = null
    private var quickSkips = mutableListOf<String>()
    private var rejectionCategories = emptySet<String>()
    private var recoverySlots = 0
    private var recoveryTags = memory.events.lastOrNull { it.action.signal >= 0.8 }?.video?.tags.orEmpty().toSet()
    private var recoveryBrand: String? = memory.events.lastOrNull { it.action.signal >= 0.8 }?.video?.brand
    private var lastActivityMs = clock()
    private var sessionMode = FeedMode.DESCOBRINDO
    private var modeStartAt = 0

    @Synchronized
    fun seedAffinities(values: Map<String, Double>) {
        if (memory.affinities.isNotEmpty()) return
        val day = clock() / DAY_MS
        values.forEach { (key, value) -> memory.affinities[key] = FeedAffinity(value.coerceIn(0.0, 1.0), day) }
        memory.exposures = memory.exposures.coerceAtLeast(10)
        save()
    }

    @Synchronized
    fun affinity(key: String, atMs: Long = clock()): Double {
        val stored = memory.affinities[key] ?: return when {
            key.startsWith("category:") && key.removePrefix("category:") in memory.interests -> 0.7
            key.startsWith("category:") && memory.interests.isEmpty() -> 0.2
            else -> 0.15
        }
        val days = (atMs / DAY_MS - stored.updatedDay).coerceAtLeast(0)
        return if (days == 0L) stored.value else (stored.value * 0.97.pow(days.toDouble())).coerceAtLeast(0.05)
    }

    @Synchronized
    fun rememberPlayback(videoId: String) {
        if (videoId.isBlank()) return
        val now = clock()
        memory.lastPlaybackAt[videoId] = now
        val cutoff = now - 30 * DAY_MS
        memory.lastPlaybackAt.entries.removeAll { it.value < cutoff }
        if (memory.lastPlaybackAt.size > 2000) {
            memory.lastPlaybackAt.entries.sortedBy { it.value }
                .take(memory.lastPlaybackAt.size - 2000).map { it.key }
                .forEach { memory.lastPlaybackAt.remove(it) }
        }
        save()
    }

    /** Includes the previous persisted 30-id history during upgrade. */
    @Synchronized
    fun playbackRecency(): Map<String, Long> {
        val now = clock()
        val result = memory.lastPlaybackAt.filterValues { it >= now - 30 * DAY_MS }.toMutableMap()
        memory.recentIds.forEachIndexed { index, id ->
            if (id !in result) result[id] = now - (memory.recentIds.size - index) * 1000L
        }
        return result
    }

    @Synchronized
    fun expose(video: FeedCandidate) {
        expireSession()
        if (lastActiveId == video.id) return
        lastActiveId = video.id
        enteredAt[video.id] = clock()
        metrics[video.id] = 0L to video.durationMs
        sessionShown += video
        memory.exposures++
        memory.recentIds += video.id
        while (memory.recentIds.size > 30) memory.recentIds.removeAt(0)
        if (recoverySlots > 0 && video.category !in rejectionCategories) {
            recoverySlots--
            if (recoverySlots == 0) rejectionCategories = emptySet()
        }
        refreshModeCycle()
        lastActivityMs = clock()
        save()
    }

    @Synchronized
    fun playback(video: FeedCandidate, watchedMs: Long, durationMs: Long) {
        expose(video)
        metrics[video.id] = watchedMs.coerceAtLeast(0) to durationMs.coerceAtLeast(0)
        lastActivityMs = clock()
    }

    @Synchronized
    fun record(video: FeedCandidate, action: FeedAction, completed: Boolean = false,
               watchedMs: Long? = null, durationMs: Long? = null, qualityObservation: Boolean = true) {
        expireSession()
        // A final watch callback may arrive after the next page was exposed.
        if (video.id !in enteredAt) expose(video)
        val playback = metrics[video.id]
        val duration = durationMs ?: playback?.second ?: video.durationMs
        val eventVideo = video.copy(durationMs = duration)
        val event = FeedEvent(eventVideo, action, clock(),
            (sessionShown.indexOfLast { it.id == video.id } + 1).coerceAtLeast(1),
            watchedMs ?: playback?.first ?: 0,
            (clock() - (enteredAt[video.id] ?: clock())).coerceAtLeast(0),
            delivery[video.id]?.lane ?: FeedLane.EXPLORAR, completed)
        sessionEvents += event
        memory.events += event
        while (memory.events.size > 512) memory.events.removeAt(0)
        val signal = action.signal
        val band = acceptedPriceBand()
        val priceRejection = action == FeedAction.QUICK_SKIP && band != null &&
            video.price != null && video.price > band.endInclusive
        val protectedCategory = action == FeedAction.QUICK_SKIP &&
            completedTags[video.category].orEmpty().any { it !in video.tags }
        if (signal != 0.0) {
            update("category:${video.category}", if (priceRejection) 0.0 else signal * if (protectedCategory) 0.25 else 1.0)
            video.tags.distinct().forEach { update("tag:$it", signal) }
            video.brand?.let { update("brand:$it", signal) }
            video.price?.let { update("price:${priceBucket(it)}", signal) }
        }
        if (completed) completedTags.getOrPut(video.category) { mutableSetOf() }.addAll(video.tags)
        if (signal > 0.0) {
            video.price?.takeIf { it > 0 && it.isFinite() }?.let {
                memory.positivePrices += it
                while (memory.positivePrices.size > 128) memory.positivePrices.removeAt(0)
            }
            memory.lastPositiveCategory?.takeIf { it != video.category }?.let { previous ->
                val key = transitionKey(previous, video.category)
                memory.transitions[key] = (memory.transitions[key] ?: 0) + 1
            }
            memory.lastPositiveCategory = video.category
            if (signal >= 0.8) { recoveryTags = video.tags.toSet(); recoveryBrand = video.brand }
        }
        if (action == FeedAction.QUICK_SKIP || action == FeedAction.NOT_INTERESTED) {
            quickSkips += video.category
            if (quickSkips.size >= 3) {
                rejectionCategories = quickSkips.takeLast(3).toSet()
                recoverySlots = 3
                quickSkips.clear()
            }
        } else quickSkips.clear()
        // One quality observation per watch end, never per like/open/replay.
        if (qualityObservation && action in WATCH_ACTIONS) {
            val positionWeight = positionWeight(event.position)
            val positiveCompletion = if (completed) 1.0 / positionWeight else 0.0
            addQuality(memory.quality, video.id, positiveCompletion)
            addQuality(memory.categoryQuality, video.category, positiveCompletion)
        }
        refreshModeCycle()
        lastActivityMs = clock()
        save()
    }

    @Synchronized
    fun recordWatch(video: FeedCandidate, rate: Double, completed: Boolean, quickSkip: Boolean,
                    watchedMs: Long, durationMs: Long) {
        val acted = sessionEvents.any { it.video.id == video.id && it.atMs >= (enteredAt[video.id] ?: 0) &&
            it.action in INTENT_ACTIONS }
        val action = when {
            quickSkip && watchedMs < 1_500 -> FeedAction.QUICK_SKIP
            completed && !acted -> FeedAction.PASSIVE_END
            rate >= 0.8 -> FeedAction.WATCH_80
            watchedMs >= 1_500 && rate < 0.5 -> FeedAction.EARLY_EXIT
            else -> FeedAction.WATCH_END
        }
        if (action == FeedAction.PASSIVE_END) {
            record(video, FeedAction.WATCH_80, completed, watchedMs, durationMs)
            record(video, FeedAction.PASSIVE_END, completed, watchedMs, durationMs, qualityObservation = false)
        } else record(video, action, completed, watchedMs, durationMs)

    }

    @Synchronized
    fun mode(): FeedMode {
        if (recoverySlots > 0) return FeedMode.REJEITANDO
        val opens = sessionEvents.filter { it.action == FeedAction.PRODUCT_OPEN }
        val purchasedCategories = sessionEvents.filter { it.action == FeedAction.PURCHASE }.map { it.video.category }.toSet()
        // Specific comparison rule wins over the broad "opened in last four" rule.
        val comparing = opens.groupBy { it.video.category }.entries.lastOrNull { (category, events) ->
            category !in purchasedCategories && events.mapNotNull { it.video.price }.distinct().size >= 2
        }
        if (comparing != null) return FeedMode.COMPARAR
        if (sessionEvents.takeLast(4).any { it.action in setOf(FeedAction.PRODUCT_OPEN, FeedAction.CART) } ||
            opens.groupBy { it.video.category }.any { it.value.size >= 2 }) return FeedMode.COMPRAR
        return FeedMode.DESCOBRINDO
    }

    @Synchronized
    fun acceptedPriceBand(): ClosedFloatingPointRange<Double>? {
        val prices = memory.positivePrices.sorted()
        if (prices.isEmpty()) return null
        fun quantile(q: Double): Double {
            val index = (prices.size - 1) * q
            val low = index.toInt(); val high = (low + 1).coerceAtMost(prices.lastIndex)
            return prices[low] + (prices[high] - prices[low]) * (index - low)
        }
        return quantile(0.25)..quantile(0.75)
    }

    @Synchronized
    fun plan(
        catalog: List<FeedCandidate>,
        limit: Int = 200,
        preceding: List<FeedCandidate> = emptyList(),
        allowExhaustedCatalog: Boolean = false,
    ): List<FeedDecision> {
        expireSession()
        val now = clock()
        val mode = mode()
        val blocked = memory.recentIds.toSet()
        val uniqueCatalog = catalog.distinctBy { it.id }
        val unseen = uniqueCatalog.filter { it.id !in blocked }
        // A new feed entry must distinguish an empty catalog from an exhausted
        // recommendation pool. Pagination and future-page reranking stay strict.
        val entryFallbackAllowed = allowExhaustedCatalog && preceding.isEmpty()
        val replayingExhaustedCatalog = entryFallbackAllowed && unseen.isEmpty()
        val pool = if (replayingExhaustedCatalog) {
            // Prefer an alternative to the most recently watched video when
            // possible, without clearing the persisted preference/cooldown data.
            uniqueCatalog.filterNot { it.id == memory.recentIds.lastOrNull() }
                .ifEmpty { uniqueCatalog }.take(200).toMutableList()
        } else {
            unseen.take(200).toMutableList()
        }
        val result = mutableListOf<FeedDecision>()
        val chosen = (sessionShown + preceding).takeLast(2).toMutableList()
        val totalViews = catalog.sumOf { it.views.coerceAtLeast(0).toLong() } + memory.quality.values.sumOf { it.views.toLong() }
        // A bounded, ephemeral adjustment from distinct recent videos. The
        // persisted affinity and shopping-intent rules remain unchanged.
        val recentInterest = if (mode == FeedMode.DESCOBRINDO) recentInterestAdjustments(now) else emptyMap()
        val preferred = pool.maxWithOrNull(compareBy<FeedCandidate> {
            rankingAffinity("category:${it.category}", now, recentInterest)
        }.thenByDescending { it.category })?.category
        val focusOpen = sessionEvents.lastOrNull { it.action in setOf(FeedAction.PRODUCT_OPEN, FeedAction.CART) }?.video
        val focus = if (mode in setOf(FeedMode.COMPARAR, FeedMode.COMPRAR)) focusOpen?.category else preferred
        val from = memory.lastPositiveCategory
        val neighbor = pool.map { it.category }.distinct().filter { it != from }
            .maxWithOrNull(compareBy<String> { memory.transitions[transitionKey(from.orEmpty(), it)] ?: 0 }.thenBy { affinity("category:$it", now) }.thenByDescending { it })
        val band = acceptedPriceBand()
        val startingExposure = memory.exposures + preceding.size
        val initialExplorationCoefficient = explorationCoefficient(startingExposure)
        val baseScores = pool.associate { it.id to score(it, mode, emptyList(), totalViews, band, now, startingExposure, recentInterest) }
        while (pool.isNotEmpty() && result.size < limit.coerceIn(0, 200)) {
            val offset = sessionShown.size - modeStartAt + preceding.size + result.size
            val exposureIndex = startingExposure + result.size
            val coldInterests = exposureIndex < 8 && memory.interests.isNotEmpty()
            val rejection = mode == FeedMode.REJEITANDO && result.size < recoverySlots
            var lane = if (rejection) {
                if (result.size % 2 == 0) FeedLane.EXPLORAR else FeedLane.VIZINHO
            } else slots(mode)[offset % slots(mode).size]
            if (coldInterests) {
                // Six interest slots and two other-category popular slots = 75/25,
                // nearest possible integer split to 70/30 over eight items.
                lane = if (offset % 8 in setOf(2, 5)) FeedLane.EXPLORAR else FeedLane.EXPLOIT
            }
            val previous = chosen.lastOrNull()
            val lastTwoCategory = chosen.takeLast(2).takeIf { it.size == 2 && it[0].category == it[1].category }?.first()?.category
            var eligible = pool.filter { (!rejection || it.category !in rejectionCategories) && it.category != lastTwoCategory }
            if (eligible.isEmpty()) {
                // Diversity/recovery are recommendation preferences, not access
                // restrictions. They cannot hide every available video on entry.
                if (entryFallbackAllowed && result.isEmpty()) eligible = pool
                else break
            }
            if (mode == FeedMode.COMPARAR && result.isEmpty() && focus != null) {
                val same = eligible.filter { it.category == focus }
                if (same.isNotEmpty()) eligible = same
                val alternative = eligible.filter { it.brand != null && it.brand != focusOpen?.brand }
                if (alternative.isNotEmpty()) eligible = alternative
            }
            val coefficientRatio = explorationCoefficient(exposureIndex) / initialExplorationCoefficient
            val scored = eligible.map { candidate ->
                val base = baseScores.getValue(candidate.id)
                // Metadata/affinity is computed once per candidate, not once per slot.
                base.copy(parts = base.parts.copy(exploration = base.parts.exploration * coefficientRatio))
            }
            val requested = when (lane) {
                FeedLane.EXPLOIT -> scored.filter { it.video.category == focus ||
                    (coldInterests && it.video.category in memory.interests) }
                FeedLane.VIZINHO -> scored.filter { it.video.category == neighbor }
                FeedLane.EXPLORAR -> if (coldInterests) {
                    scored.filter { it.video.category !in memory.interests }.sortedByDescending { it.video.views }.take(1)
                } else {
                    val views = scored.map { it.video.views + (memory.quality[it.video.id]?.views ?: 0) }.sorted()
                    val median = views[(views.size - 1) / 2]
                    scored.filter { it.video.views + (memory.quality[it.video.id]?.views ?: 0) <= median }
                }
                FeedLane.RECUPERAR -> scored.filter { it.video.tags.any(recoveryTags::contains) }
                    .let { recovering -> recovering.filter { it.video.brand != recoveryBrand }.ifEmpty { recovering } }
            }
            // Reserve at most one scheduled discovery slot in five for collective
            // momentum. Existing interest/price/rejection logic wins in other modes.
            val viralSlot = mode == FeedMode.DESCOBRINDO && !coldInterests &&
                exposureIndex >= 4 && exposureIndex % 5 == 4
            val viralQueue = if (viralSlot) scored.filter { row ->
                row.video.viralStage >= 2 && row.video.viralUntilMs > now &&
                    // Collective momentum never overrides recent repeated rejection.
                    (recentInterest["category:${row.video.category}"] ?: 0.0) >= -0.05 &&
                    row.video.tags.none { (recentInterest["tag:$it"] ?: 0.0) < -0.05 } &&
                    row.video.viralScore.isFinite() && row.video.viralScore >= .60 &&
                    row.video.category !in rejectionCategories &&
                    (row.video.creatorId == null || chosen.none { it.creatorId == row.video.creatorId }) &&
                    (affinity("category:${row.video.category}", now) >= .15 ||
                        row.video.tags.any { affinity("tag:$it", now) >= .25 })
            } else emptyList()
            var queue = viralQueue.ifEmpty { requested }
            val useViral = viralQueue.isNotEmpty()
            if (queue.isEmpty()) { lane = FeedLane.EXPLOIT; queue = scored.filter { it.video.category == focus }.ifEmpty { scored } }
            // Buying keeps alternatives in category/price until the exploration or diversity slot.
            if (mode == FeedMode.COMPRAR && lane != FeedLane.EXPLORAR && lane != FeedLane.VIZINHO) {
                queue.filter { it.video.category == focus }.takeIf { it.isNotEmpty() }?.let { queue = it }
            }
            if (mode == FeedMode.COMPRAR && lane in setOf(FeedLane.EXPLOIT, FeedLane.RECUPERAR)) {
                queue.filter { it.video.price != null && band != null && it.video.price in band }
                    .takeIf { it.isNotEmpty() }?.let { queue = it }
                queue.filter { it.video.brand != null && it.video.brand != focusOpen?.brand }
                    .takeIf { it.isNotEmpty() }?.let { queue = it }
            }
            val diverse = queue.filter { previous == null || it.video.category != previous.category ||
                it.video.brand == null || it.video.brand != previous.brand }
            if (diverse.isNotEmpty()) queue = diverse
            // Prefer another creator when alternatives exist in the same lane.
            // This is not a hard access restriction or a reason to skip a page.
            if (mode == FeedMode.DESCOBRINDO && !useViral && !coldInterests) {
                val lastCreators = chosen.takeLast(2).mapNotNull { it.creatorId }.toSet()
                val differentCreators = queue.filter { it.video.creatorId != null && it.video.creatorId !in lastCreators }
                if (differentCreators.isNotEmpty()) queue = differentCreators
            }
            if (useViral) {
                // Blend momentum with existing relevance, not raw popularity.
                val viral = queue.maxWithOrNull(compareBy<FeedScore> {
                    .55 * it.video.viralScore.coerceIn(0.0, 1.0) + .45 * it.parts.total.coerceIn(0.0, 1.0)
                }.thenByDescending { it.video.id }) ?: queue.first()
                result += FeedDecision(viral.video, mode, FeedLane.EXPLORAR, viral.parts,
                    "Em alta entre espectadores, com interesse compatível", "viral")
                chosen += viral.video
                pool.removeAll { it.id == viral.video.id }
                continue
            }
            val bestScore = queue.maxOf { it.parts.total }
            val near = queue.filter { bestScore - it.parts.total < 0.02 && bestScore - it.parts.total <= abs(bestScore) * 0.02 }
            // Commission is a tie-break only among equally relevant alternatives;
            // never crosses category/tag/brand affinity or price eligibility.
            val top = queue.sortedWith(compareByDescending<FeedScore> { it.parts.total }.thenBy { it.video.id }).first()
            val ties = near.filter { abs(it.parts.relevance - top.parts.relevance) < 0.000001 && it.parts.pricePenalty == top.parts.pricePenalty }
            val winner = ties.maxWithOrNull(compareBy<FeedScore> { it.video.commission }.thenBy { it.parts.total }.thenByDescending { it.video.id }) ?: top
            val explanation = if (replayingExhaustedCatalog) {
                "Um vídeo já visto, disponível para assistir novamente"
            } else {
                reason(winner, mode, band, focus)
            }
            val decision = FeedDecision(winner.video, mode, lane, winner.parts, explanation, winner.parts.winningTerm)
            result += decision; chosen += winner.video; pool.removeAll { it.id == winner.video.id }
        }
        result.forEach { delivery[it.video.id] = it }
        return result
    }

    @Synchronized
    fun decision(id: String): FeedDecision? = delivery[id]
    @Synchronized
    fun lastOpenedProduct(productId: String): FeedCandidate? = sessionEvents.lastOrNull {
        it.action == FeedAction.PRODUCT_OPEN && it.video.productId == productId
    }?.video

    /** Last 20 minutes, at most 80 signals, and at least two distinct videos per entity.
     *  A single looping video cannot generate a short-term trend. No extra persistence.
     */
    @Synchronized
    internal fun recentInterestAdjustments(now: Long = clock()): Map<String, Double> {
        val recent = sessionEvents.takeLast(80).filter {
            it.atMs <= now && now - it.atMs < 20 * 60_000L &&
                it.action.signal != 0.0 && it.action != FeedAction.PASSIVE_END
        }
        val byEntity = mutableMapOf<String, MutableMap<String, Double>>()
        for (event in recent) {
            val decay = 0.5.pow((now - event.atMs) / 300_000.0)
            val signal = event.action.signal.coerceIn(-1.0, 1.0) * decay
            val keys = listOf("category:${event.video.category}") +
                event.video.tags.distinct().take(64).map { "tag:$it" }
            for (key in keys) {
                val values = byEntity.getOrPut(key) { mutableMapOf() }
                // Latest meaningful event per distinct video; repeated taps or loops
                // never accumulate multiple votes for the same entity/video.
                values[event.video.id] = signal
            }
        }
        return byEntity.mapNotNull { (key, values) ->
            val positive = values.values.count { it >= 0.25 }
            val negative = values.values.count { it <= -0.25 }
            if (positive < 2 && negative < 2) null
            else key to (0.20 * values.values.average()).coerceIn(-0.20, 0.20)
        }.toMap()
    }

    private fun rankingAffinity(key: String, now: Long, recentInterest: Map<String, Double>): Double =
        (affinity(key, now) + (recentInterest[key] ?: 0.0)).coerceIn(0.0, 1.0)

    private fun score(video: FeedCandidate, mode: FeedMode, chosen: List<FeedCandidate>, totalViews: Long,
                      band: ClosedFloatingPointRange<Double>?, now: Long, exposureIndex: Int,
                      recentInterest: Map<String, Double>): FeedScore {
        val category = 0.34 * rankingAffinity("category:${video.category}", now, recentInterest)
        val tag = 0.22 * if (video.tags.isEmpty()) 0.0 else video.tags.map { rankingAffinity("tag:$it", now, recentInterest) }.average()
        val brand = 0.14 * (video.brand?.let { affinity("brand:$it", now) } ?: 0.0)
        val local = memory.quality[video.id]
        val priorStats = memory.categoryQuality[video.category]
        val prior = priorStats?.takeIf { it.views > 0 }?.let { (it.correctedCompletions / it.views).coerceIn(0.0, 1.0) } ?: 0.5
        // Server views without completion counts are not evidence of completion.
        val qualityViews = if (video.completions != null) video.views.coerceAtLeast(0) else 0
        val views = qualityViews + (local?.views ?: 0)
        val completions = (video.completions ?: 0.0) + (local?.correctedCompletions ?: 0.0)
        val quality = 0.18 * ((completions + 2 * prior) / (views + 2)).coerceIn(0.0, 1.0)
        val coefficient = explorationCoefficient(exposureIndex)
        var exploration = coefficient * sqrt(ln(totalViews + 1.0) / (video.views.coerceAtLeast(0) + (local?.views ?: 0) + 1.0))
        // UCB with zero views otherwise overwhelms every mature high-quality item.
        // A cold item inherits prior quality and a bounded novelty term. It still
        // enters scheduled exploration; it cannot outrank proven quality in exploit.
        if (video.views == 0 && (local?.views ?: 0) == 0) exploration = exploration.coerceAtMost(0.02)
        val fatigue = if (sessionShown.any { it.id == video.id }) 2.0 else 0.0
        val repetition = if (chosen.takeLast(2).size == 2 && chosen.takeLast(2).all { it.category == video.category }) 0.6 else 0.0
        val price = pricePenalty(video.price, mode, band)
        return FeedScore(video, FeedScoreParts(category, tag, brand, quality, exploration, fatigue, repetition, price))
    }

    private fun reason(score: FeedScore, mode: FeedMode, band: ClosedFloatingPointRange<Double>?, focus: String?): String {
        val video = score.video
        if (mode == FeedMode.COMPARAR && video.category == focus) return "Para comparar com o que você abriu"
        if (mode == FeedMode.COMPRAR && video.price != null && band != null && video.price in band) return "Na faixa de preço que você está vendo"
        return when (score.parts.winningTerm) {
            "category" -> "Porque você ficou em ${video.categoryLabel}"
            "tag" -> {
                val tag = video.tags.maxWithOrNull(compareBy<String> { affinity("tag:$it") }.thenByDescending { it })
                if (tag != null && (completedTags.values.any { tag in it } || memory.events.any { it.completed && tag in it.video.tags })) "Parecido com $tag que você viu até o fim"
                else "Parecido com ${tag ?: "assuntos"} com que você interagiu"
            }
            "brand" -> video.brand?.let { "Outra opção de $it" } ?: "Fora do seu habitual, para testar"
            "exploration" -> if (affinity("category:${video.category}") <= 0.3) "Fora do seu habitual, para testar" else "Uma opção ainda pouco vista para testar"
            else -> if (video.completions == null && memory.categoryQuality[video.category] == null)
                "Vídeo novo; usando a taxa inicial da categoria"
                else "Quem assiste essa categoria costuma ver até o fim"
        }
    }

    private fun explorationCoefficient(exposureIndex: Int) =
        if (memory.interests.isEmpty() && exposureIndex < 10) 0.55 else 0.35
    private fun refreshModeCycle() {
        val next = mode()
        if (next != sessionMode) { sessionMode = next; modeStartAt = sessionShown.size }
    }
    private fun update(key: String, signal: Double) {
        if (signal == 0.0) return
        memory.affinities[key] = FeedAffinity((0.85 * affinity(key) + 0.15 * signal.coerceIn(-1.0, 1.0)).coerceIn(0.0, 1.0), clock() / DAY_MS)
    }
    private fun addQuality(map: MutableMap<String, FeedQuality>, key: String, completion: Double) {
        val previous = map[key] ?: FeedQuality()
        map[key] = FeedQuality(previous.views + 1, previous.correctedCompletions + completion)
    }
    private fun save() {
        // Bound long-lived local history without touching the 30-id guarantee.
        if (memory.quality.size > 2000) memory.quality.keys.take(memory.quality.size - 2000).toList().forEach(memory.quality::remove)
        if (memory.affinities.size > 8000) memory.affinities.entries.sortedBy { it.value.updatedDay }.take(memory.affinities.size - 8000).forEach { memory.affinities.remove(it.key) }
        storage.write(json.encodeToString(memory))
    }
    private fun expireSession() {
        if (clock() - lastActivityMs > 30 * 60_000L) {
            sessionEvents.clear(); sessionShown.clear(); completedTags.clear(); enteredAt.clear(); metrics.clear()
            quickSkips.clear(); rejectionCategories = emptySet(); recoverySlots = 0; lastActiveId = null
            recoveryTags = memory.events.lastOrNull { it.action.signal >= 0.8 }?.video?.tags.orEmpty().toSet()
            recoveryBrand = memory.events.lastOrNull { it.action.signal >= 0.8 }?.video?.brand
            sessionMode = FeedMode.DESCOBRINDO; modeStartAt = 0
        }
        lastActivityMs = clock()
    }
    companion object {
        const val DAY_MS = 86_400_000L
        private val WATCH_ACTIONS = setOf(FeedAction.WATCH_80, FeedAction.PASSIVE_END, FeedAction.EARLY_EXIT, FeedAction.QUICK_SKIP, FeedAction.WATCH_END)
        private val INTENT_ACTIONS = setOf(FeedAction.PURCHASE, FeedAction.AFFILIATE_CLICK, FeedAction.CART, FeedAction.PRODUCT_OPEN, FeedAction.SAVE, FeedAction.SHARE, FeedAction.LIKE)
        fun positionWeight(position: Int) = when (position) { 1 -> 1.0; 2 -> 0.85; 3 -> 0.72; else -> 0.6 }
        fun priceBucket(price: Double): String = when { price < 50 -> "0-50"; price < 100 -> "50-100"; price < 250 -> "100-250"; price < 500 -> "250-500"; else -> "500+" }
        private fun transitionKey(a: String, b: String) = "$a\t$b"
        fun pricePenalty(price: Double?, mode: FeedMode, band: ClosedFloatingPointRange<Double>?): Double {
            if (mode == FeedMode.DESCOBRINDO || price == null || band == null || price in band) return 0.0
            val boundary = if (price < band.start) band.start else band.endInclusive
            return if (boundary > 0 && abs(price - boundary) / boundary <= 0.3) 0.2 else 0.4
        }
        private fun slots(mode: FeedMode): List<FeedLane> = when (mode) {
            FeedMode.DESCOBRINDO -> listOf(FeedLane.EXPLOIT, FeedLane.EXPLOIT, FeedLane.EXPLORAR, FeedLane.VIZINHO, FeedLane.EXPLOIT, FeedLane.RECUPERAR)
            FeedMode.COMPARAR -> listOf(FeedLane.RECUPERAR, FeedLane.EXPLOIT, FeedLane.VIZINHO, FeedLane.EXPLOIT, FeedLane.EXPLORAR)
            else -> listOf(FeedLane.EXPLOIT, FeedLane.RECUPERAR, FeedLane.EXPLOIT, FeedLane.VIZINHO, FeedLane.EXPLOIT, FeedLane.EXPLORAR)
        }
    }
}

data class FeedScoreParts(
    val category: Double, val tag: Double, val brand: Double, val quality: Double,
    val exploration: Double, val fatigue: Double, val repetition: Double, val pricePenalty: Double,
) {
    val relevance get() = category + tag + brand
    val total get() = relevance + quality + exploration - fatigue - repetition - pricePenalty
    val winningTerm get() = linkedMapOf("category" to category, "tag" to tag, "brand" to brand,
        "quality" to quality, "exploration" to exploration).maxBy { it.value }.key
}
data class FeedScore(val video: FeedCandidate, val parts: FeedScoreParts)
data class FeedDecision(val video: FeedCandidate, val mode: FeedMode, val lane: FeedLane,
                        val parts: FeedScoreParts, val reason: String, val winningTerm: String)

