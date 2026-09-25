package com.afilishop.app.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first

private val Context.accountPreferenceSnapshots by preferencesDataStore("afilishop_account_preferences")

/** Only three UI preferences, keyed by account. No profile, phone, token or block list. */
internal class AccountPreferencesStore(private val context: Context) {
    suspend fun read(userId: String): AccountSettingsSnapshot? {
        val preferences = context.accountPreferenceSnapshots.data.catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }.first()
        val activity = preferences[booleanPreferencesKey("$userId.activity")] ?: return null
        val promo = preferences[booleanPreferencesKey("$userId.promo")] ?: return null
        val prices = preferences[booleanPreferencesKey("$userId.prices")] ?: return null
        return AccountSettingsSnapshot(
            activityStatusEnabled = activity, allowPromo = promo, allowPriceAlerts = prices,
        )
    }

    suspend fun write(userId: String, snapshot: AccountSettingsSnapshot) {
        context.accountPreferenceSnapshots.edit {
            it[booleanPreferencesKey("$userId.activity")] = snapshot.activityStatusEnabled
            it[booleanPreferencesKey("$userId.promo")] = snapshot.allowPromo
            it[booleanPreferencesKey("$userId.prices")] = snapshot.allowPriceAlerts
        }
    }

    suspend fun clear(userId: String) {
        context.accountPreferenceSnapshots.edit {
            it.remove(booleanPreferencesKey("$userId.activity"))
            it.remove(booleanPreferencesKey("$userId.promo"))
            it.remove(booleanPreferencesKey("$userId.prices"))
        }
    }
}
