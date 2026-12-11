package com.afilishop.app.data

import java.io.File
import java.util.Locale
import kotlin.test.*
import org.junit.Test

class LocalFeedRankerTest {
    private class Store : FeedMemoryStorage {
        var value: String? = null
        override fun read() = value
        override fun write(value: String) { this.value = value }
    }
    private var now = 100 * LocalFeedRanker.DAY_MS
    private fun engine(store: FeedMemoryStorage = Store(), interests: List<String> = emptyList()) =
        LocalFeedRanker(store, { now }, interests)
    private fun video(id: String, category: String, brand: String = id, price: Double = 100.0,
                      tags: List<String> = listOf(category), views: Int = 100, completions: Double? = 80.0,
                      commission: Double = 0.0) = FeedCandidate(id, category, category, tags, brand, price,
        10_000, views, completions, commission, id)
    private fun skip(rank: LocalFeedRanker, item: FeedCandidate) {
        rank.expose(item); now += 500
        rank.recordWatch(item, 0.05, false, true, 500, 10_000)
    }

    @Test fun playbackHistorySurvivesRestartAndPrioritizesUnseenThenOldest() {
        val store = Store()
        val first = engine(store)
        first.rememberPlayback("a")
        now += 1000
        first.rememberPlayback("b")
        val restored = engine(store)
        assertEquals(listOf("new", "a", "b"),
            preferFreshPlayback(listOf("b", "a", "new", "b"), restored.playbackRecency()) { it })
        assertTrue(restored.memory.events.isEmpty())
        assertEquals(0, restored.memory.exposures)
        now += 31 * LocalFeedRanker.DAY_MS
        assertTrue(restored.playbackRecency().isEmpty())
    }

    @Test fun playbackHistoryRetainsLegacyRecentIdsOnUpgrade() {
        val rank = engine()
        rank.expose(video("old", "casa"))
        rank.expose(video("last", "tech"))
        assertEquals(listOf("fresh", "old", "last"),
            preferFreshPlayback(listOf("last", "old", "fresh"), rank.playbackRecency()) { it })
    }

    @Test fun recentInterestNeedsDistinctVideosAndExpiresWithoutChangingLongTermMemory() {
        val rank = engine()
        val a = video("a", "futebol")
        repeat(5) { rank.record(a, FeedAction.LIKE) }
        assertTrue(rank.recentInterestAdjustments().isEmpty())
        rank.record(video("b", "futebol"), FeedAction.LIKE)
        assertTrue(rank.recentInterestAdjustments().getValue("category:futebol") > 0.0)
        val durable = rank.memory.affinities.toMap()
        now += 21 * 60_000L
        assertTrue(rank.recentInterestAdjustments().isEmpty())
        assertEquals(durable, rank.memory.affinities)
    }

    @Test fun completeWatchesProvideRecentInterestWithoutDoubleCountingPassiveEnd() {
        val rank = engine()
        rank.recordWatch(video("a", "culinaria"), 1.0, true, false, 10_000, 10_000)
        rank.recordWatch(video("b", "culinaria"), 1.0, true, false, 10_000, 10_000)
        assertTrue(rank.recentInterestAdjustments().getValue("category:culinaria") > 0.0)
    }

    @Test fun repeatedRejectionReducesRecentTopicInterest() {
        val rank = engine()
        skip(rank, video("a", "futebol"))
        skip(rank, video("b", "futebol"))
        assertTrue(rank.recentInterestAdjustments().getValue("tag:futebol") < -0.05)
    }

    @Test fun visualTopicsAreOptionalBoundedAndNormalized() {
        assertTrue(feedVisualTopics(emptyList()).isEmpty())
        assertEquals(listOf("futebol", "gol"), feedVisualTopics(listOf(" FUTEBOL ", "futebol", " ", "Gol", "x".repeat(41))))
        assertEquals(8, feedVisualTopics((1..20).map { "tema $it" }).size)
    }

    @Test fun discoveryPrefersDifferentCreatorInsideEquivalentLane() {
        val rank = engine()
        val previous = video("old", "casa").copy(creatorId = "creator-a")
        val same = video("a", "casa").copy(creatorId = "creator-a")
        val other = video("b", "casa").copy(creatorId = "creator-b")
        val picked = rank.plan(listOf(same, other), limit = 1, preceding = listOf(previous)).single()
        assertEquals("creator-b", picked.video.creatorId)
    }

