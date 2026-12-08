package com.afilishop.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.Player
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToLong

internal fun feedSeekFraction(x: Float, width: Float): Float =
    if (!x.isFinite() || !width.isFinite() || width <= 0f) 0f else (x / width).coerceIn(0f, 1f)

internal fun feedSeekPosition(durationMs: Long, fraction: Float): Long {
    if (durationMs <= 0L || !fraction.isFinite()) return 0L
    // Keep a tiny margin at the end so seeking does not immediately trigger
    // automatic next-video navigation before playback actually reaches the end.
    return (durationMs * fraction.coerceIn(0f, 1f).toDouble()).roundToLong()
        .coerceIn(0L, (durationMs - 1L).coerceAtLeast(0L))
}

internal fun feedTimelineTime(ms: Long): String {
    val seconds = ms.coerceAtLeast(0L) / 1000L
    val minutes = seconds / 60L
    val remainder = (seconds % 60L).toString().padStart(2, '0')
    return if (minutes < 60L) "${minutes.toString().padStart(2, '0')}:$remainder"
        else "${minutes / 60L}:${(minutes % 60L).toString().padStart(2, '0')}:$remainder"
}

/** Real Media3 position, independent of the feed's qualified-watch metrics. */
@Composable
internal fun FeedPlaybackTimeline(
    player: Player,
    modifier: Modifier = Modifier,
    onScrubbingChanged: (Boolean) -> Unit,
) {
    var duration by remember(player) { mutableLongStateOf(0L) }
    var position by remember(player) { mutableLongStateOf(0L) }
    var seekable by remember(player) { mutableStateOf(false) }
    var dragging by remember(player) { mutableStateOf(false) }
    var preview by remember(player) { mutableFloatStateOf(0f) }
    var expanded by remember(player) { mutableStateOf(false) }
    var interaction by remember(player) { mutableIntStateOf(0) }
    val onScrubbing by rememberUpdatedState(onScrubbingChanged)
    val latestDuration by rememberUpdatedState(duration)
    val latestSeekable by rememberUpdatedState(seekable)

    LaunchedEffect(player) {
        while (true) {
            duration = player.duration.takeIf { it > 0 && it != C.TIME_UNSET } ?: 0L
            position = player.currentPosition.coerceAtLeast(0L)
            seekable = duration > 0 && player.isCurrentMediaItemSeekable &&
                player.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
            delay(150L)
        }
    }
    LaunchedEffect(interaction, dragging) {
        if (expanded && !dragging) {
            delay(1800L)
            expanded = false
        }
    }
    DisposableEffect(player) { onDispose { onScrubbing(false) } }
    if (!seekable || duration <= 0L) return

    fun seek(fraction: Float) {
        if (!latestSeekable || latestDuration <= 0L) return
        val target = feedSeekPosition(latestDuration, fraction)
        player.seekTo(target)
        position = target
        preview = fraction.coerceIn(0f, 1f)
        expanded = true
        interaction++
    }

    val progress = if (dragging) preview else
        (position.toDouble() / duration.toDouble()).toFloat().coerceIn(0f, 1f)
    val orange = Color(0xFFFF6A00)
    Box(modifier, contentAlignment = Alignment.BottomCenter) {
        if (expanded) {
            Text(
                "${feedTimelineTime(if (dragging) feedSeekPosition(duration, preview) else position)} / ${feedTimelineTime(duration)}",
                color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 31.dp)
                    .background(Color.Black.copy(alpha = .72f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
        Canvas(
            Modifier.fillMaxWidth().height(30.dp).testTag("feed-playback-timeline")
                .semantics {
                    contentDescription = "Progresso do vídeo"
                    progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f)
                    setProgress { target -> if (latestSeekable) { seek(target); true } else false }
                }
                .pointerInput(player) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val inset = 8.dp.toPx()
                        fun fraction(x: Float) = feedSeekFraction(x - inset, size.width - inset * 2)
                        var horizontal = false
                        var cancelled = false
                        try {
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                                    ?: break
                                if (change.isConsumed) { cancelled = true; break }
                                val delta = change.position - down.position
                                if (!horizontal && abs(delta.y) > viewConfiguration.touchSlop &&
                                    abs(delta.y) > abs(delta.x)) {
                                    cancelled = true
                                    break // Leave vertical scrolling to the pager.
                                }
                                if (!horizontal && abs(delta.x) > viewConfiguration.touchSlop &&
                                    abs(delta.x) >= abs(delta.y)) {
                                    horizontal = true
                                    dragging = true
                                    expanded = true
                                    onScrubbing(true)
                                }
                                if (horizontal) {
                                    preview = fraction(change.position.x)
                                    change.consume()
                                }
                                if (!change.pressed) {
                                    if (!cancelled) {
                                        change.consume()
                                        seek(fraction(change.position.x))
                                    }
                                    break
                                }
                            }
                        } finally {
                            if (dragging) {
                                dragging = false
                                interaction++
                                onScrubbing(false)
                            }
                        }
                    }
                }
        ) {
            val left = 8.dp.toPx()
            val right = (size.width - left).coerceAtLeast(left)
            val y = size.height - 6.dp.toPx()
            val thickness = if (expanded) 4.dp.toPx() else 1.5.dp.toPx()
            val playedX = left + (right - left) * progress
            drawLine(Color.White.copy(alpha = if (expanded) .36f else .22f),
                Offset(left,y), Offset(right,y), thickness, StrokeCap.Round)
            if (playedX > left) drawLine(orange.copy(alpha = if (expanded) 1f else .85f),
                Offset(left,y), Offset(playedX,y), thickness, StrokeCap.Round)
            if (expanded) drawCircle(orange, radius = 5.dp.toPx(), center = Offset(playedX,y))
        }
    }
}
