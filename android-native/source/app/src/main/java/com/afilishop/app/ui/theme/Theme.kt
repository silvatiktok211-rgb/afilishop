package com.afilishop.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.afilishop.app.R

object AfiliColors {
    val Orange = Color(0xFFFF6A00)
    val OrangePressed = Color(0xFFE85F00)
    val OrangeSoft = Color(0xFFFFE9DE)
    val Gold = Color(0xFFFFB000)
    val Page = Color(0xFFF7F8FA)
    val Ink = Color(0xFF111111)
    val Muted = Color(0xFF6B6B6B)
    val Border = Color(0xFFE8E8E8)
    val Card = Color.White
    val DarkPage = Color(0xFF0B0D10)
    val DarkCard = Color(0xFF14171C)
    val DarkRaised = Color(0xFF1D2128)
    val DarkBorder = Color(0xFF343941)
}

// The variable Inter resource is kept local; no font/network dependency on startup.
private val Inter = FontFamily(Font(R.font.inter_variable, FontWeight.Normal))

private val LightColors = lightColorScheme(
    primary = AfiliColors.Orange,
    onPrimary = Color(0xFF24160C),
    primaryContainer = Color(0xFFFFE9DD),
    onPrimaryContainer = Color(0xFF5B2200),
    secondary = Color(0xFF8A5B00),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFF1CF),
    onSecondaryContainer = Color(0xFF4A3000),
    background = AfiliColors.Page,
    surface = Color.White,
    surfaceVariant = Color(0xFFF4F4F4),
    onBackground = AfiliColors.Ink,
    onSurface = AfiliColors.Ink,
    outline = AfiliColors.Border,
    onSurfaceVariant = AfiliColors.Muted,
    outlineVariant = Color(0xFFE5E7EB),
    surfaceTint = Color.Transparent,
    surfaceDim = Color(0xFFF0F1F3),
    surfaceBright = Color.White,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFAFAFC),
    surfaceContainer = Color(0xFFF5F6F8),
    surfaceContainerHigh = Color(0xFFF0F1F3),
    surfaceContainerHighest = Color(0xFFE9EBEF),
    tertiary = Color(0xFF986000),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFF1CF),
    onTertiaryContainer = Color(0xFF4A3000),
)

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

@Composable
fun AfiliShopTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val compact = screenWidthDp <= 360
    val expanded = screenWidthDp >= 600
    val responsiveTypography = remember(compact, expanded) {
        fun text(size: Int, height: Int, weight: FontWeight = FontWeight.Normal) = TextStyle(
            fontFamily = Inter, fontWeight = weight, fontSize = size.sp,
            lineHeight = height.sp, letterSpacing = 0.sp,
        )
        Typography(
            displayLarge = text(if (compact) 36 else if (expanded) 46 else 40, 50, FontWeight.Bold),
            displayMedium = text(if (compact) 32 else 36, 44, FontWeight.Bold),
            displaySmall = text(if (compact) 28 else 32, 40, FontWeight.Bold),
            headlineLarge = text(if (compact) 26 else 30, 38, FontWeight.SemiBold),
            headlineMedium = text(if (compact) 24 else 26, 34, FontWeight.SemiBold),
            headlineSmall = text(if (compact) 21 else 23, 30, FontWeight.SemiBold),
            titleLarge = text(if (compact) 20 else 22, 28, FontWeight.SemiBold),
            titleMedium = text(16, 23, FontWeight.SemiBold),
            titleSmall = text(14, 20, FontWeight.Medium),
            bodyLarge = text(16, 24),
            bodyMedium = text(14, 21),
            bodySmall = text(12, 18),
            labelLarge = text(14, 20, FontWeight.SemiBold),
            labelMedium = text(12, 18, FontWeight.Medium),
            labelSmall = text(11, 16, FontWeight.Medium),
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context as? Activity ?: return@SideEffect
            val window = activity.window
            val systemBarColor = if (dark) AfiliColors.DarkPage else AfiliColors.Page
            @Suppress("DEPRECATION")
            run { window.statusBarColor = systemBarColor.toArgb() }
            @Suppress("DEPRECATION")
            run { window.navigationBarColor = systemBarColor.toArgb() }
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }

    MaterialTheme(
        colorScheme = if (dark) AfiliRouteDarkColors else LightColors,
        typography = responsiveTypography,
        shapes = Shapes(
            extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
            small = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
            medium = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
            large = androidx.compose.foundation.shape.RoundedCornerShape(22.dp),
            extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
        ),
        content = content,
    )
}

