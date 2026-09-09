package com.afilishop.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoInteractionTrackerTest {
    @Test
    fun readsStartedBeforeOrDuringALikeCannotUndoIt() {
        val tracker = VideoInteractionTracker()
        val before = tracker.snapshot("user-a")
        val like = tracker.begin("video", "user-a", membership = true)
        val during = tracker.snapshot("user-a")
        assertFalse(tracker.canApply(before, "user-a"))
        assertFalse(tracker.canApply(during, "user-a"))

        assertTrue(tracker.finish(like, "user-a"))
        assertFalse(tracker.canApply(before, "user-a"))
        assertFalse(tracker.canApply(during, "user-a"))
        assertTrue(tracker.canApply(tracker.snapshot("user-a"), "user-a"))
    }

    @Test
    fun countsWaitForBothLikeAndSaveRegardlessOfCompletionOrder() {
        listOf(false, true).forEach { reverse ->
            val tracker = VideoInteractionTracker()
            val like = tracker.begin("video", "user-a", membership = true)
            val save = tracker.begin("video", "user-a", membership = true)
            val writes = if (reverse) listOf(save, like) else listOf(like, save)

            tracker.finish(writes.first(), "user-a")
            val partial = tracker.counts("video", "user-a")
            assertFalse(tracker.canApply(partial, "user-a"))
            tracker.finish(writes.last(), "user-a")
            assertFalse(tracker.canApply(partial, "user-a"))
            assertTrue(tracker.canApply(tracker.counts("video", "user-a"), "user-a"))
        }
    }

    @Test
    fun viewsAndSharesCannotOverwriteAPendingLikeCount() {
        val tracker = VideoInteractionTracker()
        val like = tracker.begin("video", "user-a", membership = true)
        val view = tracker.begin("video", "user-a", membership = false)
        tracker.finish(view, "user-a")
        assertFalse(tracker.canApply(tracker.counts("video", "user-a"), "user-a"))
        tracker.finish(like, "user-a")
        assertTrue(tracker.canApply(tracker.counts("video", "user-a"), "user-a"))
    }

    @Test
    fun failedWriteAlsoInvalidatesReadsBeforeRollback() {
        val tracker = VideoInteractionTracker()
        val save = tracker.begin("video", "user-a", membership = true)
        val snapshot = tracker.snapshot("user-a")
        val counts = tracker.counts("video", "user-a")
        // finish is used on both success and failure before publishing the result.
        tracker.finish(save, "user-a")
        assertFalse(tracker.canApply(snapshot, "user-a"))
        assertFalse(tracker.canApply(counts, "user-a"))
    }

    @Test
    fun signingOutAndBackIntoSameAccountRejectsPreviousRequests() {
        val tracker = VideoInteractionTracker()
        val oldWrite = tracker.begin("video", "user-a", membership = true)
        val oldSnapshot = tracker.snapshot("user-a")
        tracker.reset()
        val newWrite = tracker.begin("video", "user-a", membership = true)
        assertFalse(tracker.finish(oldWrite, "user-a"))
        assertFalse(tracker.canApply(oldSnapshot, "user-a"))
        assertFalse(tracker.canApply(tracker.counts("video", "user-a"), "user-a"))
        assertTrue(tracker.finish(newWrite, "user-a"))
        assertTrue(tracker.canApply(tracker.snapshot("user-a"), "user-a"))
    }

    @Test
    fun anotherAccountDoesNotInheritPendingWrites() {
        val tracker = VideoInteractionTracker()
        val oldWrite = tracker.begin("video", "user-a", membership = true)
        assertTrue(tracker.canApply(tracker.snapshot("user-b"), "user-b"))
        assertFalse(tracker.finish(oldWrite, "user-b"))
        assertFalse(tracker.finish(oldWrite, "user-a"))
    }

    @Test
    fun unrelatedVideosCanRefreshIndependently() {
        val tracker = VideoInteractionTracker()
        tracker.begin("first", "user-a", membership = true)
        assertTrue(tracker.canApply(tracker.counts("second", "user-a"), "user-a"))
    }
}
