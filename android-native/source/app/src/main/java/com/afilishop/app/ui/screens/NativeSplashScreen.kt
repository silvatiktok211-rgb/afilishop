package com.afilishop.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.afilishop.app.R
import kotlinx.coroutines.delay

private val AppleEaseOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

@Composable
fun NativeSplashScreen(onDone: () -> Unit) {
    val reveal = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        reveal.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 720, easing = AppleEaseOut),
        )
        delay(220)
        onDone()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF030617),
                        Color(0xFF080A1D),
                        Color(0xFF02040F),
                    ),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.graphicsLayer {
                alpha = reveal.value
                translationY = (1f - reveal.value) * 28.dp.toPx()
            },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier.size(286.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(274.dp)
                        .graphicsLayer {
                            alpha = 0.32f + (reveal.value * 0.38f)
                            scaleX = 0.8f + (reveal.value * 0.2f)
                            scaleY = scaleX
                        }
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFFFF6A00).copy(alpha = 0.68f),
                                    Color(0xFFFF6A00).copy(alpha = 0.16f),
                                    Color.Transparent,
                                ),
                            ),
                            CircleShape,
                        ),
                )
                Image(
                    painter = painterResource(R.drawable.afilishop_app_icon),
                    contentDescription = null,
                    modifier = Modifier
                        .size(278.dp)
                        .graphicsLayer {
                            val scale = 0.86f + (reveal.value * 0.14f)
                            scaleX = scale
                            scaleY = scale
                            rotationZ = (1f - reveal.value) * -7f
                        },
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Afili",
                    color = Color.White,
                    fontSize = 40.sp,
                    lineHeight = 44.sp,
                    fontWeight = FontWeight.Black,
                    style = MaterialTheme.typography.headlineLarge,
                )
                Text(
                    text = "Shop",
                    color = Color(0xFFFF6A00),
                    fontSize = 40.sp,
                    lineHeight = 44.sp,
                    fontWeight = FontWeight.Black,
                    style = MaterialTheme.typography.headlineLarge,
                )
            }
        }
    }
}