    @Test fun rule1_threeTechSkipsSwitchImmediatelyAndRemainOutForThreeSlots() {
        val rank = engine()
        repeat(3) { skip(rank, video("tech$it", "tech")) }
        assertEquals(FeedMode.REJEITANDO, rank.mode())
        val catalog = (1..12).flatMap { listOf(video("t$it", "tech"), video("h$it", "casa"), video("b$it", "beleza")) }
        repeat(3) {
            val chosen = rank.plan(catalog).first()
            assertNotEquals("tech", chosen.video.category)
            rank.expose(chosen.video)
        }
        assertNotEquals(FeedMode.REJEITANDO, rank.mode())
    }

    @Test fun rule2_twoHomePricesCompareNextHomeAlternativeBrand() {
        val rank = engine()
        val a = video("a", "casa", "A", 80.0)
        val b = video("b", "casa", "B", 120.0)
        rank.record(a, FeedAction.PRODUCT_OPEN)
        // Diversity and comparison can both hold when the two opens are not
        // also a run of two same-category deliveries.
        rank.record(video("spacer", "beleza"), FeedAction.LIKE)
        rank.record(b, FeedAction.PRODUCT_OPEN)
        assertEquals(FeedMode.COMPARAR, rank.mode())
        val chosen = rank.plan(listOf(video("c", "casa", "C"), video("d", "casa", "B"), video("t", "tech"))).first()
        assertEquals("casa", chosen.video.category)
        assertEquals("C", chosen.video.brand)
        assertEquals("Para comparar com o que você abriu", chosen.reason)
    }

    @Test fun rule3_serumCompletionProtectsBeautyFromPerfumeSkip() {
        val rank = engine()
        rank.seedAffinities(mapOf("category:beleza" to 0.7, "tag:serum" to 0.7, "tag:perfume" to 0.7))
        val serum = video("serum", "beleza", tags = listOf("serum"))
        rank.recordWatch(serum, 1.0, true, false, 10_000, 10_000)
        val beforeCategory = rank.affinity("category:beleza")
        val beforeTag = rank.affinity("tag:perfume")
        skip(rank, video("perfume", "beleza", tags = listOf("perfume")))
        assertEquals(0.85 * beforeCategory - 0.15 * 0.25, rank.affinity("category:beleza"), 1e-9)
        assertEquals(0.85 * beforeTag - 0.15, rank.affinity("tag:perfume"), 1e-9)
        assertTrue(beforeCategory - rank.affinity("category:beleza") < beforeTag - rank.affinity("tag:perfume"))
    }

    @Test fun rule4_idCannotReturnInNextThirtyDeliveries() {
        val rank = engine()
        val original = video("original", "casa")
        val catalog = listOf(original) + (1..65).map { video("v$it", if (it % 2 == 0) "beleza" else "tech") }
        rank.expose(original)
        repeat(30) {
            val chosen = rank.plan(catalog, 1).single().video
            assertNotEquals(original.id, chosen.id)
            rank.expose(chosen)
        }
        assertFalse(original.id in rank.memory.recentIds)
    }

    @Test fun rule5_noThreeCategoriesInAnyModeAndExhaustionDoesNotFabricateRepeats() {
        for (buying in listOf(false, true)) {
            val rank = engine()
            rank.seedAffinities(mapOf("category:casa" to 0.95))
            if (buying) rank.record(video("open", "casa"), FeedAction.PRODUCT_OPEN)
            val chosen = rank.plan((1..30).flatMap { listOf(video("c$it", "casa"), video("t$it", "tech")) })
            assertTrue(chosen.size >= 20)
            assertTrue(chosen.windowed(3).none { it.map { d -> d.video.category }.distinct().size == 1 })
        }
        assertEquals(2, engine().plan((1..5).map { video("c$it", "casa") }).size)
    }

    @Test fun rule6_zeroViewsCannotBeatProvenCompletionWithEqualAffinity() {
        val rank = engine()
        val chosen = rank.plan(listOf(video("new", "casa", views = 0, completions = null),
            video("proven", "casa", views = 10_000, completions = 9_000.0)))
        assertEquals("proven", chosen.first().video.id)
        assertTrue(chosen.all { it.parts.total.isFinite() })
    }

