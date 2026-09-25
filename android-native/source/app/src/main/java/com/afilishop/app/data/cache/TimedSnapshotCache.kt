package com.afilishop.app.data.cache

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Retains a display snapshot while sharing one refresh per key across repositories. */
internal class TimedSnapshotCache<K : Any, V : Any>(
    private val ttlMillis: Long,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private data class Entry<V>(val value: V, val updatedAt: Long)
    private val entries = mutableMapOf<K, Entry<V>>()
    private val revisions = mutableMapOf<K, Long>()
    private val locks = ConcurrentHashMap<K, Mutex>()

    @Synchronized
    fun get(key: K): V? = entries[key]?.value

    fun isFresh(key: K): Boolean = fresh(key) != null

    @Synchronized
    private fun fresh(key: K): V? = entries[key]?.let { entry ->
        val age = clock() - entry.updatedAt
        entry.value.takeIf { entry.updatedAt > 0 && age >= 0 && age < ttlMillis }
    }

    @Synchronized
    fun update(key: K, transform: (V) -> V) {
        revisions[key] = (revisions[key] ?: 0L) + 1L
        entries[key]?.let { entries[key] = it.copy(value = transform(it.value)) }
    }

    @Synchronized
    fun invalidate(key: K) {
        revisions[key] = (revisions[key] ?: 0L) + 1L
        entries[key]?.let { entries[key] = it.copy(updatedAt = 0L) }
    }

    @Synchronized
    fun clear(key: K) {
        revisions[key] = (revisions[key] ?: 0L) + 1L
        entries.remove(key)
    }

    suspend fun getOrLoad(key: K, forceRefresh: Boolean = false, fetch: suspend () -> V): V =
        locks.getOrPut(key) { Mutex() }.withLock {
            if (!forceRefresh) fresh(key)?.let { return@withLock it }
            val revision = synchronized(this) { revisions[key] ?: 0L }
            val loaded = fetch()
            synchronized(this) {
                if ((revisions[key] ?: 0L) == revision) {
                    entries[key] = Entry(loaded, clock())
                    loaded
                } else {
                    // A confirmed edit or account removal wins over an older request.
                    entries[key]?.value ?: loaded
                }
            }
        }
}
