package com.afilishop.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun AfiliBottomBar(selectedRoute: String, onNavigate: (String) -> Unit) {
    val videoMode = selectedRoute == "videos"
    val background = if (videoMode) Color.Black else MaterialTheme.colorScheme.surface
    val active = if (videoMode) Color.White else MaterialTheme.colorScheme.primary
    val inactive = if (videoMode) Color.White.copy(alpha = 0.58f) else Color(0xFF71717A)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(84.dp),
    ) {
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(72.dp),
            color = background.copy(alpha = 0.98f),
            shadowElevation = 12.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BottomItem(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.Home,
                    label = "Início",
                    selected = selectedRoute == "home",
                    activeColor = active,
                    inactiveColor = inactive,
                    onClick = { onNavigate("home") },
                )
                BottomItem(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.PlayCircle,
                    label = "Vídeos",
                    selected = selectedRoute == "videos",
                    activeColor = active,
                    inactiveColor = inactive,
                    onClick = { onNavigate("videos") },
                )
                FeaturedPostItem(
                    modifier = Modifier.weight(1f),
                    videoMode = videoMode,
                    onClick = { onNavigate("upload") },
                )
                BottomItem(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.LocalOffer,
                    label = "VIP",
                    selected = selectedRoute == "vip",
                    activeColor = active,
                    inactiveColor = inactive,
                    onClick = { onNavigate("vip") },
                )
                BottomItem(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.AccountCircle,
                    label = "Conta",
                    selected = selectedRoute == "account",
                    activeColor = active,
                    inactiveColor = inactive,
                    onClick = { onNavigate("account") },
                )
            }
        }
    }
}

@Composable
private fun BottomItem(
    modifier: Modifier,
    icon: ImageVector,
    label: String,
    selected: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    onClick: () -> Unit,
) {
    val color = if (selected) activeColor else inactiveColor
    Column(
        modifier = modifier
            .height(66.dp)
            .clickable(onClick = onClick)
            .padding(top = 7.dp, bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = 44.dp, height = 30.dp)
                .background(
                    if (selected) activeColor.copy(alpha = 0.10f) else Color.Transparent,
                    RoundedCornerShape(18.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = color,
                modifier = Modifier.size(22.dp),
            )
        }
        Text(
            text = label,
            color = color,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
private fun FeaturedPostItem(
    modifier: Modifier,
    videoMode: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .height(72.dp)
            .clickable(onClick = onClick)
            .offset(y = (-8).dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .shadow(10.dp, CircleShape)
                .background(Color(0xFFFF6A00), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = "Postar",
                tint = Color.White,
                modifier = Modifier.size(29.dp),
            )
        }
        Text(
            text = "Postar",
            color = if (videoMode) Color.White else Color(0xFFFF6A00),
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}