    @Test fun rule7_commissionCannotPromoteIrrelevantButCanBreakEquivalentTie() {
        fun order(commission: Double): List<String> {
            val rank = engine(); rank.seedAffinities(mapOf("category:casa" to 0.9, "category:tech" to 0.1))
            return rank.plan(listOf(video("relevant", "casa"), video("irrelevant", "tech", commission = commission))).map { it.video.id }
        }
        assertEquals(order(0.0), order(1_000_000.0))
        val rank = engine()
        val result = rank.plan(listOf(video("a", "casa", completions = 80.0),
            video("b", "casa", completions = 79.0, commission = 10.0)))
        assertEquals("b", result.first().video.id)
        assertTrue(result[1].parts.total - result[0].parts.total < 0.02)
    }

    @Test fun rule8_restartRestoresMemoryAndThirtyIdsFromLocalFile() {
        val file = File.createTempFile("feed-ranking", ".json"); file.delete()
        try {
            fun disk() = object : FeedMemoryStorage {
                override fun read() = file.takeIf { it.exists() }?.readText()
                override fun write(value: String) { file.writeText(value) }
            }
            val first = engine(disk()); first.record(video("v", "casa"), FeedAction.LIKE)
            val second = engine(disk())
            assertEquals(first.affinity("category:casa"), second.affinity("category:casa"))
            assertEquals(first.memory.recentIds, second.memory.recentIds)
            assertEquals(first.memory.events, second.memory.events)
        } finally { file.delete() }
    }

    @Test fun rule9_reasonMatchesWinningTermAndDoesNotInventCompletedTag() {
        val cases = listOf(
            mapOf("category:casa" to 1.0) to "category",
            mapOf("tag:serum" to 1.0, "category:casa" to 0.05) to "tag",
            mapOf("brand:A" to 1.0, "category:casa" to 0.05, "tag:serum" to 0.05) to "brand",
            mapOf("category:casa" to 0.05, "tag:serum" to 0.05, "brand:A" to 0.05) to "quality",
        )
        for ((seed, term) in cases) {
            val rank = engine(); rank.seedAffinities(seed)
            val item = rank.plan(listOf(video("v", "casa", "A", tags = listOf("serum"), views = 1_000_000, completions = if (term == "quality") 900_000.0 else 100_000.0))).single()
            assertEquals(term, item.winningTerm)
            assertEquals(term, item.parts.winningTerm)
            assertFalse(item.reason.contains("até o fim") && term == "tag")
            if (term != "brand") assertFalse(item.reason.contains("opção de A"))
        }
        val discovery = engine().plan(listOf(video("few", "novo", views = 1, completions = 0.0), video("old", "tech", views = 1000))).first()
        assertEquals("exploration", discovery.winningTerm)
        assertEquals("Fora do seu habitual, para testar", discovery.reason)
    }

    @Test fun rule10_decisionPathHasNoNetworkModelOrRankingRpc() {
        val paths = listOf("src/main/java/com/afilishop/app/data", "app/src/main/java/com/afilishop/app/data")
        val root = paths.map(::File).first { it.exists() }
        for (name in listOf("LocalFeedRanker.kt", "VideoRecommendationEngine.kt")) {
            val source = File(root, name).readText()
            assertFalse(Regex("import .*?(ktor|okhttp|retrofit|java.net|supabase)").containsMatchIn(source))
            assertFalse(Regex("(HttpClient|URL\\(|openConnection|generateContent|embeddings|chatCompletion)").containsMatchIn(source))
        }
        assertFalse(File(root, "VideoFeedRepository.kt").readText().contains("get_personalized_video_feed"))
        val a = engine(); val b = engine()
        val catalog = (1..15).map { video("$it", "c${it % 3}") }
        assertEquals(a.plan(catalog), b.plan(catalog))
    }

