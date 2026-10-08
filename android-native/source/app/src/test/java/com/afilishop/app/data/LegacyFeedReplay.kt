package com.afilishop.app.data

import com.afilishop.app.model.SocialVideo
import com.afilishop.app.model.descriptionTopicSignals
import com.afilishop.app.model.descriptionKeywordSignals
import com.afilishop.app.model.descriptionPhraseSignals
import java.text.Normalizer
import java.time.Duration
import java.time.Instant
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow

/**
 * Fast on-device ranking/fallback for "Para você".
 *
 * Important: there are no topic-specific points here. "cars", "beauty", a
 * creator, hashtag or product never receives a fixed value. Evidence is learned
 * from this viewer's real interactions with observable entities. Backend
 * affinity uses the same principle and remains the durable source.
 */
/** Test-only pinned baseline from 9971745. Android storage replaced by in-memory storage;
 * the old signals, score, tie-breaks and diversification remain unchanged. */
internal class LegacyFeedReplay(viewerId: String? = null) {
    private val preferences = ReplayPreferences()
    private val viewerKey = viewerId?.takeIf { it.isNotBlank() } ?: "guest"
    private val evidenceLock = Any()

    fun recordWatch(video: SocialVideo) {
        // Compatibility for old call sites: a meaningful watch is evidence,
        // but actual player quality should use recordWatchQuality().
        addEvidence(video, SignalConfig.MEANINGFUL_WATCH)
        markSeen(video)
    }

    fun recordWatchQuality(
        video: SocialVideo,
        completionRate: Float,
        completed: Boolean,
        replayCount: Int,
        quickSkip: Boolean,
    ) {
        val completion = completionRate.coerceIn(0f, 1f)
        val evidence =
            completion * SignalConfig.WATCH_COMPLETION +
            (if (completed) SignalConfig.COMPLETED else 0f) +
            replayCount.coerceIn(0, 2) * SignalConfig.REPLAY -
            (if (quickSkip) SignalConfig.QUICK_SKIP else 0f)

        if (evidence != 0f) addEvidence(video, evidence)
        markSeen(video)
    }

    fun recordLike(video: SocialVideo) {
        addEvidence(video, SignalConfig.LIKE)
        preferences.edit().putBoolean(videoLikedKey(video.id), true).apply()
    }

    fun recordUnlike(video: SocialVideo) {
        addEvidence(video, SignalConfig.UNLIKE)
        preferences.edit().putBoolean(videoLikedKey(video.id), false).apply()
    }

    fun recordSave(video: SocialVideo) = addEvidence(video, SignalConfig.SAVE)
    fun recordUnsave(video: SocialVideo) = addEvidence(video, SignalConfig.UNSAVE)
    fun recordShare(video: SocialVideo) = addEvidence(video, SignalConfig.SHARE)
    fun recordComment(video: SocialVideo) = addEvidence(video, SignalConfig.COMMENT)
    fun recordProductOpen(video: SocialVideo) = addEvidence(video, SignalConfig.PRODUCT_OPEN)
    fun recordProfileOpen(video: SocialVideo) = addEvidence(video, SignalConfig.PROFILE_OPEN)

    fun recordReplay(video: SocialVideo) {
        val now = System.currentTimeMillis()
        val last = preferences.getLong(videoReplaySignalAtKey(video.id), 0L)
        if (last > 0L && now - last < REPLAY_SIGNAL_COOLDOWN_MS) return
        addEvidence(video, SignalConfig.REPLAY)
        preferences.edit().putLong(videoReplaySignalAtKey(video.id), now).apply()
    }

    fun recordSkip(video: SocialVideo) {
        addEvidence(video, -SignalConfig.QUICK_SKIP)
        markSeen(video)
    }

    fun recordNotInterested(video: SocialVideo) {
        addEvidence(video, SignalConfig.NOT_INTERESTED)
        preferences.edit()
            .putBoolean(videoNotInterestedKey(video.id), true)
            .putLong(videoSeenAtKey(video.id), System.currentTimeMillis())
            .apply()
    }

