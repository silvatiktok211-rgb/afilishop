package com.afilishop.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore

private val Context.profileCoverAudioVisits by preferencesDataStore(name = "profile_cover_audio_visits")

/** Anonymous visitors have no account identifier: remember their visit on this installation. */
internal class ProfileCoverAudioVisits(private val store: DataStore<Preferences>) {
    constructor(context: Context) : this(context.profileCoverAudioVisits)
    suspend fun claimAnonymous(ownerId: String): Boolean {
        if (ownerId != PROFILE_COVER_AUDIO_OWNER) return false
        val key = booleanPreferencesKey("anonymous:$ownerId")
        var claimed = false
        store.edit { preferences ->
            if (preferences[key] != true) {
                preferences[key] = true
                claimed = true
            }
        }
        return claimed
    }
}
