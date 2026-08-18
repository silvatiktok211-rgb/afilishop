package com.afilishop.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.afilishop.app.model.AuthSession
import com.afilishop.app.model.AuthUser
import kotlinx.coroutines.flow.first

private val Context.afiliShopSessionStore by preferencesDataStore(name = "afilishop_session")

class SessionStore(private val context: Context) {
    private object Keys {
        val accessToken = stringPreferencesKey("access_token")
        val refreshToken = stringPreferencesKey("refresh_token")
        val userId = stringPreferencesKey("user_id")
        val email = stringPreferencesKey("email")
    }

    suspend fun read(): AuthSession? {
        val preferences = context.afiliShopSessionStore.data.first()
        val accessToken = preferences[Keys.accessToken] ?: return null
        val userId = preferences[Keys.userId]
        return AuthSession(
            accessToken = accessToken,
            refreshToken = preferences[Keys.refreshToken],
            user = userId?.let { AuthUser(it, preferences[Keys.email]) },
        )
    }

    suspend fun write(session: AuthSession) {
        context.afiliShopSessionStore.edit { preferences ->
            preferences[Keys.accessToken] = session.accessToken
            session.refreshToken?.let { preferences[Keys.refreshToken] = it }
            session.user?.let {
                preferences[Keys.userId] = it.id
                it.email?.let { email -> preferences[Keys.email] = email }
            }
        }
    }

    suspend fun clear() {
        context.afiliShopSessionStore.edit { it.clear() }
    }
}