    fun recordSearch(query: String) {
        addEntityEvidenceBatch(
            extractWords(query, max = 8).map { word -> "keyword:$word" } +
                descriptionTopicSignals(query).map { "topic:$it" } +
                descriptionPhraseSignals(query).map { "phrase:$it" },
            SignalConfig.SEARCH,
        )
    }

    fun rank(videos: List<SocialVideo>): List<SocialVideo> {
        if (videos.size < 2) return videos

        // Sponsored placement is a commercial contract and keeps its slot. The
        // organic videos around it are the only ones personalized here.
        val sponsoredByPosition = videos.mapIndexedNotNull { index, video ->
            video.takeIf { !it.promotionCampaignId.isNullOrBlank() }?.let { index to it }
        }.toMap()
        if (sponsoredByPosition.isEmpty()) return rankOrganic(videos)

        val rankedOrganic = rankOrganic(
            videos.filter { it.promotionCampaignId.isNullOrBlank() },
        ).iterator()
        return List(videos.size) { index ->
            sponsoredByPosition[index] ?: if (rankedOrganic.hasNext()) rankedOrganic.next() else videos[index]
        }
    }

    private fun rankOrganic(videos: List<SocialVideo>): List<SocialVideo> {
        if (videos.size < 2) return videos
        val lastCreator = preferences.getString(lastCreatorKey(), null)

        val scored = videos.mapIndexed { index, video ->
            val videoEntities = entities(video)
            val affinity = affinityFor(videoEntities)
            val contentKey = primaryContentKey(video, videoEntities)
            val quality = engagementQuality(video)
            val freshness = freshness(video.createdAt)
            val seenPenalty = repetitionPenalty(video.id)
            val discovery = if (watchedCount(video.id) == 0) SignalConfig.UNSEEN_DISCOVERY else 0f
            val directPreference = if (preferences.getBoolean(videoLikedKey(video.id), false)) {
                SignalConfig.ALREADY_LIKED
            } else 0f
            val notInterested = if (preferences.getBoolean(videoNotInterestedKey(video.id), false)) {
                SignalConfig.NOT_INTERESTED_RANK_PENALTY
            } else 0f
            val creatorRepeat = if (!lastCreator.isNullOrBlank() && video.userId == lastCreator) {
                SignalConfig.CREATOR_REPEAT_PENALTY
            } else 0f
            val stableExploration = stableExploration(video.id)

            RankedVideo(
                originalIndex = index,
                video = video,
                creatorId = video.userId?.takeIf { it.isNotBlank() },
                contentKey = contentKey,
                score = affinity * SignalConfig.AFFINITY_RANK +
                    quality +
                    freshness +
                    discovery +
                    directPreference +
                    stableExploration -
                    seenPenalty -
                    creatorRepeat -
                    notInterested,
            )
        }.sortedWith(
            compareByDescending<RankedVideo> { it.score }
                .thenBy { it.originalIndex },
        )

        return diversify(scored).map(RankedVideo::video)
    }

    private fun affinityFor(videoEntities: Set<String>): Float {
        val evidence = videoEntities
            .map(::entityEvidence)
            .filter { it != 0f }
            .sortedByDescending { abs(it) }
            .take(MAX_MATCHED_ENTITIES)
        if (evidence.isEmpty()) return 0f

        // Average avoids rewarding a video merely because it has more metadata.
        return evidence.average().toFloat().coerceIn(-1f, 1f)
    }

    private fun addEvidence(video: SocialVideo, strength: Float) {
        addEntityEvidenceBatch(entities(video), strength)
    }

    private fun addEntityEvidence(entity: String, strength: Float) {
        addEntityEvidenceBatch(listOf(entity), strength)
    }

