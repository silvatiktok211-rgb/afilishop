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
    val Page = Color(0xFFFCFCFC)
    val Ink = Color(0xFF111111)
    val Muted = Color(0xFF6B6B6B)
    val Border = Color(0xFFE8E8E8)
    val Card = Color.White
    val DarkPage = Color(0xFF050505)
    val DarkCard = Color(0xFF101010)
    val DarkRaised = Color(0xFF181818)
    val DarkBorder = Color(0xFF2B2B2B)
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
)

private val DarkColors = darkColorScheme(
    primary = AfiliColors.Orange,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF341803),
    onPrimaryContainer = Color(0xFFFFD8BF),
    secondary = AfiliColors.Gold,
    onSecondary = Color(0xFF201400),
    secondaryContainer = Color(0xFF3A2905),
    onSecondaryContainer = Color(0xFFFFE7A6),
    background = AfiliColors.DarkPage,
    surface = AfiliColors.DarkCard,
    surfaceVariant = AfiliColors.DarkRaised,
    onBackground = Color(0xFFF7F7F7),
    onSurface = Color.White,
    outline = AfiliColors.DarkBorder,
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
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val compact = screenWidthDp <= 360
    val expanded = screenWidthDp >= 600
    val base = Typography()
    val responsiveTypography = base.copy(
        displayLarge = base.displayLarge.copy(
            fontFamily = Poppins,
            fontWeight = FontWeight.Black,
            fontSize = when { compact -> 36.sp; expanded -> 48.sp; else -> 42.sp },
        ),
        displayMedium = base.displayMedium.copy(
            fontFamily = Poppins,
            fontWeight = FontWeight.Black,
            fontSize = when { compact -> 32.sp; expanded -> 44.sp; else -> 38.sp },
        ),
        displaySmall = base.displaySmall.copy(
            fontFamily = Poppins,
            fontWeight = FontWeight.Black,
            fontSize = when { compact -> 28.sp; expanded -> 40.sp; else -> 34.sp },
        ),
        headlineLarge = base.headlineLarge.copy(
            fontFamily = Poppins,
            fontWeight = FontWeight.Black,
            fontSize = when { compact -> 28.sp; expanded -> 36.sp; else -> 32.sp },
        ),
        headlineMedium = base.headlineMedium.copy(
            fontFamily = Poppins,
            fontWeight = FontWeight.Black,
            fontSize = when { compact -> 24.sp; expanded -> 32.sp; else -> 28.sp },
        ),
        headlineSmall = base.headlineSmall.copy(
            fontFamily = Poppins,
            fontWeight = FontWeight.Black,
            fontSize = when { compact -> 21.sp; expanded -> 28.sp; else -> 24.sp },
        ),
        titleLarge = base.titleLarge.copy(
            fontFamily = Poppins,
            fontWeight = FontWeight.Black,
            fontSize = when { compact -> 20.sp; expanded -> 24.sp; else -> 22.sp },
        ),
        titleMedium = base.titleMedium.copy(
            fontFamily = Poppins,
            fontWeight = FontWeight.SemiBold,
            fontSize = when { compact -> 16.sp; expanded -> 18.sp; else -> 17.sp },
        ),
        titleSmall = base.titleSmall.copy(
            fontFamily = Poppins,
            fontWeight = FontWeight.SemiBold,
            fontSize = when { compact -> 14.sp; expanded -> 16.sp; else -> 15.sp },
        ),
        bodyLarge = base.bodyLarge.copy(
            fontFamily = Inter,
            fontSize = when { compact -> 15.sp; expanded -> 18.sp; else -> 16.sp },
        ),
        bodyMedium = base.bodyMedium.copy(
            fontFamily = Inter,
            fontSize = when { compact -> 13.sp; expanded -> 16.sp; else -> 14.sp },
        ),
        bodySmall = base.bodySmall.copy(
            fontFamily = Inter,
            fontSize = when { compact -> 11.sp; expanded -> 14.sp; else -> 12.sp },
        ),
        labelLarge = base.labelLarge.copy(
            fontFamily = Inter,
            fontWeight = FontWeight.SemiBold,
            fontSize = when { compact -> 13.sp; expanded -> 15.sp; else -> 14.sp },
        ),
        labelMedium = base.labelMedium.copy(
            fontFamily = Inter,
            fontWeight = FontWeight.SemiBold,
            fontSize = when { compact -> 11.sp; expanded -> 13.sp; else -> 12.sp },
        ),
        labelSmall = base.labelSmall.copy(
            fontFamily = Inter,
            fontSize = when { compact -> 10.sp; expanded -> 12.sp; else -> 11.sp },
        ),
    )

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
        colorScheme = if (dark) DarkColors else LightColors,
        typography = responsiveTypography,
        shapes = Shapes(
            extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(9.dp),
            small = androidx.compose.foundation.shape.RoundedCornerShape(13.dp),
            medium = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
            large = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
            extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(30.dp),
        ),
        content = content,
    )
}