    @Test fun priceRejectionDoesNotRejectCategoryAndDailyDecayHasFloor() {
        val rank = engine()
        rank.seedAffinities(mapOf("category:tech" to 0.7, "tag:phone" to 0.7))
        rank.record(video("good", "tech", price = 100.0), FeedAction.LIKE)
        val before = rank.affinity("category:tech")
        skip(rank, video("expensive", "tech", price = 500.0, tags = listOf("phone")))
        assertEquals(before, rank.affinity("category:tech"))
        assertTrue(rank.affinity("tag:phone") < 0.7)
        now += LocalFeedRanker.DAY_MS
        assertEquals(before * 0.97, rank.affinity("category:tech"), 1e-9)
        now += 400 * LocalFeedRanker.DAY_MS
        assertEquals(0.05, rank.affinity("category:tech"))
        assertEquals(0.2, LocalFeedRanker.pricePenalty(120.0, FeedMode.COMPRAR, 80.0..100.0))
        assertEquals(0.4, LocalFeedRanker.pricePenalty(150.0, FeedMode.COMPRAR, 80.0..100.0))
    }

    @Test fun positionCorrectionCountsCompletionOnceAndDoesNotWeakenSkip() {
        val rank = engine()
        val first = video("a", "casa"); val second = video("b", "tech")
        rank.recordWatch(first, 1.0, true, false, 10_000, 10_000)
        rank.recordWatch(second, 1.0, true, false, 10_000, 10_000)
        assertEquals(1, rank.memory.quality[first.id]?.views)
        assertEquals(1, rank.memory.quality[second.id]?.views)
        assertEquals(1.0 / 0.85, rank.memory.quality[second.id]!!.correctedCompletions, 1e-9)
        skip(rank, video("c", "tech"))
        assertEquals(-1.0, rank.memory.events.last().action.signal)
    }

    @Test fun coldStartInterestsAndNoInterestExplorationAreBounded() {
        val rank = engine(interests = listOf("casa", "beleza", "tech", "ignored"))
        assertEquals(3, rank.memory.interests.size)
        assertEquals(0.7, rank.affinity("category:casa"))
        assertEquals(0.15, rank.affinity("category:ignored"))
        val catalog = (1..30).map { video("v$it", if (it % 2 == 0) "casa" else "novo", views = it * 100) }
        val firstEight = rank.plan(catalog, 8)
        assertEquals(6, firstEight.count { it.video.category == "casa" })
        assertEquals(2, firstEight.count { it.lane == FeedLane.EXPLORAR })
        val cold = engine().plan(listOf(video("v", "tech", views = 100))).single()
        val expected = 0.55 * kotlin.math.sqrt(kotlin.math.ln(101.0) / 101.0)
        assertEquals(expected, cold.parts.exploration, 1e-9)
    }

    @Test fun buyingAndComparisonRespectDiversityWhenTwoOpensWereConsecutive() {
        val rank = engine()
        rank.record(video("a", "casa", "A", 80.0), FeedAction.PRODUCT_OPEN)
        rank.record(video("b", "casa", "B", 120.0), FeedAction.PRODUCT_OPEN)
        assertEquals(FeedMode.COMPARAR, rank.mode())
        val next = rank.plan(listOf(video("c", "casa", "C"), video("t", "tech")), 1).single()
        assertNotEquals("casa", next.video.category)
        assertNotEquals("Para comparar com o que você abriu", next.reason)
    }

    @Test fun coldExplorationStopsAtTenRealExposuresAndSignalsHaveExactWeights() {
        val rank = engine()
        repeat(10) { rank.expose(video("seen$it", "c${it % 3}")) }
        val next = rank.plan(listOf(video("next", "casa")), 1).single()
        assertEquals(0.35 * kotlin.math.sqrt(kotlin.math.ln(101.0) / 101.0), next.parts.exploration, 1e-9)
        assertEquals(listOf(3.0, 3.0, 2.2, 1.4, 1.2, 1.2, 1.0, 0.8, 0.6, -0.3, -1.0, 0.2),
            FeedAction.entries.take(12).map { it.signal })
    }

    @Test fun missingTagsAndBrandCannotWinAnInventedExplanation() {
        val rank = engine()
        val item = rank.plan(listOf(FeedCandidate("v", "casa", tags = emptyList(), brand = null, views = 10_000))).single()
        assertEquals(0.0, item.parts.tag)
        assertEquals(0.0, item.parts.brand)
        assertFalse(item.reason.contains("opção de"))
        assertFalse(item.reason.contains("viu até o fim"))
    }

