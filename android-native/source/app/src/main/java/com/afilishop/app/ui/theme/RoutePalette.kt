package com.afilishop.app.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Paleta usada fora da Home e da ficha de produto. Mantém o laranja da marca
 * e deixa as demais áreas do app em preto, como feed, publicar, perfil,
 * mensagens, configurações e VIP.
 */
val AfiliRouteDarkColors = darkColorScheme(
    primary = AfiliColors.Orange,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF341803),
    onPrimaryContainer = Color(0xFFFFD8BF),
    secondary = AfiliColors.Gold,
    onSecondary = Color(0xFF201400),
    secondaryContainer = Color(0xFF3A2905),
    onSecondaryContainer = Color(0xFFFFE7A6),
    background = Color.Black,
    surface = Color(0xFF0B0B0B),
    surfaceVariant = Color(0xFF171717),
    onBackground = Color.White,
    onSurface = Color.White,
    outline = Color(0xFF2B2B2B),
    onSurfaceVariant = Color(0xFFB8B8B8),
)
