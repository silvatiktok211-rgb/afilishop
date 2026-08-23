package com.afilishop.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.afilishop.app.model.Product
import java.text.NumberFormat
import java.util.Locale

@Composable
fun ProductCard(
    product: Product,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    favorite: Boolean = false,
    onFavorite: (() -> Unit)? = null,
    onBuy: (() -> Unit)? = null,
    compact: Boolean = false,
) {
    val formatter = NumberFormat.getCurrencyInstance(Locale("pt", "BR"))
    val tier = product.priorityTier ?: 0
    val badgeLabel = when {
        tier >= 3 -> "VIP"
        tier == 2 -> "PRO"
        tier == 1 -> "Destaque"
        else -> null
    }
    val ringColor = when {
        tier >= 3 -> Color(0xFFFDE68A)
        tier == 2 -> Color(0xFFFDBA74)
        tier == 1 -> Color(0xFFBFDBFE)
        else -> Color.Transparent
    }

    Card(
        onClick = onClick,
        modifier = modifier.then(
            if (tier > 0) Modifier.border(
                width = if (tier >= 3) 2.dp else 1.dp,
                color = ringColor.copy(alpha = 0.72f),
                shape = RoundedCornerShape(16.dp),
            ) else Modifier,
        ),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .background(Color.White),
        ) {
            AsyncImage(
                model = product.imageUrl ?: product.images.firstOrNull(),
                contentDescription = product.title,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(if (compact) 8.dp else 10.dp),
                contentScale = ContentScale.Fit,
            )

            val discount = product.discountPercentage?.takeIf { it > 0 }
            if (discount != null) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                    shape = CircleShape,
                    color = Color(0xFFDC2626),
                    shadowElevation = 1.dp,
                ) {
                    Text(
                        text = "-${discount.toInt()}%",
                        color = Color.White,
                        fontSize = if (compact) 10.sp else 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }

            if (badgeLabel != null) {
                val badgeColor = when {
                    tier >= 3 -> Color(0xFFFBBF24)
                    tier == 2 -> Color(0xFFF97316)
                    else -> Color(0xFF3B82F6)
                }
                val badgeTextColor = if (tier >= 3) Color(0xFF332200) else Color.White
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(
                            start = 8.dp,
                            top = if (discount != null) 34.dp else 8.dp,
                        ),
                    shape = CircleShape,
                    color = badgeColor,
                    shadowElevation = 1.dp,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(10.dp),
                            tint = badgeTextColor,
                        )
                        Text(
                            text = badgeLabel,
                            color = badgeTextColor,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.4.sp,
                            modifier = Modifier.padding(start = 3.dp),
                        )
                    }
                }
            }

            if (onFavorite != null) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(7.dp),
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.94f),
                    shadowElevation = 2.dp,
                ) {
                    IconButton(
                        onClick = onFavorite,
                        modifier = Modifier.size(if (compact) 32.dp else 36.dp),
                    ) {
                        Icon(
                            imageVector = if (favorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = if (favorite) "Remover dos favoritos" else "Favoritar",
                            tint = if (favorite) MaterialTheme.colorScheme.primary else Color(0xFF71717A),
                            modifier = Modifier.size(if (compact) 17.dp else 19.dp),
                        )
                    }
                }
            }
        }

        Column(
            Modifier.padding(
                horizontal = if (compact) 8.dp else 10.dp,
                vertical = if (compact) 7.dp else 9.dp,
            ),
        ) {
            Text(
                text = product.title,
                fontSize = if (compact) 11.sp else 13.sp,
                lineHeight = if (compact) 14.sp else 17.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Spacer(Modifier.height(if (compact) 3.dp else 7.dp))

            product.oldPrice?.takeIf { it > 0 && it > (product.price ?: 0.0) }?.let {
                Text(
                    text = formatter.format(it),
                    fontSize = if (compact) 9.sp else 10.sp,
                    lineHeight = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textDecoration = TextDecoration.LineThrough,
                    maxLines = 1,
                )
            }

            Text(
                text = product.price?.takeIf { it > 0 }?.let(formatter::format) ?: "Consultar preço",
                fontSize = if (compact) 14.sp else 16.sp,
                lineHeight = if (compact) 17.sp else 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
            )

            if (product.freeShipping && !compact) {
                Text(
                    text = "Frete grátis",
                    fontSize = 10.sp,
                    color = Color(0xFF059669),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            Button(
                onClick = onBuy ?: onClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = if (compact) 5.dp else 8.dp)
                    .height(if (compact) 28.dp else 34.dp),
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
            ) {
                Text(
                    "Comprar",
                    fontWeight = FontWeight.Bold,
                    fontSize = if (compact) 10.sp else 12.sp,
                )
            }
        }
    }
}
