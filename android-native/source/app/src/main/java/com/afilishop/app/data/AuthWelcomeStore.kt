package com.afilishop.app.data

import android.content.Context
import com.afilishop.app.auth.AuthWelcomeHistory
import com.afilishop.app.auth.authAccountFingerprint

/** UI history survives logout; no password, token, or readable email is stored here. */
internal class AuthWelcomeStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "afilishop_auth_welcome", Context.MODE_PRIVATE,
    )

    fun read(): AuthWelcomeHistory = AuthWelcomeHistory(
        hasCompletedSignIn = preferences.getBoolean("completed_sign_in", false),
        accountFingerprints = preferences.getStringSet("accounts", emptySet()).orEmpty().toSet(),
    )

    fun recordSuccessfulSession(email: String?) {
        synchronized(lock) {
            val history = read()
            val known = history.accountFingerprints
            val next = if (email.isNullOrBlank()) known else known + authAccountFingerprint(email)
            if (history.hasCompletedSignIn && next == known) return
            preferences.edit().putBoolean("completed_sign_in", true)
                .putStringSet("accounts", next).apply()
        }
    }

    private companion object { val lock = Any() }
}
