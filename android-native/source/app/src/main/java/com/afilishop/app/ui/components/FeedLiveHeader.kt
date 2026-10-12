package com.afilishop.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.afilishop.app.R

@Composable
fun FeedLiveHeader(onLive: () -> Unit, onSearch: () -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(
        modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .heightIn(min = 48.dp),
    ) {
        val compact = maxWidth < 360.dp
        Column(
            Modifier.align(Alignment.Center).padding(horizontal = 76.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Para você", color = Color.White, fontSize = if (compact) 16.sp else 18.sp,
                fontWeight = FontWeight.Bold, maxLines = 1,
                style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = .65f), Offset(0f, 1.5f), 5f)))
            Spacer(Modifier.height(5.dp))
            Box(Modifier.width(36.dp).height(4.dp).background(Color(0xFFFF6A00), CircleShape))
        }
        Box(
            Modifier.align(Alignment.CenterStart).padding(start = 6.dp).size(width = 64.dp, height = 48.dp)
                .semantics { contentDescription = "Abrir transmissões ao vivo" }
                .clickable(role = Role.Button, onClick = onLive),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                Modifier.size(width = 58.dp, height = 28.dp).clip(RoundedCornerShape(9.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0xFFFF8500), Color(0xFFFF1748))))
                    .border(.7.dp, Color.White.copy(alpha = .7f), RoundedCornerShape(9.dp))
                    .padding(horizontal = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Image(painterResource(R.drawable.afilishop_live_astronaut), null,
                    Modifier.size(width = 22.dp, height = 26.dp), contentScale = ContentScale.Fit)
                Text("LIVE", color = Color.White, fontSize = (10f / LocalDensity.current.fontScale.coerceAtLeast(1f)).sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            }
        }
        IconButton(onClick = onSearch,
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 6.dp).size(48.dp)) {
            Icon(Icons.Default.Search, "Pesquisar", tint = Color.White, modifier = Modifier.size(27.dp))
        }
    }
}
