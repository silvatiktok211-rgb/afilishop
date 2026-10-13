package com.afilishop.app.ui.theme

import android.os.Build
import android.view.View
import android.view.Window
import androidx.core.view.WindowCompat

/** The visible screen owns system bars; hidden startup routes must not override the splash. */
@Suppress("DEPRECATION")
fun applyAfiliSystemBars(window: Window, view: View, background: Int, darkIcons: Boolean) {
    // Android 15+ uses the screen background behind transparent system bars.
    // Older releases still need these colors for the separate system windows.
    window.statusBarColor = background
    window.navigationBarColor = background
    if (Build.VERSION.SDK_INT >= 28) window.navigationBarDividerColor = android.graphics.Color.TRANSPARENT
    if (Build.VERSION.SDK_INT >= 29) {
        window.isStatusBarContrastEnforced = false
        window.isNavigationBarContrastEnforced = false
    }
    WindowCompat.getInsetsController(window, view).apply {
        isAppearanceLightStatusBars = darkIcons
        isAppearanceLightNavigationBars = darkIcons
    }
}
