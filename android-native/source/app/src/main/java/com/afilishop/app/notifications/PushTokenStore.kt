package com.afilishop.app.notifications

import android.content.Context

/** Persiste o token FCM até que ele seja confirmado pelo backend da AfiliShop. */
object PushTokenStore {
    private const val PREFERENCES = "afilishop_push"
    private const val PENDING_TOKEN = "pending_token"
    private const val CURRENT_TOKEN = "current_token"
    private const val PERMISSION_REQUESTED = "permission_requested"
    private const val LAST_FIREBASE_TOKEN_FAILURE = "last_firebase_token_failure"
    private const val FIREBASE_RETRY_COOLDOWN_MS = 5 * 60 * 1000L

    fun pending(context: Context): String? =
        preferences(context).getString(PENDING_TOKEN, null)

    fun current(context: Context): String? =
        preferences(context).getString(CURRENT_TOKEN, null)

    fun savePending(context: Context, token: String) {
        if (token.isBlank()) return
        preferences(context).edit().putString(PENDING_TOKEN, token).apply()
    }

    fun markSynced(context: Context, token: String) {
        preferences(context).edit()
            .putString(CURRENT_TOKEN, token)
            .remove(PENDING_TOKEN)
            .apply()
    }

    fun permissionWasRequested(context: Context): Boolean =
        preferences(context).getBoolean(PERMISSION_REQUESTED, false)

    fun markPermissionRequested(context: Context) {
        preferences(context).edit().putBoolean(PERMISSION_REQUESTED, true).apply()
    }

    fun canRetryFirebaseToken(
        context: Context,
        now: Long = System.currentTimeMillis(),
    ): Boolean {
        val lastFailure = preferences(context).getLong(LAST_FIREBASE_TOKEN_FAILURE, 0L)
        return lastFailure == 0L || now - lastFailure >= FIREBASE_RETRY_COOLDOWN_MS
    }

    fun markFirebaseTokenFailure(context: Context) {
        preferences(context).edit()
            .putLong(LAST_FIREBASE_TOKEN_FAILURE, System.currentTimeMillis())
            .apply()
    }

    fun clearFirebaseTokenFailure(context: Context) {
        preferences(context).edit().remove(LAST_FIREBASE_TOKEN_FAILURE).apply()
    }

    fun clear(context: Context) {
        preferences(context).edit()
            .remove(PENDING_TOKEN)
            .remove(CURRENT_TOKEN)
            .remove(LAST_FIREBASE_TOKEN_FAILURE)
            .apply()
    }

    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
}
