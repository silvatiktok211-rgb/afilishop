package com.afilishop.app.data

import kotlinx.coroutines.CancellationException

/** Analytics failures must not terminate playback or the Android share flow. */
internal suspend fun videoEventResult(request: suspend () -> Boolean): Boolean = try {
    request()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    false
}
