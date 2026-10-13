package com.afilishop.app.data

import com.afilishop.app.model.LiveRoom
import kotlin.random.Random
import kotlinx.serialization.Serializable

@Serializable
internal data class FeedLiveSlot(val videosBefore: Int, val room: LiveRoom)

@Serializable
internal data class FeedLiveQueue(
    val slots: List<FeedLiveSlot> = emptyList(),
    val selectedRoomIds: Set<String> = emptySet(),
)

internal sealed interface FeedPage {
    val key: String
    data class Video(val id: String, val videoIndex: Int) : FeedPage {
        override val key: String get() = "video:$id"
    }
    data class Live(val slot: FeedLiveSlot) : FeedPage {
        override val key: String get() = "live:${slot.room.id}"
    }
}

/** Live cards never consume a video offset or change the recommendation queue. */
internal fun feedPages(videoIds: List<String>, slots: List<FeedLiveSlot>): List<FeedPage> {
    val byPosition = slots.associateBy { it.videosBefore }
    return buildList {
        videoIds.forEachIndexed { index, id ->
            add(FeedPage.Video(id, index))
            byPosition[index + 1]?.let { add(FeedPage.Live(it)) }
        }
    }
}

internal fun feedVideoIndex(pages: List<FeedPage>, page: Int): Int = when (val item = pages.getOrNull(page)) {
    is FeedPage.Video -> item.videoIndex
    is FeedPage.Live -> item.slot.videosBefore - 1
    null -> -1
}

/** Protect both ends of a swipe; a live becoming available cannot shift the current video. */
internal fun protectedFeedVideoCount(pages: List<FeedPage>, vararg positions: Int): Int =
    positions.maxOfOrNull { feedVideoIndex(pages, it) + 1 } ?: 0

internal fun reconcileFeedLives(
    previous: FeedLiveQueue,
    rooms: List<LiveRoom>,
    videoCount: Int,
    protectedVideos: Int,
    viewerId: String?,
    seed: Int,
    excludedHosts: Set<String> = emptySet(),
): FeedLiveQueue {
    val available = rooms.filter {
        it.isLive && it.id.isNotBlank() && !it.hostId.isNullOrBlank() &&
            it.hostId != viewerId && it.hostId !in excludedHosts
    }.distinctBy { it.id }.associateBy { it.id }
    val selected = previous.selectedRoomIds.toMutableSet()
    val slots = previous.slots.filter { it.videosBefore <= videoCount }.mapNotNull { slot ->
        val fresh = available[slot.room.id]
        when {
            fresh != null -> slot.copy(room = fresh)
            slot.videosBefore <= protectedVideos -> slot.copy(room = slot.room.copy(isLive = false))
            else -> null
        }
    }.toMutableList()
    val occupied = slots.mapTo(HashSet()) { it.videosBefore }
    // Stable per visit, not per recomposition or viewer-count update.
    val candidates = available.values.filter { it.id !in selected }
        .sortedBy { it.id }.shuffled(Random(seed)).iterator()
    for (position in 5..videoCount step 6) {
        if (position <= protectedVideos || position in occupied) continue
        if (!candidates.hasNext()) break
        val room = candidates.next()
        slots += FeedLiveSlot(position, room)
        selected += room.id
    }
    return FeedLiveQueue(slots.sortedBy { it.videosBefore }, selected)
}
