package com.afilishop.app.ui.screens

import android.animation.ValueAnimator
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import com.afilishop.app.ui.components.AfiliButton as Button
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.afilishop.app.R

private val SplashOrange = Color(0xFFFF6A00)
private val SplashBackground = Color(0xFF0B0D0E)
private val SplashTrack = Color(0xFF252729)

@Composable
fun NativeSplashScreen(
    progress: Int,
    modifier: Modifier = Modifier,
    error: String? = null,
    onRetry: () -> Unit = {},
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var motionAllowed by remember(lifecycle) {
        mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && ValueAnimator.areAnimatorsEnabled())
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, _ ->
            motionAllowed = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && ValueAnimator.areAnimatorsEnabled()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize().background(SplashBackground)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {}),
    ) {
        val landscape = maxWidth > maxHeight
        val topSpace = (maxHeight * .075f).coerceIn(20.dp, 76.dp)
        val bottomSpace = (maxHeight * .065f).coerceIn(20.dp, 64.dp)
        if (landscape) {
            Row(
                Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                SplashAstronaut(motionAllowed && error == null, Modifier.weight(1f).fillMaxHeight())
                Column(
                    Modifier.weight(1f).widthIn(max = 440.dp).verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(28.dp),
                ) {
                    SplashWordmark()
                    SplashLoading(progress, error, onRetry)
                }
            }
        } else {
            Column(
                Modifier.fillMaxSize().safeDrawingPadding().padding(top = topSpace, bottom = bottomSpace),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SplashWordmark(Modifier.fillMaxWidth(.72f).widthIn(max = 440.dp))
                // Only the artwork yields space to larger text or an actionable error.
                SplashAstronaut(motionAllowed && error == null, Modifier.weight(1f).fillMaxWidth().padding(12.dp))
                SplashLoading(progress, error, onRetry, Modifier.fillMaxWidth(.78f).widthIn(max = 460.dp))
            }
        }
    }
}

@Composable
private fun SplashWordmark(modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        // This is a wordmark, so fit its full name even with a large system font scale.
        val logoSize = (maxWidth.value / (5.1f * LocalDensity.current.fontScale)).coerceAtMost(58f).sp
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = Color.White)) { append("Afili") }
                withStyle(SpanStyle(color = SplashOrange)) { append("Shop") }
            },
            fontSize = logoSize,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-1).sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun SplashAstronaut(animate: Boolean, modifier: Modifier = Modifier) {
    val floatPhase = if (animate) {
        rememberInfiniteTransition(label = "astronaut-float").animateFloat(
            initialValue = -1f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(2_800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "astronaut-float-phase",
        )
    } else remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current.density
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = size.minDimension * .42f
            if (radius > 0f) drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(SplashOrange.copy(alpha = .065f + .025f * floatPhase.value), Color.Transparent),
                    center = center,
                    radius = radius,
                ),
                radius = radius,
            )
        }
        Image(
            painter = painterResource(R.drawable.afilishop_splash_astronaut),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().widthIn(max = 620.dp).padding(8.dp).graphicsLayer {
                // Read the animation in the layer, avoiding layout on each frame.
                translationY = floatPhase.value * 5f * density
                rotationZ = floatPhase.value * .55f
            },
        )
    }
}

@Composable
private fun SplashLoading(progress: Int, error: String?, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val target = progress.coerceIn(0, 100) / 100f
    val animatedProgress by animateFloatAsState(target, tween(260), label = "startup-progress")
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = if (error == null) "Preparando sua experiência" else "Não foi possível iniciar",
                modifier = Modifier.weight(1f),
                color = Color.White.copy(alpha = .9f),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
            Text("${progress.coerceIn(0, 100)}%", color = Color.White.copy(alpha = .65f), fontSize = 14.sp)
        }
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)).background(SplashTrack)
                .semantics { progressBarRangeInfo = ProgressBarRangeInfo(target, 0f..1f) },
        ) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(animatedProgress.coerceIn(0f, 1f))
                .background(Brush.horizontalGradient(listOf(Color(0xFFFF9400), Color(0xFFFF5700)))))
        }
        if (error != null) {
            Spacer(Modifier.height(14.dp))
            // Keep the full startup/security message and retry reachable on small screens.
            Text(error, Modifier.heightIn(max = 120.dp).verticalScroll(rememberScrollState()),
                color = Color.White.copy(alpha = .82f), fontSize = 13.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Button(onClick = onRetry) { Text("Tentar novamente") }
        }
        Spacer(Modifier.height(if (error == null) 30.dp else 14.dp))
        Text("Feito para conectar.", color = Color.White.copy(alpha = .45f), fontSize = 12.sp, letterSpacing = 1.4.sp)
    }
}
