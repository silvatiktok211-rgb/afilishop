package com.afilishop.app.data.cache

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.publicCacheMetadataStore by preferencesDataStore(
    name = "afilishop_public_cache_metadata",
)

enum class PublicCacheKind(
    val storageKey: String,
    val ttlMillis: Long,
) {
    PRODUCTS("products", 5 * 60_000L),
    CATEGORIES("categories", 60 * 60_000L),
    BANNERS("banners", 30 * 60_000L),
    VIDEOS("videos", 5 * 60_000L),
}

class PublicCacheMetadataStore(
    private val context: Context,
) {
    private fun updatedAtKey(kind: PublicCacheKind) =
        longPreferencesKey("updated_at_${kind.storageKey}")

    suspend fun updatedAt(kind: PublicCacheKind): Long =
        context.publicCacheMetadataStore.data.first()[updatedAtKey(kind)] ?: 0L

    suspend fun markUpdated(kind: PublicCacheKind, timestampMillis: Long) {
        context.publicCacheMetadataStore.edit { preferences ->
            preferences[updatedAtKey(kind)] = timestampMillis
        }
    }

    suspend fun invalidate(kind: PublicCacheKind) {
        context.publicCacheMetadataStore.edit { preferences ->
            preferences.remove(updatedAtKey(kind))
        }
    }

    /** Check timestamps without loading and decoding entire cached tables. */
    suspend fun needsRefresh(vararg kinds: PublicCacheKind): Boolean {
        val preferences = context.publicCacheMetadataStore.data.first()
        val now = System.currentTimeMillis()
        return kinds.any { kind ->
            val updatedAt = preferences[updatedAtKey(kind)] ?: 0L
            updatedAt <= 0L || now < updatedAt || now - updatedAt >= kind.ttlMillis
        }
    }

    suspend fun isFresh(
        kind: PublicCacheKind,
        nowMillis: Long = System.currentTimeMillis(),
    ): Boolean {
        val timestamp = updatedAt(kind)
        return timestamp > 0L &&
            nowMillis >= timestamp &&
            nowMillis - timestamp < kind.ttlMillis
    }
}
