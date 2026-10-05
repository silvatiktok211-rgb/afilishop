package com.afilishop.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.afilishop.app.R

// TikTok Sans, SIL OFL 1.1. Local static faces keep profile rendering offline.
// Source: google/fonts blob a5ec72a2a33c4694b0affba85325e51f115f7ba7.
// Instanced at opsz=16, wdth=100, slnt=0 and the four weights below.
private val ProfileFont = FontFamily(
    Font(R.font.tiktok_sans_regular, FontWeight.Normal),
    Font(R.font.tiktok_sans_medium, FontWeight.Medium),
    Font(R.font.tiktok_sans_semibold, FontWeight.SemiBold),
    Font(R.font.tiktok_sans_bold, FontWeight.Bold),
)

internal fun profileTypography(compact: Boolean, wide: Boolean): Typography {
    val base = Typography()
    val nameSize = when { compact -> 20.sp; wide -> 24.sp; else -> 21.sp }
    return base.copy(
        displayLarge = base.displayLarge.copy(fontFamily = ProfileFont),
        displayMedium = base.displayMedium.copy(fontFamily = ProfileFont),
        displaySmall = base.displaySmall.copy(fontFamily = ProfileFont),
        headlineLarge = base.headlineLarge.copy(fontFamily = ProfileFont, fontWeight = FontWeight.SemiBold),
        headlineMedium = base.headlineMedium.copy(fontFamily = ProfileFont, fontWeight = FontWeight.SemiBold),
        headlineSmall = base.headlineSmall.copy(fontFamily = ProfileFont, fontWeight = FontWeight.SemiBold),
        titleLarge = base.titleLarge.copy(
            fontFamily = ProfileFont, fontWeight = FontWeight.SemiBold,
            fontSize = nameSize, lineHeight = nameSize * 1.25f, letterSpacing = 0.sp,
        ),
        titleMedium = base.titleMedium.copy(
            fontFamily = ProfileFont, fontWeight = FontWeight.SemiBold,
            fontSize = if (compact) 18.sp else 20.sp, lineHeight = 25.sp, letterSpacing = 0.sp,
        ),
        titleSmall = base.titleSmall.copy(fontFamily = ProfileFont, fontWeight = FontWeight.Medium, fontSize = 15.sp),
        bodyLarge = base.bodyLarge.copy(fontFamily = ProfileFont, fontSize = 15.sp, lineHeight = 21.sp, letterSpacing = 0.sp),
        bodyMedium = base.bodyMedium.copy(fontFamily = ProfileFont, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.sp),
        bodySmall = base.bodySmall.copy(fontFamily = ProfileFont, fontSize = 12.sp, lineHeight = 17.sp, letterSpacing = 0.sp),
        labelLarge = base.labelLarge.copy(fontFamily = ProfileFont, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, letterSpacing = 0.sp),
        labelMedium = base.labelMedium.copy(fontFamily = ProfileFont, fontWeight = FontWeight.Medium, fontSize = 12.sp, letterSpacing = 0.sp),
        labelSmall = base.labelSmall.copy(fontFamily = ProfileFont, fontWeight = FontWeight.Normal, fontSize = 11.sp, lineHeight = 15.sp, letterSpacing = 0.sp),
    )
}
