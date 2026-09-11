package com.afilishop.app.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import java.util.Locale

internal fun analyticsNumber(value: Long): String =
    NumberFormat.getIntegerInstance(Locale.forLanguageTag("pt-BR")).format(value)

// Compose observes the device animator duration scale; no perpetual animation.
@Composable
private fun analyticsEntrance(): Float {
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val progress by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(500), label = "Entrada das estatísticas",
    )
    return progress
}

@Composable
internal fun AnalyticsHero(eyebrow: String, title: String, value: String, description: String) {
    val progress = analyticsEntrance()
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().graphicsLayer {
            alpha = progress
            translationY = (1f - progress) * 16.dp.toPx()
        }.clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(colors.primaryContainer, colors.secondaryContainer)))
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(eyebrow, style = MaterialTheme.typography.labelLarge, color = colors.onPrimaryContainer)
        Text(value, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.ExtraBold, color = colors.onPrimaryContainer)
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.onPrimaryContainer)
        Text(description, style = MaterialTheme.typography.bodySmall, color = colors.onPrimaryContainer)
    }
}

@Composable
internal fun AnalyticsMetricGrid(metrics: List<Pair<String, String>>) {
    val progress = analyticsEntrance()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        metrics.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { (label, value) ->
                    Card(
                        Modifier.weight(1f).graphicsLayer { alpha = progress },
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun AnalyticsBars(title: String, description: String, values: List<Pair<String, Long>>) {
    val entrance = analyticsEntrance()
    val maximum = values.maxOfOrNull { it.second.coerceAtLeast(0) } ?: 0L
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (maximum == 0L) Text("Ainda não há atividade registrada.", style = MaterialTheme.typography.bodyMedium)
            values.forEach { (label, count) ->
                val target = if (maximum > 0L) (count.coerceAtLeast(0).toDouble() / maximum).toFloat() else 0f
                val fraction by animateFloatAsState(targetValue = target, animationSpec = tween(450), label = label)
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text(analyticsNumber(count), fontWeight = FontWeight.Bold)
                    }
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .semantics { contentDescription = "$label: ${analyticsNumber(count)}" }) {
                        Box(Modifier.fillMaxWidth((fraction * entrance).coerceIn(0f, 1f)).fillMaxHeight()
                            .clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary))
                    }
                }
            }
        }
    }
}

@Composable
internal fun AnalyticsEntryCard(title: String, description: String, onClick: () -> Unit) {
    val progress = analyticsEntrance()
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = progress },
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
            Text(description, style = MaterialTheme.typography.bodySmall)
            Text("Ver estatísticas →", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
    }
}
