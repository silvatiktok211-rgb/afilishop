package com.afilishop.app.data

import android.content.Context
import android.content.SharedPreferences
import com.afilishop.app.model.SocialVideo
import com.afilishop.app.model.audioKey
import com.afilishop.app.model.forAudioReuse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Account-scoped bookmarks on this device. No database or video-save side effects. */
class SavedAudioStore(context: Context, private val userId: String?) {
    private val prefs = context.applicationContext.getSharedPreferences("afilishop_saved_audio", Context.MODE_PRIVATE)
    private val key = "sounds:${userId.orEmpty()}"
    private val json = Json { ignoreUnknownKeys = true }
    suspend fun read(): List<SocialVideo> = withContext(Dispatchers.IO) {
        if (userId.isNullOrBlank()) emptyList() else json.decodeFromString<List<SocialVideo>>(prefs.getString(key, "[]") ?: "[]")
    }
    fun observe(): Flow<List<SocialVideo>> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, changed -> if (changed == key) trySend(Unit) }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        trySend(Unit)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.conflate().map { read() }.flowOn(Dispatchers.IO)

    suspend fun setSaved(video: SocialVideo, saved: Boolean) = withContext(Dispatchers.IO) {
        require(!userId.isNullOrBlank())
        lock.withLock {
            val current = read().filterNot { it.audioKey() == video.audioKey() }
            check(!saved || current.size < 100) { "Você já salvou 100 áudios. Remova um para salvar outro." }
            val next = if (saved) listOf(video.forAudioReuse()) + current else current
            check(prefs.edit().putString(key, json.encodeToString(next)).commit()) { "Não foi possível salvar o áudio neste aparelho." }
        }
    }
    companion object { private val lock = Mutex() }
}
