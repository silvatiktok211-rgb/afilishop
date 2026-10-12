package com.afilishop.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import com.afilishop.app.R
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun FeedLiveHeader(onLive: () -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val compact = maxWidth < 360.dp
        Box(modifier = Modifier.align(Alignment.TopCenter)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "Para você",
                    color = Color.White,
                    fontSize = if (compact) 16.sp else 17.sp,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium.copy(
                        shadow = Shadow(Color.Black.copy(alpha = 0.85f), Offset(0f, 1.5f), 5f),
                    ),
                )
                Spacer(Modifier.height(5.dp))
                Box(Modifier.width(28.dp).height(3.dp).background(Color(0xFFFF6A00), CircleShape))
            }
        }
        Surface(
            onClick = onLive,
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFFFF4050),
            contentColor = Color.White,
            modifier = Modifier.align(Alignment.TopStart).padding(start = 8.dp)
                .heightIn(min = 42.dp)
                .semantics { contentDescription = "Abrir transmissões ao vivo" },
        ) {
            Row(
                Modifier.padding(horizontal = if (compact) 6.dp else 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Image(
                    painter = painterResource(R.drawable.afilishop_login_astronaut),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(if (compact) 23.dp else 25.dp)
                        .clip(CircleShape)
                        .border(1.dp, Color(0xFFFF9A3B), CircleShape),
                )
                Text("LIVE", fontSize = if (compact) 11.sp else 12.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}
