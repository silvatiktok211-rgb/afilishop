package com.afilishop.app.data

import com.afilishop.app.model.LiveRoom
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class FeedLiveQueueTest {
    private val videos = (0 until 40).map { "video-$it" }
    private fun room(id: String) = LiveRoom(id, hostId = "host-$id", isLive = true, viewerCount = 15)
    private val rooms = (0 until 12).map { room("room-$it") }
    private fun queue(rooms: List<LiveRoom> = this.rooms, count: Int = 40, protected: Int = 1,
        previous: FeedLiveQueue = FeedLiveQueue(), seed: Int = 71) =
        reconcileFeedLives(previous, rooms, count, protected, "viewer", seed)

    @Test fun interleavesSpacedUniqueLivesWithoutLosingOrReorderingVideos() {
        val result = queue()
        val pages = feedPages(videos, result.slots)
        assertEquals(listOf(5, 11, 17, 23, 29, 35), result.slots.map { it.videosBefore })
        assertEquals(videos, pages.filterIsInstance<FeedPage.Video>().map { it.id })
        assertEquals(pages.size, pages.map { it.key }.distinct().size)
        assertEquals(6, result.slots.map { it.room.id }.distinct().size)
    }

    @Test fun doesNotRecommendEndedOwnMissingHostOrExcludedHostRooms() {
        val result = reconcileFeedLives(FeedLiveQueue(), listOf(
            room("ended").copy(isLive = false), room("own").copy(hostId = "viewer"),
            room("unknown").copy(hostId = null), room("blocked"),
        ), 40, 1, "viewer", 1, setOf("host-blocked"))
        assertTrue(result.slots.isEmpty())
        assertEquals(videos.size, feedPages(videos, result.slots).size)
    }

    @Test fun oneRoomAppearsOnlyOnceEvenAfterMoreVideosLoad() {
        val first = queue(listOf(room("one")), count = 12)
        val expanded = queue(listOf(room("one")), count = 40, previous = first)
        assertEquals(1, expanded.slots.size)
        assertEquals(first.slots, expanded.slots)
    }

    @Test fun lateDiscoveryNeverInsertsBehindOrInsideTheProtectedSwipe() {
        val pages = feedPages(videos, emptyList())
        val protected = protectedFeedVideoCount(pages, 7, 8, 7)
        val result = queue(protected = protected)
        assertEquals(9, protected)
        assertEquals(11, result.slots.first().videosBefore)
        assertEquals(pages.take(9), feedPages(videos, result.slots).take(9))
    }

    @Test fun endedCurrentCardKeepsItsPositionButLosesLiveStateAndFutureEndedCardsDisappear() {
        val first = queue()
        val result = queue(emptyList(), protected = 5, previous = first)
        assertEquals(1, result.slots.size)
        assertFalse(result.slots.single().room.isLive)
        assertEquals(feedPages(videos, first.slots).take(6).map { it.key },
            feedPages(videos, result.slots).take(6).map { it.key })
    }

    @Test fun viewerCountRefreshDoesNotReshuffleExistingCards() {
        val first = queue()
        val result = queue(rooms.map { it.copy(viewerCount = 27) }.reversed(), previous = first)
        assertEquals(first.slots.map { it.room.id }, result.slots.map { it.room.id })
        assertTrue(result.slots.all { it.room.viewerCount == 27 })
    }

    @Test fun mappingUsesOrganicOffsetsForPaginationAndProtectsTheVideoAfterALive() {
        val pages = feedPages(videos, queue().slots)
        assertEquals(4, feedVideoIndex(pages, 5)) // first live, after five videos
        assertEquals(5, feedVideoIndex(pages, 6)) // next organic video
        assertEquals(6, protectedFeedVideoCount(pages, 5, 6, 5))
        assertEquals(39, feedVideoIndex(pages, pages.lastIndex))
        assertTrue(FeedLoadTrigger(feedVideoIndex(pages, pages.lastIndex), videos.size,
            false, true, 0).needsPage(exhausted = false, failed = false))
    }

    @Test fun emptyOrShortVideoFeedsDoNotCreateBlankOrLeadingLivePages() {
        assertTrue(queue(count = 0).slots.isEmpty())
        assertTrue(queue(count = 4).slots.isEmpty())
        assertTrue(feedPages(emptyList(), queue().slots).isEmpty())
    }

    @Test fun orderVariesAcrossVisitsButNotAcrossIdenticalRefreshes() {
        assertEquals(queue(seed = 1), queue(seed = 1))
        assertNotEquals(queue(seed = 1).slots, queue(seed = 99).slots)
    }

    @Test fun savedQueueRestoresTheSameKeysWhenReturningFromTheRoom() {
        val original = queue()
        val encoded = Json.encodeToString(FeedLiveQueue.serializer(), original)
        val restored = Json.decodeFromString(FeedLiveQueue.serializer(), encoded)
        assertEquals(original, restored)
        assertEquals(feedPages(videos, original.slots), feedPages(videos, restored.slots))
    }

    @Test fun newRoomsCanFillFutureSlotsWithoutRepeatingAlreadySelectedRooms() {
        val first = queue(rooms.take(1), count = 12)
        val expanded = queue(rooms, count = 40, protected = 8, previous = first)
        assertEquals(first.slots.first(), expanded.slots.first())
        assertEquals(6, expanded.slots.size)
        assertEquals(expanded.slots.size, expanded.slots.map { it.room.id }.distinct().size)
    }
}
