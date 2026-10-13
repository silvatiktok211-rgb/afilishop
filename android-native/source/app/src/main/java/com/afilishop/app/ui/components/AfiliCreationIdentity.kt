package com.afilishop.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Creation identity only; the launcher icon and the approved feed icons stay independent. */
val AfiliCreateShape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 6.dp)

/** A for AfiliShop, with a play-shaped counter and a short orbital trail. */
val AfiliCreateIcon: ImageVector by lazy {
    ImageVector.Builder("AfiliShopCreate", 32.dp, 32.dp, 32f, 32f).apply {
        path(fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd) {
            moveTo(14.2f, 5f)
            quadTo(16f, 2.6f, 17.8f, 5f)
            lineTo(28f, 26f)
            lineTo(21.4f, 26f)
            lineTo(19.1f, 21.2f)
            lineTo(12.7f, 21.2f)
            lineTo(10.4f, 26f)
            lineTo(4f, 26f)
            close()
            moveTo(14f, 11f)
            lineTo(20f, 15.5f)
            lineTo(14f, 19f)
            close()
        }
        path(fill = SolidColor(Color.Black)) {
            moveTo(2f, 24f)
            curveTo(6f, 28.5f, 21f, 30f, 29.5f, 17f)
            curveTo(29f, 25f, 17f, 32f, 7f, 29f)
            curveTo(4f, 28f, 2f, 26.5f, 2f, 24f)
            close()
            moveTo(26.7f, 4f)
            lineTo(27.8f, 6.5f)
            lineTo(30.3f, 7.6f)
            lineTo(27.8f, 8.7f)
            lineTo(26.7f, 11.2f)
            lineTo(25.6f, 8.7f)
            lineTo(23.1f, 7.6f)
            lineTo(25.6f, 6.5f)
            close()
        }
    }.build()
}

@Composable
fun AfiliCreateBadge(modifier: Modifier = Modifier) {
    Box(
        modifier.clip(AfiliCreateShape)
            .background(Brush.linearGradient(listOf(Color(0xFFFFAD43), Color(0xFFFF6A00), Color(0xFFF45A10))))
            .border(1.dp, Color.White.copy(alpha = .24f), AfiliCreateShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(AfiliCreateIcon, null, Modifier.size(30.dp), tint = Color(0xFF24160C))
    }
}
