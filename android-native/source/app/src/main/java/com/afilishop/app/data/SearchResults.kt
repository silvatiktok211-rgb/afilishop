package com.afilishop.app.data

import java.util.Locale
import kotlinx.coroutines.CancellationException

/** Keeps only a bounded set of matching-query snapshots, including valid empty results. */
internal class SearchSnapshotCache<T>(
    private val capacity: Int = 24,
    private val freshnessMillis: Long = 30_000L,
    private val clock: () -> Long = { System.nanoTime() / 1_000_000L },
) {
    init { require(capacity > 0) }
    private data class Key(val query: String, val category: String?, val limit: Int)
    private data class Entry<T>(val items: List<T>, val savedAt: Long)
    private val entries = LinkedHashMap<Key, Entry<T>>(capacity, 0.75f, true)
    private fun key(query: String, category: String?, limit: Int) =
        Key(query.trim().lowercase(Locale.ROOT), category?.takeIf { it.isNotBlank() }, limit)

    @Synchronized
    fun get(query: String, category: String?, limit: Int = 1_000): List<T>? =
        entries[key(query, category, limit)]?.items

    @Synchronized
    fun fresh(query: String, category: String?, limit: Int = 1_000): List<T>? =
        entries[key(query, category, limit)]?.let { entry ->
            entry.items.takeIf { clock() - entry.savedAt in 0 until freshnessMillis }
        }

    @Synchronized
    fun put(query: String, category: String?, limit: Int, items: List<T>) {
        entries[key(query, category, limit)] = Entry(items.toList(), clock())
        while (entries.size > capacity) entries.remove(entries.keys.first())
    }
}

/** Null means unavailable; an empty successful response is authoritative. */
internal suspend fun <T> resolveSearchResults(
    primary: suspend () -> List<T>?,
    fallback: suspend () -> List<T>?,
    cached: List<T>,
    onFresh: (List<T>) -> Unit = {},
): List<T> {
    suspend fun attempt(load: suspend () -> List<T>?): List<T>? = try {
        load()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }
    val fresh = attempt(primary) ?: attempt(fallback)
    return if (fresh != null) fresh.also(onFresh) else cached
}
