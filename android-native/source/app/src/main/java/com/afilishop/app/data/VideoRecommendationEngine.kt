package com.afilishop.app.data

import android.content.Context
import com.afilishop.app.model.SocialVideo
import com.afilishop.app.model.descriptionKeywordSignals
import com.afilishop.app.model.descriptionPhraseSignals
import com.afilishop.app.model.descriptionTopicSignals

/** Viewer advisories lower automatic distribution, not access to a permitted direct link. */
internal fun hasReducedRecommendationReach(codes: Set<String>?): Boolean =
    codes?.any { it == "age_18" || it == "dangerous_activity" || it == "sensitive_conflict" } == true

/** Bounded metadata; visual topics supplement captions, not moderation or access rules. */
internal fun feedVisualTopics(raw: List<String>): List<String> =
    raw.asSequence().take(32).map { it.trim().lowercase(java.util.Locale.ROOT) }
        .filter { it.isNotBlank() && it.length <= 40 }
        .distinct().take(8).toList()

/** Stable relevance order for unseen items; replay oldest first only on exhaustion. */
internal fun <T> preferFreshPlayback(items: List<T>, seen: Map<String, Long>, id: (T) -> String): List<T> {
    val (fresh, repeated) = items.distinctBy(id).partition { id(it) !in seen }
    return fresh + repeated.sortedBy { seen[id(it)] ?: Long.MIN_VALUE }
}

/** Android adapter. Catalog fetching stays separate; ranking never calls a server/model. */
class VideoRecommendationEngine(context: Context, viewerId: String?) {
    private val key = viewerId?.takeIf(String::isNotBlank) ?: "guest"
    private val core = synchronized(cores) {
        cores.getOrPut(key) {
            val prefs = context.applicationContext.getSharedPreferences("afilishop_feed_rank_v3", Context.MODE_PRIVATE)
            LocalFeedRanker(object : FeedMemoryStorage {
                override fun read(): String? = prefs.getString(key, null)
                override fun write(value: String) { prefs.edit().putString(key, value).apply() }
            }).also { ranker ->
                // Keep existing on-device interests when upgrading; no backend migration.
                val old = context.applicationContext.getSharedPreferences("afilishop_video_interests_v2", Context.MODE_PRIVATE).all
                val migrated = old.keys.filter { it.startsWith("$key:entity:") && it.endsWith(":positive") }
                    .mapNotNull { positiveKey ->
                        val entity = positiveKey.removePrefix("$key:entity:").removeSuffix(":positive")
                        val destination = when {
                            entity.startsWith("category:") -> entity
                            entity.startsWith("keyword:") -> "tag:" + entity.removePrefix("keyword:")
                            entity.startsWith("hashtag:") -> "tag:" + entity.removePrefix("hashtag:")
                            else -> null
                        } ?: return@mapNotNull null
                        val positive = (old[positiveKey] as? Number)?.toDouble() ?: 0.0
                        val negative = (old[positiveKey.removeSuffix(":positive") + ":negative"] as? Number)?.toDouble() ?: 0.0
                        destination to (0.2 + 0.8 * (positive - negative) / (1 + positive + negative)).coerceIn(0.0, 1.0)
                    }.toMap()
                if (migrated.isNotEmpty()) ranker.seedAffinities(migrated)
            }
        }
    }
    private var categoryNames: Map<String, String> = emptyMap()
    fun setCategoryNames(names: Map<String, String>) { categoryNames = names }