    private fun addEntityEvidenceBatch(entities: Iterable<String>, strength: Float) {
        if (strength == 0f) return
        synchronized(evidenceLock) {
            val now = System.currentTimeMillis()
            val editor = preferences.edit()
            var changed = false
            entities.forEach { entity ->
                val oldPositive = decayedStoredValue(positiveKey(entity), updatedKey(entity), now)
                val oldNegative = decayedStoredValue(negativeKey(entity), updatedKey(entity), now)
                val nextPositive = (oldPositive + strength.coerceAtLeast(0f)).coerceAtMost(MAX_EVIDENCE)
                val nextNegative = (oldNegative + (-strength).coerceAtLeast(0f)).coerceAtMost(MAX_EVIDENCE)
                editor
                    .putFloat(positiveKey(entity), nextPositive)
                    .putFloat(negativeKey(entity), nextNegative)
                    .putLong(updatedKey(entity), now)
                changed = true
            }
            if (changed) editor.apply()
        }
    }

    private fun entityEvidence(entity: String): Float {
        val now = System.currentTimeMillis()
        val positive = decayedStoredValue(positiveKey(entity), updatedKey(entity), now)
        val negative = decayedStoredValue(negativeKey(entity), updatedKey(entity), now)
        val total = positive + negative
        if (total <= 0f) return 0f
        return ((positive - negative) / (1f + total)).coerceIn(-1f, 1f)
    }

    private fun decayedStoredValue(valueKey: String, timeKey: String, now: Long): Float {
        val raw = preferences.getFloat(valueKey, 0f)
        if (raw == 0f) return 0f
        val updated = preferences.getLong(timeKey, 0L)
        if (updated <= 0L) return raw
        val ageDays = (now - updated).coerceAtLeast(0L) / 86_400_000.0
        val decay = 0.5.pow(ageDays / SignalConfig.AFFINITY_HALF_LIFE_DAYS).toFloat()
        return raw * decay
    }

    private fun entities(video: SocialVideo): Set<String> = linkedSetOf<String>().apply {
        video.categoryId?.takeIf { it.isNotBlank() }?.let { add("category:$it") }
        video.product?.categoryId?.takeIf { it.isNotBlank() }?.let { add("category:$it") }
        video.userId?.takeIf { it.isNotBlank() }?.let { add("creator:$it") }
        video.productId?.takeIf { it.isNotBlank() }?.let { add("product:$it") }
        video.soundId?.takeIf { it.isNotBlank() }?.let { add("sound:$it") }

        val text = listOfNotNull(
            video.caption,
            video.productTitle,
            video.product?.title,
            video.soundTitle,
        ).joinToString(" ")

        HASHTAG.findAll(text)
            .map { normalize(it.groupValues[1]) }
            .filter { it.length >= 2 }
            .take(MAX_HASHTAGS)
            .forEach { add("hashtag:$it") }

        extractWords(text, MAX_KEYWORDS).forEach { add("keyword:$it") }
        descriptionTopicSignals(text).forEach { add("topic:$it") }
        descriptionPhraseSignals(video.caption.orEmpty()).forEach { add("phrase:$it") }
    }

    private fun extractWords(value: String, max: Int): List<String> = descriptionKeywordSignals(value, max)

    private fun engagementQuality(video: SocialVideo): Float {
        val views = video.viewsCount.coerceAtLeast(0)
        if (views <= 0) return 0f

        val likes = (video.likesCount ?: 0).coerceAtLeast(0)
        val comments = (video.commentsCount ?: 0).coerceAtLeast(0)
        val shares = video.sharesCount.coerceAtLeast(0)
        val saves = (video.savesCount ?: 0).coerceAtLeast(0)

        val normalized =
            likes * SignalConfig.PUBLIC_LIKE +
            comments * SignalConfig.PUBLIC_COMMENT +
            shares * SignalConfig.PUBLIC_SHARE +
            saves * SignalConfig.PUBLIC_SAVE
        val interactionRate = (normalized / views.toDouble()).coerceAtMost(1.5)
        val tinyVolumeTieBreak = ln(1.0 + views.toDouble()).coerceAtMost(12.0) * SignalConfig.VOLUME_TIE_BREAK
        return (interactionRate * SignalConfig.PUBLIC_ENGAGEMENT_RANK + tinyVolumeTieBreak).toFloat()
    }

