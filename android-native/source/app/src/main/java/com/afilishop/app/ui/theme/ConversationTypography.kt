package com.afilishop.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

internal fun conversationTypography(): Typography {
    val base = profileTypography(compact = true, wide = false)
    return base.copy(
        titleLarge = base.titleLarge.copy(fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold),
        titleMedium = base.titleMedium.copy(fontSize = 16.sp, lineHeight = 21.sp),
        bodyLarge = base.bodyLarge.copy(fontSize = 15.sp, lineHeight = 21.sp),
        labelSmall = base.labelSmall.copy(fontSize = 11.sp, lineHeight = 14.sp),
    )
}