    @Test fun recordedSyntheticEightGesturesProduceAuditableScores() {
        val rank = engine()
        val legacy = LegacyFeedReplay()
        val actions = listOf(FeedAction.WATCH_80, FeedAction.QUICK_SKIP, FeedAction.PRODUCT_OPEN,
            FeedAction.LIKE, FeedAction.QUICK_SKIP, FeedAction.PRODUCT_OPEN,
            FeedAction.AFFILIATE_CLICK, FeedAction.QUICK_SKIP)
        val catalog = (1..12).flatMap { i -> listOf(
            video("casa$i", "casa", "Marca${i % 3}", 80.0 + i * 5, views = 100 + i * 10),
            video("beleza$i", "beleza", "Marca${i % 3}", 70.0, listOf("serum"), views = 100 + i * 10),
            video("tech$i", "tech", "Marca${i % 3}", 500.0, views = 100 + i * 10),
        ) }
        fun social(item: FeedCandidate) = com.afilishop.app.model.SocialVideo(
            id = item.id, videoUrl = "https://example.invalid/${item.id}.mp4", categoryId = item.category,
            caption = item.tags.joinToString(" "), viewsCount = item.views.toLong(), productId = item.productId,
            product = com.afilishop.app.model.Product(item.productId ?: item.id, item.tags.joinToString(" "),
                price = item.price, categoryId = item.category, brand = item.brand))
        val rows = mutableListOf<String>()
        val observed = mutableListOf<FeedCandidate>()
        val expectedModes = mutableListOf<FeedMode>()
        var current = rank.plan(catalog, 1).single().video
        actions.forEachIndexed { i, action ->
            val item = current
            observed += item
            rank.expose(item)
            val watchMs = when (action) { FeedAction.WATCH_80 -> 10_000L; FeedAction.QUICK_SKIP -> 500L; else -> 2_500L }
            now += watchMs
            rank.record(item, action, completed = action == FeedAction.WATCH_80, watchedMs = watchMs)
            when (action) {
                FeedAction.WATCH_80 -> legacy.recordWatchQuality(social(item), 1f, true, 0, false)
                FeedAction.QUICK_SKIP -> legacy.recordWatchQuality(social(item), 0.05f, false, 0, true)
                FeedAction.PRODUCT_OPEN -> legacy.recordProductOpen(social(item))
                FeedAction.LIKE -> legacy.recordLike(social(item))
                else -> Unit // Affiliate-link attribution did not exist in the old local feed.
            }
            val next = rank.plan(catalog, 1).single()
            val oldNext = legacy.rank(catalog.map(::social)).first().id
            val p = next.parts
            fun f(v: Double) = String.format(Locale.US, "%.6f", v)
            rows += "${i + 1}|${item.id}:${action.name}|${next.mode}|${next.video.id}|${next.lane}|${f(p.category)} + ${f(p.tag)} + ${f(p.brand)} + ${f(p.quality)} + ${f(p.exploration)} - ${f(p.fatigue)} - ${f(p.repetition)} - ${f(p.pricePenalty)} = ${f(p.total)}|${next.reason}|$oldNext"
            assertEquals(p.category + p.tag + p.brand + p.quality + p.exploration - p.fatigue - p.repetition - p.pricePenalty, p.total, 1e-9)
            current = next.video
            val opens = observed.zip(actions.take(i + 1)).filter { it.second == FeedAction.PRODUCT_OPEN }.map { it.first }
            val compare = opens.groupBy { it.category }.any { it.value.map { v -> v.price }.distinct().size >= 2 }
            val buying = actions.take(i + 1).takeLast(4).any { it == FeedAction.PRODUCT_OPEN }
            val expected = if (compare) FeedMode.COMPARAR else if (buying) FeedMode.COMPRAR else FeedMode.DESCOBRINDO
            expectedModes += expected
            assertEquals(expected, next.mode)
        }
        println("SYNTHETIC_REPLAY_START\n" + rows.joinToString("\n") + "\nSYNTHETIC_REPLAY_END")
        val runs = observed.windowed(3).count { it.map { v -> v.category }.distinct().size == 1 }
        println("REPLAY_METRICS|skips=3/8|completions=1/8|productOpens=2/8|affiliateClicks=1/8|triples=$runs|modes=${expectedModes.size}/8")
        assertEquals(0, runs)
        assertEquals(8, observed.map { it.id }.distinct().size)
    }
}
