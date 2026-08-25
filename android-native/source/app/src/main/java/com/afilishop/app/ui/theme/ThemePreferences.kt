package com.afilishop.app.ui.theme

import android.content.Context

class ThemePreferences(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        FILE_NAME,
        Context.MODE_PRIVATE,
    )

    fun read(): ThemeMode {
        val stored = preferences.getString(KEY_MODE, ThemeMode.SYSTEM.name)
            ?: ThemeMode.SYSTEM.name
        return runCatching { ThemeMode.valueOf(stored) }
            .getOrDefault(ThemeMode.SYSTEM)
    }

    fun save(mode: ThemeMode) {
        preferences.edit().putString(KEY_MODE, mode.name).apply()
    }

    private companion object {
        const val FILE_NAME = "afilishop_appearance"
        const val KEY_MODE = "theme_mode"
    }
}