    private fun candidate(video: SocialVideo): FeedCandidate {
        val text = listOfNotNull(video.caption, video.productTitle, video.product?.title).joinToString(" ")
        val visualTopics = feedVisualTopics(video.aiTopics)
        val topics = (visualTopics + descriptionTopicSignals(text)).distinct()
        val keywords = descriptionKeywordSignals(text)
        val category = video.product?.categoryId ?: video.categoryId ?: topics.firstOrNull()?.let { "topic:$it" }
            ?: keywords.firstOrNull()?.let { "assunto:$it" } ?: "sem-categoria"
        return FeedCandidate(
            id = video.id, category = category,
            categoryLabel = categoryNames[category] ?: topics.firstOrNull() ?: keywords.firstOrNull() ?: "esse assunto",
            tags = (visualTopics + keywords + descriptionPhraseSignals(video.caption.orEmpty())).distinct().take(64),
            brand = video.product?.brand?.takeIf(String::isNotBlank),
            price = (video.productPrice ?: video.product?.price)?.takeIf { it.isFinite() && it > 0 },
            views = video.viewsCount.coerceIn(0, Int.MAX_VALUE.toLong()).toInt(),
            commission = video.product?.commissionRate?.takeIf(Double::isFinite)?.coerceAtLeast(0.0) ?: 0.0,
            productId = video.productId,
            creatorId = video.userId,
            viralScore = if (video.promotionCampaignId == null && video.viewerWarningCodes != null &&
                !hasReducedRecommendationReach(video.viewerWarningCodes)) video.viralScore else 0.0,
            viralStage = if (video.promotionCampaignId == null && video.viewerWarningCodes != null &&
                !hasReducedRecommendationReach(video.viewerWarningCodes)) video.viralStage else 0,
            viralUntilMs = video.viralUntilMs,
        )
    }
    fun rank(
        videos: List<SocialVideo>,
        preceding: List<SocialVideo> = emptyList(),
        selectedVideoId: String? = null,
        allowExhaustedCatalog: Boolean = false,
    ): List<SocialVideo> {
        val selected = videos.firstOrNull { it.id == selectedVideoId }
        val candidates = videos.filterNot { it.id == selected?.id }
        val byId = candidates.associateBy { it.id }
        val prefix = preceding + listOfNotNull(selected)
        val ranked = core.plan(
            candidates.map(::candidate),
            preceding = prefix.map(::candidate),
            allowExhaustedCatalog = allowExhaustedCatalog,
        ).mapNotNull { byId[it.video.id] }
        // An explicit link/profile selection is a user-directed replay, not an
        // automatic recommendation; preserve the existing navigation target.
        return listOfNotNull(selected) + ranked
    }
    // The strict ranker can defer candidates for diversity/cooldown. Keep these
    // at the end of the loaded queue rather than making scrolling run out early.
    fun orderQueue(
        videos: List<SocialVideo>,
        preceding: List<SocialVideo> = emptyList(),
        selectedVideoId: String? = null,
        allowExhaustedCatalog: Boolean = false,
    ): List<SocialVideo> {
        val ordered = preserveFeedCandidates(
            videos, rank(videos, preceding, selectedVideoId, allowExhaustedCatalog), SocialVideo::id,
        )
        val selected = ordered.firstOrNull { it.id == selectedVideoId }
        val rest = ordered.filterNot { it.id == selected?.id }
        val (limited, regular) = rest.partition { hasReducedRecommendationReach(it.viewerWarningCodes) }
        // Stable demotion after all regular candidates; never bypass it during
        // exhaustion, personalization, or the queue's preserve-candidates step.
        val seen = core.playbackRecency()
        return listOfNotNull(selected) + preferFreshPlayback(regular, seen, SocialVideo::id) +
            preferFreshPlayback(limited, seen, SocialVideo::id)
    }

    fun hasFreshOrganic(videos: List<SocialVideo>): Boolean {
        val seen = core.playbackRecency()
        return videos.any { it.id !in seen && it.promotionCampaignId == null &&
            !hasReducedRecommendationReach(it.viewerWarningCodes) }
    }

    fun rememberPlayback(video: SocialVideo) = core.rememberPlayback(video.id)

    fun explain(videoId: String): String = core.decision(videoId)?.reason ?: "Aberto a partir da sua seleção"
    fun recordExposure(video: SocialVideo) = core.expose(candidate(video))
    fun recordPlayback(video: SocialVideo, watchedMs: Long, durationMs: Long) = core.playback(candidate(video), watchedMs, durationMs)
    fun recordWatch(video: SocialVideo) = core.record(candidate(video), FeedAction.WATCH_80)
    fun recordWatchQuality(video: SocialVideo, completionRate: Float, completed: Boolean,
                           replayCount: Int, quickSkip: Boolean, watchedMs: Long = 0, durationMs: Long = 0) {
        // Voluntary replay is recorded at the gesture; automatic loops add no replay signal.
        core.recordWatch(candidate(video), completionRate.toDouble(), completed, quickSkip, watchedMs, durationMs)
    }
    fun recordLike(video: SocialVideo) = core.record(candidate(video), FeedAction.LIKE)
    fun recordUnlike(video: SocialVideo) = core.record(candidate(video), FeedAction.UNLIKE)
    fun recordSave(video: SocialVideo) = core.record(candidate(video), FeedAction.SAVE)
    fun recordUnsave(video: SocialVideo) = core.record(candidate(video), FeedAction.UNSAVE)
    fun recordShare(video: SocialVideo) = core.record(candidate(video), FeedAction.SHARE)
    fun recordProductOpen(video: SocialVideo) = core.record(candidate(video), FeedAction.PRODUCT_OPEN)
    fun recordAffiliateClick(video: SocialVideo) = core.record(candidate(video), FeedAction.AFFILIATE_CLICK)
    fun recordAffiliateClickForProduct(productId: String) {
        core.lastOpenedProduct(productId)?.let { core.record(it, FeedAction.AFFILIATE_CLICK) }
    }
    fun recordReplay(video: SocialVideo) = core.record(candidate(video), FeedAction.REPLAY)
    fun recordSkip(video: SocialVideo) = core.record(candidate(video), FeedAction.QUICK_SKIP)
    fun recordNotInterested(video: SocialVideo) = core.record(candidate(video), FeedAction.NOT_INTERESTED)
    // No extra undocumented weight is assigned to these actions.
    fun recordComment(video: SocialVideo) = Unit
    fun recordProfileOpen(video: SocialVideo) = Unit
    fun recordSearch(query: String) = Unit
    companion object {
        private val cores = mutableMapOf<String, LocalFeedRanker>()
    }
}

