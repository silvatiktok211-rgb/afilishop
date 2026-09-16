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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.afilishop.app.R

object AfiliColors {
    val Orange = Color(0xFFFF6A00)
    val OrangePressed = Color(0xFFE85F00)
    val OrangeSoft = Color(0xFFFFE9DE)
    val Page = Color.White
    val Ink = Color(0xFF111111)
    val Muted = Color(0xFF6B6B6B)
    val Border = Color(0xFFE8E8E8)
    val Card = Color.White
    val DarkPage = Color.Black
    val DarkCard = Color.Black
}

private val Poppins = FontFamily(
    Font(R.font.poppins_regular, FontWeight.Normal),
    Font(R.font.poppins_semibold, FontWeight.SemiBold),
    Font(R.font.poppins_black, FontWeight.Black),
)

private val Inter = FontFamily(
    Font(R.font.inter_variable, FontWeight.Normal),
)

private val LightColors = lightColorScheme(
    primary = AfiliColors.Orange,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE9DD),
    onPrimaryContainer = Color(0xFF5B2200),
    secondary = Color(0xFF6C5144),
    background = Color.White,
    surface = Color.White,
    surfaceVariant = Color(0xFFF5F5F5),
    onBackground = AfiliColors.Ink,
    onSurface = AfiliColors.Ink,
    outline = AfiliColors.Border,
    onSurfaceVariant = AfiliColors.Muted,
)

private val DarkColors = darkColorScheme(
    primary = AfiliColors.Orange,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF3A1900),
    onPrimaryContainer = Color(0xFFFFDDC9),
    secondary = Color(0xFFFFB27D),
    background = Color.Black,
    surface = Color.Black,
    surfaceVariant = Color(0xFF151515),
    onBackground = Color.White,
    onSurface = Color.White,
    outline = Color(0xFF2B2B2B),
    onSurfaceVariant = Color(0xFFB8B8B8),
)

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

@Composable
fun AfiliShopTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context as? Activity ?: return@SideEffect
            val window = activity.window
            val systemBarColor = if (dark) Color.Black else Color.White
            window.statusBarColor = systemBarColor.toArgb()
            window.navigationBarColor = systemBarColor.toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }

    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = Typography().run {
            copy(
                displayLarge = displayLarge.copy(fontFamily = Poppins, fontWeight = FontWeight.Black),
                displayMedium = displayMedium.copy(fontFamily = Poppins, fontWeight = FontWeight.Black),
                displaySmall = displaySmall.copy(fontFamily = Poppins, fontWeight = FontWeight.Black),
                headlineLarge = headlineLarge.copy(fontFamily = Poppins, fontWeight = FontWeight.Black),
                headlineMedium = headlineMedium.copy(fontFamily = Poppins, fontWeight = FontWeight.Black),
                headlineSmall = headlineSmall.copy(fontFamily = Poppins, fontWeight = FontWeight.Black),
                titleLarge = titleLarge.copy(fontFamily = Poppins, fontWeight = FontWeight.Black),
                titleMedium = titleMedium.copy(fontFamily = Poppins, fontWeight = FontWeight.SemiBold),
                titleSmall = titleSmall.copy(fontFamily = Poppins, fontWeight = FontWeight.SemiBold),
                bodyLarge = bodyLarge.copy(fontFamily = Inter),
                bodyMedium = bodyMedium.copy(fontFamily = Inter),
                bodySmall = bodySmall.copy(fontFamily = Inter),
                labelLarge = labelLarge.copy(fontFamily = Inter, fontWeight = FontWeight.SemiBold),
                labelMedium = labelMedium.copy(fontFamily = Inter, fontWeight = FontWeight.SemiBold),
                labelSmall = labelSmall.copy(fontFamily = Inter),
            )
        },
        shapes = Shapes(
            extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
            small = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
            medium = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
            large = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
            extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(32.dp),
        ),
        content = content,
    )
}
