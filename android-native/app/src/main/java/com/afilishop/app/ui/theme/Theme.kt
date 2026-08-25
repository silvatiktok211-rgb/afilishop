package com.afilishop.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

object AfiliColors {
    val Orange = Color(0xFFFF6A00)
    val OrangePressed = Color(0xFFE85F00)
    val OrangeSoft = Color(0xFFFFE9DE)
    val Page = Color(0xFFFFFDF9)
    val Ink = Color(0xFF202126)
    val Muted = Color(0xFF6B6D76)
    val Border = Color(0xFFECE8E3)
    val Card = Color.White
}

private val LightColors = lightColorScheme(
    primary = AfiliColors.Orange,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE4D3),
    onPrimaryContainer = Color(0xFF5B2200),
    secondary = Color(0xFF765848),
    background = AfiliColors.Page,
    surface = AfiliColors.Card,
    onBackground = AfiliColors.Ink,
    onSurface = AfiliColors.Ink,
    outline = AfiliColors.Border,
    onSurfaceVariant = AfiliColors.Muted,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFA26E),
    onPrimary = Color(0xFF4A1700),
    primaryContainer = Color(0xFF7E3000),
    onPrimaryContainer = Color(0xFFFFDBCA),
    background = Color(0xFF17110E),
    surface = Color(0xFF241A16),
    onBackground = Color(0xFFF4DED2),
    onSurface = Color(0xFFF4DED2)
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
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = Typography().run {
            copy(
                headlineSmall = headlineSmall.copy(fontWeight = FontWeight.Bold),
                titleLarge = titleLarge.copy(fontWeight = FontWeight.Bold),
                titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
        },
        shapes = Shapes(
            extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
            small = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
            medium = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
            large = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
            extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(32.dp)
        ),
        content = content
    )
}
