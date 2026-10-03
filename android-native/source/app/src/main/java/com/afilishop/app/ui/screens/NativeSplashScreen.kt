package com.afilishop.app.ui.screens

import android.content.res.Resources
import android.graphics.BitmapFactory
import android.util.Log

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.afilishop.app.R

private val SplashOrange = Color(0xFFFF6A00)
private val SplashTrack = Color(0xFF3A3A3A)

@Composable
fun NativeSplashScreen(
    progress: Int,
    modifier: Modifier = Modifier,
) {
    val resources = LocalContext.current.resources
    // A damaged decorative bitmap must never prevent the application from opening.
    val splashArt = remember(resources) {
        decodeSplashBitmap(resources, R.drawable.afilishop_splash_art)
    }
    val fallbackIcon = remember(resources, splashArt) {
        if (splashArt == null) decodeSplashBitmap(resources, R.drawable.afilishop_app_icon) else null
    }
    val target = progress.coerceIn(0, 100) / 100f
    val animatedProgress by animateFloatAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 260),
        label = "startup-progress",
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        val horizontalPadding = when {
            maxWidth < 340.dp -> 26.dp
            maxWidth > 600.dp -> 96.dp
            else -> 42.dp
        }
        val bottomPadding = when {
            maxHeight < 680.dp -> 26.dp
            maxHeight > 900.dp -> 76.dp
            else -> 52.dp
        }

        if (splashArt != null) {
            Image(
                bitmap = splashArt,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                alignment = Alignment.Center,
            )
        } else {
            Column(
                modifier = Modifier.align(Alignment.Center).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (fallbackIcon != null) {
                    Image(
                        bitmap = fallbackIcon,
                        contentDescription = null,
                        modifier = Modifier.widthIn(max = 320.dp).fillMaxWidth(0.72f).aspectRatio(1f),
                        contentScale = ContentScale.Fit,
                    )
                }
                Text(
                    text = "AfiliShop",
                    color = Color.White,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.33f)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.58f),
                            Color.Black.copy(alpha = 0.96f),
                            Color.Black,
                        ),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(
                    start = horizontalPadding,
                    end = horizontalPadding,
                    bottom = bottomPadding,
                )
                .widthIn(max = 460.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    text = startupLabel(progress),
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.2.sp,
                )
                Text(
                    text = "${progress.coerceIn(0, 100)}%",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(SplashTrack.copy(alpha = 0.78f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(animatedProgress.coerceIn(0.01f, 1f))
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    SplashOrange,
                                    Color(0xFFFFA238),
                                    SplashOrange,
                                ),
                            ),
                        ),
                )
            }

            Text(
                text = "CARREGANDO SUA EXPERIÊNCIA...",
                color = Color.White.copy(alpha = 0.58f),
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.6.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
    }
}

private fun decodeSplashBitmap(resources: Resources, resourceId: Int): ImageBitmap? =
    try {
        BitmapFactory.decodeResource(resources, resourceId)?.asImageBitmap()
    } catch (error: Exception) {
        Log.w("AfiliShopSplash", "Unable to decode splash artwork; using brand fallback.", error)
        null
    }

private fun startupLabel(progress: Int): String = when {
    progress < 30 -> "INICIANDO AFILISHOP"
    progress < 55 -> "PREPARANDO CONTEÚDO"
    progress < 85 -> "RESTAURANDO SUA EXPERIÊNCIA"
    progress < 100 -> "FINALIZANDO"
    else -> "PRONTO"
}