    private fun freshness(createdAt: String?): Float {
        val instant = createdAt?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return 0f
        val hours = Duration.between(instant, Instant.now()).toHours().coerceAtLeast(0).toDouble()
        return (1.0 / (1.0 + hours / SignalConfig.FRESHNESS_SCALE_HOURS) * SignalConfig.FRESHNESS_RANK).toFloat()
    }

    private fun markSeen(video: SocialVideo) {
        synchronized(evidenceLock) {
            val now = System.currentTimeMillis()
            val watched = watchedCount(video.id)
            val editor = preferences.edit()
                .putInt(videoWatchKey(video.id), (watched + 1).coerceAtMost(100))
                .putLong(videoSeenAtKey(video.id), now)
            video.userId?.takeIf { it.isNotBlank() }?.let {
                editor.putString(lastCreatorKey(), it)
            }
            editor.apply()
        }
    }

    private fun repetitionPenalty(videoId: String): Float {
        val count = watchedCount(videoId)
        if (count <= 0) return 0f
        val seenAt = preferences.getLong(videoSeenAtKey(videoId), 0L)
        val hours = if (seenAt > 0L) {
            (System.currentTimeMillis() - seenAt).coerceAtLeast(0L) / 3_600_000L
        } else Long.MAX_VALUE

        val repetition = when {
            count >= 5 -> 1f
            count >= 3 -> 0.72f
            count == 2 -> 0.48f
            else -> 0.28f
        } * SignalConfig.REPETITION_PENALTY

        val recency = when {
            hours < 1 -> 1f
            hours < 6 -> 0.65f
            hours < 24 -> 0.35f
            else -> 0f
        } * SignalConfig.RECENT_EXPOSURE_PENALTY
        return repetition + recency
    }

    private fun diversify(input: List<RankedVideo>): List<RankedVideo> {
        if (input.size < 3) return input
        val remaining = input.toMutableList()
        val result = ArrayList<RankedVideo>(input.size)
        var previousCreator: String? = null
        var previousContentKey: String? = null

        while (remaining.isNotEmpty()) {
            val bestDiverse = remaining.indexOfFirst { candidate ->
                (candidate.creatorId == null || candidate.creatorId != previousCreator) &&
                    (candidate.contentKey == null || candidate.contentKey != previousContentKey)
            }
            val creatorDiverse = remaining.indexOfFirst {
                it.creatorId == null || it.creatorId != previousCreator
            }
            val index = when {
                bestDiverse >= 0 -> bestDiverse
                creatorDiverse >= 0 -> creatorDiverse
                else -> 0
            }
            val chosen = remaining.removeAt(index)
            result += chosen
            previousCreator = chosen.creatorId
            previousContentKey = chosen.contentKey
        }
        return result
    }

    private fun primaryContentKey(video: SocialVideo, videoEntities: Set<String>): String? =
        video.categoryId?.takeIf { it.isNotBlank() }?.let { "category:$it" }
            ?: video.product?.categoryId?.takeIf { it.isNotBlank() }?.let { "category:$it" }
            ?: videoEntities.firstOrNull { it.startsWith("topic:") }
            ?: videoEntities.firstOrNull { it.startsWith("hashtag:") }
            ?: videoEntities.firstOrNull { it.startsWith("keyword:") }

    private fun stableExploration(videoId: String): Float {
        val bucket = (("$viewerKey:$videoId").hashCode().toLong() and 0x7fffffffL) % 1000L
        return (bucket / 1000f) * SignalConfig.EXPLORATION_TIE_BREAK
    }

    private fun watchedCount(videoId: String): Int = preferences.getInt(videoWatchKey(videoId), 0)
    private fun positiveKey(entity: String) = "$viewerKey:entity:$entity:positive"
    private fun negativeKey(entity: String) = "$viewerKey:entity:$entity:negative"
    private fun updatedKey(entity: String) = "$viewerKey:entity:$entity:updated"
    private fun videoWatchKey(videoId: String) = "$viewerKey:video:$videoId:watches"
    private fun videoSeenAtKey(videoId: String) = "$viewerKey:video:$videoId:last_seen"
    private fun videoLikedKey(videoId: String) = "$viewerKey:video:$videoId:liked"
    private fun videoNotInterestedKey(videoId: String) = "$viewerKey:video:$videoId:not_interested"
    private fun videoReplaySignalAtKey(videoId: String) = "$viewerKey:video:$videoId:replay_signal_at"
    private fun lastCreatorKey() = "$viewerKey:last_creator"

