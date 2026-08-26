package com.afilishop.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.afilishop.app.R

object AfiliColors {
    val Orange = Color(0xFFFF6A00)
    val OrangePressed = Color(0xFFE85F00)
    val OrangeSoft = Color(0xFFFFE9DE)
    val Page = Color(0xFFFFFDF9)
    val Ink = Color(0xFF202126)
    val Muted = Color(0xFF6B6D76)
    val Border = Color(0xFFECE8E3)
    val Card = Color.White
    val DarkPage = Color(0xFF100F0E)
    val DarkCard = Color(0xFF1C1A18)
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
    primary = AfiliColors.Orange,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF532400),
    onPrimaryContainer = Color(0xFFFFDDC9),
    secondary = Color(0xFFFFB27D),
    background = AfiliColors.DarkPage,
    surface = AfiliColors.DarkCard,
    onBackground = Color(0xFFF8EEE8),
    onSurface = Color(0xFFF8EEE8),
    outline = Color(0xFF48423E),
    onSurfaceVariant = Color(0xFFC8BDB6),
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
            extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(32.dp)
        ),
        content = content
    )
}
