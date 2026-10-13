package com.afilishop.app.data

/** Ranking chooses priority, not whether an already loaded item can be paged to. */
internal fun <T> preserveFeedCandidates(candidates: List<T>, prioritized: List<T>, id: (T) -> String): List<T> {
    val available = candidates.associateBy(id)
    val emitted = HashSet<String>()
    return buildList {
        for (item in prioritized + candidates) {
            val key = id(item)
            if (key in available && emitted.add(key)) add(available.getValue(key))
        }
    }
}

/** Keep both ends of an in-progress swipe fixed, even when a watch callback arrives late. */
internal fun protectedFeedPrefixSize(size: Int, current: Int, target: Int, settled: Int, callbackPage: Int): Int =
    (maxOf(current, target, settled, callbackPage) + 1).coerceIn(0, size)

internal data class FeedLoadTrigger(
    val page: Int,
    val size: Int,
    val refreshing: Boolean,
    val foreground: Boolean,
    val retry: Int,
) {
    fun needsPage(exhausted: Boolean, failed: Boolean): Boolean = foreground && !refreshing &&
        !exhausted && !failed && size > 0 && page >= (size - 8).coerceAtLeast(0)
}