    private fun normalize(value: String): String = Normalizer
        .normalize(value.lowercase(Locale("pt", "BR")), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")

    private data class RankedVideo(
        val originalIndex: Int,
        val video: SocialVideo,
        val creatorId: String?,
        val contentKey: String?,
        val score: Float,
    )

    /**
     * Central AfiliShop coefficients. They are action/quality calibration only;
     * no category, keyword, hashtag, product or creator has a fixed weight.
     */
    internal object SignalConfig {
        const val AFFINITY_HALF_LIFE_DAYS = 30.0
        const val WATCH_COMPLETION = 0.70f
        const val MEANINGFUL_WATCH = 0.40f
        const val COMPLETED = 0.35f
        const val REPLAY = 0.16f
        const val QUICK_SKIP = 0.60f
        const val LIKE = 0.70f
        const val UNLIKE = -0.25f
        const val SAVE = 0.80f
        const val UNSAVE = -0.30f
        const val SHARE = 0.90f
        const val COMMENT = 0.55f
        const val PRODUCT_OPEN = 0.35f
        const val PROFILE_OPEN = 0.25f
        const val SEARCH = 0.50f
        const val NOT_INTERESTED = -1.00f

        const val AFFINITY_RANK = 2.40f
        const val PUBLIC_LIKE = 1.0
        const val PUBLIC_COMMENT = 1.2
        const val PUBLIC_SHARE = 1.4
        const val PUBLIC_SAVE = 1.3
        const val PUBLIC_ENGAGEMENT_RANK = 0.85
        const val VOLUME_TIE_BREAK = 0.025
        const val FRESHNESS_SCALE_HOURS = 48.0
        const val FRESHNESS_RANK = 0.70
        const val UNSEEN_DISCOVERY = 0.25f
        const val ALREADY_LIKED = 0.16f
        const val CREATOR_REPEAT_PENALTY = 0.55f
        const val NOT_INTERESTED_RANK_PENALTY = 8.0f
        const val REPETITION_PENALTY = 1.5f
        const val RECENT_EXPOSURE_PENALTY = 1.0f
        const val EXPLORATION_TIE_BREAK = 0.18f
    }

    private companion object {
        const val REPLAY_SIGNAL_COOLDOWN_MS = 10 * 60_000L
        const val MAX_EVIDENCE = 100f
        const val MAX_MATCHED_ENTITIES = 8
        const val MAX_HASHTAGS = 8
        const val MAX_KEYWORDS = 64
        val HASHTAG = Regex("#([\\p{L}\\p{N}_]{2,120})")
    }
}

private class ReplayPreferences {
    private val values = mutableMapOf<String, Any>()
    fun getInt(key: String, fallback: Int) = values[key] as? Int ?: fallback
    fun getLong(key: String, fallback: Long) = values[key] as? Long ?: fallback
    fun getFloat(key: String, fallback: Float) = values[key] as? Float ?: fallback
    fun getBoolean(key: String, fallback: Boolean) = values[key] as? Boolean ?: fallback
    fun getString(key: String, fallback: String?) = values[key] as? String ?: fallback
    fun edit() = Editor()
    inner class Editor {
        fun putInt(key: String, value: Int) = apply { values[key] = value }
        fun putLong(key: String, value: Long) = apply { values[key] = value }
        fun putFloat(key: String, value: Float) = apply { values[key] = value }
        fun putBoolean(key: String, value: Boolean) = apply { values[key] = value }
        fun putString(key: String, value: String) = apply { values[key] = value }
        fun apply() = Unit
    }
}
