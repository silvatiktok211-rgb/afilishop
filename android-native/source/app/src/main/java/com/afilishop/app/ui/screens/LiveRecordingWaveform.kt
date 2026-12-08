package com.afilishop.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay
import kotlin.math.sqrt

internal const val RECORDING_WAVE_BARS = 28
internal fun recordingWaveLevel(amplitude: Int): Float =
    sqrt(amplitude.coerceIn(0, 32767) / 32767f)

internal fun appendRecordingWave(samples: List<Float>, amplitude: Int): List<Float> =
    (samples + recordingWaveLevel(amplitude)).takeLast(RECORDING_WAVE_BARS)

/** Real microphone peaks sampled only while the recording composer is visible.
 * No extra microphone session, no audio retention, and no network call. */
@Composable
internal fun LiveRecordingWaveform(
    readAmplitude: () -> Int,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val read by rememberUpdatedState(readAmplitude)
    var samples by remember { mutableStateOf(List(RECORDING_WAVE_BARS) { 0f }) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(65)
            val amplitude = runCatching { read() }.getOrDefault(0)
            samples = appendRecordingWave(samples, amplitude)
        }
    }
    Canvas(modifier.testTag("live-recording-waveform").semantics {
        contentDescription = "Onda sonora da gravação em tempo real"
    }) {
        val spacing = size.width / RECORDING_WAVE_BARS
        val width = (spacing * .48f).coerceAtMost(size.height * .12f)
        samples.forEachIndexed { i, level ->
            val height = (size.height * (.09f + .91f * level)).coerceAtLeast(width)
            val x = (i + .5f) * spacing
            drawLine(color.copy(alpha = .48f + .52f * (i + 1) / RECORDING_WAVE_BARS),
                start = Offset(x, (size.height - height) / 2f),
                end = Offset(x, (size.height + height) / 2f),
                strokeWidth = width, cap = StrokeCap.Round)
        }
    }
}
