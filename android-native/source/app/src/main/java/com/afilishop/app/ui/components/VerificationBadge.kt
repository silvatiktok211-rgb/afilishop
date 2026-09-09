package com.afilishop.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Selo social único do AfiliShop.
 *
 * Mantém compatibilidade com os valores já existentes no backend:
 * - verified -> pessoa/conta verificada (azul)
 * - partner  -> empresa/parceiro oficial (dourado)
 * - vip      -> criador destaque/VIP (roxo)
 */
enum class VerificationKind(
    val backendValue: String,
    val label: String,
    val tint: Color,
    val softBackground: Color,
) {
    VERIFIED(
        backendValue = "verified",
        label = "Conta verificada",
        tint = Color(0xFF1D9BF0),
        softBackground = Color(0x1A1D9BF0),
    ),
    PARTNER(
        backendValue = "partner",
        label = "Empresa verificada",
        tint = Color(0xFFFFB000),
        softBackground = Color(0x1AFFB000),
    ),
    VIP(
        backendValue = "vip",
        label = "Criador destaque",
        tint = Color(0xFF8B5CF6),
        softBackground = Color(0x1A8B5CF6),
    );

    companion object {
        fun fromBackend(value: String?): VerificationKind? = when (value?.trim()?.lowercase()) {
            VERIFIED.backendValue -> VERIFIED
            PARTNER.backendValue -> PARTNER
            VIP.backendValue -> VIP
            else -> null
        }
    }
}

@Composable
fun VerificationBadge(
    verificationType: String?,
    modifier: Modifier = Modifier,
    size: Dp = 16.dp,
    showText: Boolean = false,
) {
    val kind = VerificationKind.fromBackend(verificationType) ?: return

    if (showText) {
        Row(
            modifier = modifier
                .semantics { contentDescription = kind.label }
                .background(kind.softBackground, RoundedCornerShape(999.dp))
                .padding(horizontal = 7.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.Verified,
                contentDescription = null,
                tint = kind.tint,
                modifier = Modifier.size(size),
            )
            Text(
                text = kind.label,
                color = kind.tint,
                fontWeight = FontWeight.Bold,
            )
        }
    } else {
        Icon(
            imageVector = Icons.Filled.Verified,
            contentDescription = kind.label,
            tint = kind.tint,
            modifier = modifier.size(size),
        )
    }
}
