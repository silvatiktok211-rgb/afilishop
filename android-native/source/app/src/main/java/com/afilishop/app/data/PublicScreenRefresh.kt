package com.afilishop.app.data

import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope

/** Starts both public screens once, and publishes Home before waiting for the feed. */
internal suspend fun <H, V> loadPublicScreens(
    loadHome: suspend () -> H,
    loadVideos: suspend () -> V,
    onHomeLoaded: suspend (H) -> Unit,
): Pair<H, V> = supervisorScope {
    val videos = async { loadVideos() }
    val home = loadHome()
    onHomeLoaded(home)
    home to videos.await()
}
